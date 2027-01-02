import {randomUUID,createHash} from 'node:crypto';
import {readFile} from 'node:fs/promises';
import {normalizeClanImage} from '../control-panel/clan-emblems.mjs';
import {HOUSE_MENTATS,MENTAT_NAMES,systemPortrait} from '../control-panel/public/cp-v2/cp-v2-mentat-portraits.mjs';
import {gameAuthorized,json,validUuid} from './game-link.mjs';
import {readGameNativeState} from './game-native-state.mjs';
import {clanDeedAuthority,readClanDeed} from './clan-deeds.mjs';
import {readCompanyDeed,companyDeedView} from './company-deeds.mjs';
import {boardReadStore} from './board-deed-source.mjs';
import {PUBLIC_OFFICES} from './public-government.mjs';
import {politicalOfficeId} from './political-office-charters.mjs';
import {currentOfficeController} from './entity-relations.mjs';
import {createRebellionQuests} from './rebellion-quests.mjs';
import {worldGuardHomeRegion} from './claim-worldguard.mjs';
import {nativeServer,NATIVE_SERVERS} from './native-server-scope.mjs';
import {boardingOpen,gameHomeLocation,transportDestination,gameOrganisationError as fail} from './game-organisation-policy.mjs';
import {expandRegisteredClaim,registeredClaimChunks,CLAIM_DIRECTIONS} from './game-claim-expansion.mjs';
import {claimTariffs} from '../control-panel/public/cp-v2/cp-v2-claim-tariffs.mjs';
import {entityId} from './postbank-authority.mjs';
import {releasedHomeBlockInstruction} from './homeblock-release-proof.mjs';

export const GAME_ORGANISATION_SCHEMA=`CREATE TABLE IF NOT EXISTS jarvis_game_organisation_actions(request_id CHAR(36) PRIMARY KEY,key_id CHAR(36) NOT NULL,account_id CHAR(36) NOT NULL,minecraft_uuid CHAR(36) NOT NULL,action_id VARCHAR(32) NOT NULL,input_hash CHAR(64) NOT NULL,result_json TEXT NOT NULL,state VARCHAR(16) NOT NULL,expires_at BIGINT NOT NULL,created_at BIGINT NOT NULL,INDEX game_arrival(minecraft_uuid,state,expires_at)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`;
const arrays={clan:'clans',company:'companies',protected:'offices'};
const hash=input=>createHash('sha256').update(JSON.stringify(input)).digest('hex');
const first=(store,sql,args=[])=>store.first?store.first(sql,args):store.query(sql,args).then(rows=>rows[0]||null);
export function createGameOrganisations(db,keys,{clock=Date.now,readState=()=>readGameNativeState(db),bank=null,extraWars=async()=>[],extraHomeReservations=async()=>[],normalizeLogo=normalizeClanImage}={}){
 const reader=tx=>{const r=boardReadStore(tx,db);r.readSnapshot=undefined;return r;};
 const currentWars=async tx=>[...await createRebellionQuests(reader(tx),null,{clock}).nativeWars(),...await extraWars()];
 async function claimPlan(kind,id,tier){if(!bank)throw fail('The claim entitlement bank is unavailable.',503);const paid=await bank.first('SELECT tier FROM pb_claim_entitlements WHERE entity_id=?',[entityId(kind,id)]);const plan=claimTariffs(kind).find(p=>p.code===(paid?.tier||tier));if(!plan)throw fail('The registered claim entitlement requires review.');return plan;}
 async function actor(tx,uuid,lock=false){
  const rows=await tx.query('SELECT a.id,a.role,a.password_hash FROM site_accounts a JOIN site_game_links l ON l.user_id=a.id WHERE l.minecraft_uuid=?'+(lock?' FOR UPDATE':''),[uuid]);
  if(rows.length!==1||['system_account','official','official_account','memorial'].includes(rows[0].role)||String(rows[0].password_hash).startsWith('!'))throw fail('Link an active personal Minecraft account first.',403);return rows[0];
 }
 async function permission(tx,user,kind,id,lock=false){
  const r=reader(tx);
  if(kind==='clan'){
   if(lock)await tx.first('SELECT id FROM site_clans WHERE id=? FOR UPDATE',[id]);
   const p=await clanDeedAuthority(r,user.id,id),deed=p.deed||await readClanDeed(r,id);
   return {member:deed.candidates.some(m=>m.clan_id===id&&m.id===user.id)||p.canManage,manage:p.canManage,version:deed.version,homeServer:nativeServer(deed.clan.home_world),name:deed.clan.name};
  }
  if(kind==='company'){
   if(lock)await tx.first('SELECT company_id FROM site_company_deeds WHERE company_id=? FOR UPDATE',[id]);
   const deed=await readCompanyDeed(r,id),view=companyDeedView(deed,user.id);if(deed.company.status!=='active')throw fail('This company has no active management deed.',403);
   return {member:view.canManage||deed.members.some(m=>m.id===user.id),manage:view.canManage,version:deed.version,name:deed.company.name};
  }
  const office=PUBLIC_OFFICES.find(o=>politicalOfficeId(o.key)===id);if(!office)throw fail('Political office not found.',404);
  if(lock)await tx.first('SELECT organisation_id FROM political_office_charters WHERE organisation_id=? FOR UPDATE',[id]);
  const holder=await currentOfficeController(r,office.key,clock());
  const charter=await r.first('SELECT staff_key_id FROM political_office_charters WHERE office_key=? AND organisation_id=?',[office.key,id]);
  if(!charter||holder?.userId!==user.id)throw fail('Your current office deed is required.',403);
  return {member:true,manage:true,version:holder.termId,name:office.scope,homeServer:nativeServer({atreides:'kaladam',harkonnen:'giedermark',corrino:'kaiterhof',ordos:'sigmadraken_iv',fremen:'arrakduin'}[office.faction])};
 }
 async function list(uuid){
  const user=await actor(db,uuid),state=await readState(),out={ok:true,schema:1,observedAt:clock(),clans:[],companies:[],offices:[]};
  for(const [kind,field]of Object.entries(arrays))for(const row of state[field]){
   if(row.lifecycle!=='active')continue;
   let p;try{p=await permission(db,user,kind,row.id);}catch(error){if(error.status===403||error.status===404)continue;throw error;}if(!p.member)continue;
   const wars=kind==='clan'?state.wars.filter(w=>w.active&&(!w.roster||w.roster.includes(uuid))&&(w.attackerId===row.id||w.defenderId===row.id)).map(w=>({keyId:w.keyId,targetName:state.clans.find(c=>c.id===(w.attackerId===row.id?w.defenderId:w.attackerId))?.name||'War target'})):[];
   let plan=null;if(row.homeBlock)try{plan=await claimPlan(kind,row.id,row.claimTier);}catch{/* Viewing a roster never requires the bank to be online. */}
   out[field].push({...row,canManage:p.manage,authorityVersion:p.version,wars,claimCapacity:plan?.chunks||null,claimTier:plan?.code||row.claimTier||null});
  }return out;
 }
 async function execute(input){
  const user=await actor(db,input.uuid),digest=hash(input),prior=await first(db,'SELECT * FROM jarvis_game_organisation_actions WHERE request_id=?',[input.requestId]);
  if(prior){if(prior.account_id!==user.id||prior.input_hash!==digest)throw fail('This action reference was already used.');return {...JSON.parse(prior.result_json),replayed:true};}
  const state=['set-home','expand-claim'].includes(input.action)?null:await readState();
  await keys.issue({accountId:user.id,keyType:'organisation-action',scopeId:'game:'+input.requestId,authorize:async(tx,{keyId})=>{
   const fresh=await actor(tx,input.uuid,true);if(fresh.id!==user.id)throw fail('Your Minecraft account link changed.',403);
   const p=await permission(tx,fresh,input.kind,input.id,true);if(!p.member||p.version!==input.authorityVersion)throw fail('Your organisation deed changed. Reopen the menu.',403);
   const old=await tx.first('SELECT snapshot_json,revision FROM site_claim_registry WHERE organisation_kind=? AND organisation_id=? FOR UPDATE',[input.kind,input.id]);
   let result,stateName='completed',expires=clock()+90000;
   if(input.action==='set-home'){
    if(!p.manage)throw fail('Current organisation management is required.',403);
    const location=gameHomeLocation(input.location);
    if(Number(old?.revision||0)!==input.expectedRevision)throw fail('Your Home Block record changed. Reopen the menu.');
    const existing=old?JSON.parse(old.snapshot_json):null,move=existing?.relocation?.phase!=='completed'?existing?.relocation:null;
    if(move&&move.phase!=='ready')throw fail('Home Block relocation cleanup is still pending.');
    if(move?.phase==='ready'&&move.toServer!==location.server)throw fail('Place the Home Block on the confirmed relocation world.');
    if((move?.toServer||p.homeServer)&&(move?.toServer||p.homeServer)!==location.server)throw fail('Set this Home Block on its registered House world.');
    if(input.kind==='clan'&&move){const choice=await tx.first('SELECT ch.faction FROM site_clans c JOIN site_game_links l ON l.user_id=c.owner_id JOIN site_character_choices ch ON ch.minecraft_uuid=l.minecraft_uuid WHERE c.id=?',[input.id]);if(choice&&nativeServer({atreides:'kaladam',harkonnen:'giedermark',corrino:'kaiterhof',ordos:'sigmadraken_iv',fremen:'arrakduin'}[choice.faction])!==location.server)throw fail('The current clan race no longer matches this relocation.');}
    if(existing?.source==='minecraft'&&existing.homeBlock&&['x','y','z'].some(k=>existing.homeBlock.position[k]!==location.position[k])&&!move)throw fail('Confirm a paid Home Block relocation on the website first.');
    if(existing?.homeBlock&&nativeServer(existing.homeBlock.worldName)!==location.server)throw fail('The registered Home Block belongs to another world.');
    // Never silently rewrite upgraded estates or their WorldEdit geometry.
    const staffRelease=existing&&!existing.homeBlock&&!move?await releasedHomeBlockInstruction(tx,input.kind,input.id,old):null;
    if(existing&&!move&&!staffRelease&&(existing.usedChunks!==1||existing.estates?.length!==1))throw fail('This estate needs a scoped relocation; its existing claims were preserved.');
    const active=await currentWars(tx);if(active.some(w=>(w.active||w.reserved)&&(w.attackerId===input.id||w.defenderId===input.id)))throw fail('A Home Block cannot be moved while a war is scheduled or active.');
    if((await extraHomeReservations(tx)).some(w=>w.attackerId===input.id||w.defenderId===input.id))throw fail('A Home Block cannot be moved while a paid Imperial raid is pending or active.');
    const homes=await tx.query('SELECT organisation_kind,organisation_id,snapshot_json FROM site_claim_registry ORDER BY organisation_kind,organisation_id FOR UPDATE');
    if(homes.length>1500)throw fail('The claim registry requires review.');
    for(const other of homes){if(other.organisation_kind===input.kind&&other.organisation_id===input.id)continue;const s=JSON.parse(other.snapshot_json),h=s.source==='minecraft'?s.homeBlock:null;if(h&&h.worldUuid===location.worldUuid&&registeredClaimChunks(s).some(c=>c.x===Math.floor(location.position.x/16)&&c.z===Math.floor(location.position.z/16)))throw fail('Another organisation already owns this estate chunk.');}
    const homeBlock={id:existing?.homeBlock?.id||randomUUID(),worldUuid:location.worldUuid,worldName:location.worldName,position:location.position};
    const region=worldGuardHomeRegion(input.id,location.position,{organisationKind:input.kind,ownerUuid:input.uuid});
    const snapshot={...existing,organisationId:input.id,source:'minecraft',keyId,tier:existing?.tier||(input.kind==='clan'?'BC_T0':input.kind==='company'?'BCO_T0':'PBC_T0'),usedChunks:1,homeBlock,estates:[{id:existing?.estates?.[0]?.id||randomUUID(),name:p.name+' · Home Estate',worldName:location.worldName,chunks:1,state:'active',worldguard:region}]};
    if(move){snapshot.relocation={...existing.relocation,phase:'completed',completedAt:clock()};if(input.kind==='clan')await tx.query('UPDATE site_clans SET home_world=? WHERE id=?',[existing.relocation.worldKey,input.id]);await tx.query("UPDATE jarvis_game_organisation_actions SET state='completed' WHERE request_id=? AND action_id='home-relocate'",[existing.relocation.requestId]);}
    const revision=Number(old?.revision||0)+1;
    if(old)await tx.query('UPDATE site_claim_registry SET snapshot_json=?,revision=?,updated_at=? WHERE organisation_kind=? AND organisation_id=?',[JSON.stringify(snapshot),revision,clock(),input.kind,input.id]);
    else await tx.query('INSERT INTO site_claim_registry(organisation_kind,organisation_id,snapshot_json,revision,updated_at) VALUES(?,?,?,?,?)',[input.kind,input.id,JSON.stringify(snapshot),revision,clock()]);
    result={ok:true,keyId,requestId:input.requestId,homeBlock:{...homeBlock,source:'minecraft',revision},message:'Home Block recorded. Native projection follows this key.'};
   }else if(input.action==='expand-claim'){
    if(!p.manage)throw fail('Current organisation management is required.',403);
    const existing=old?JSON.parse(old.snapshot_json):null,location=gameHomeLocation(input.location);
    if(!existing?.homeBlock||existing.source!=='minecraft'||existing.homeBlock.worldUuid!==location.worldUuid||nativeServer(existing.homeBlock.worldName)!==location.server)throw fail('Stand on this organisation’s registered home planet to expand its estate.');
    if(Number(old.revision)!==input.expectedRevision)throw fail('Your estate changed. Refresh before expanding.');
    const active=await currentWars(tx);if(active.some(w=>(w.active||w.reserved)&&(w.attackerId===input.id||w.defenderId===input.id)))throw fail('The estate cannot be expanded while a war is scheduled or active.');
    if((await extraHomeReservations(tx)).some(w=>w.attackerId===input.id||w.defenderId===input.id))throw fail('The estate cannot be expanded while a paid Imperial raid is pending or active.');
    const plan=await claimPlan(input.kind,input.id,existing.tier);
    const rows=await tx.query('SELECT organisation_kind,organisation_id,snapshot_json FROM site_claim_registry ORDER BY organisation_kind,organisation_id FOR UPDATE');if(rows.length>1500)throw fail('The claim registry requires review.');
    const others=rows.filter(r=>r.organisation_kind!==input.kind||r.organisation_id!==input.id).map(r=>JSON.parse(r.snapshot_json));
    const snapshot={...expandRegisteredClaim(existing,input.direction,plan.chunks,others),tier:plan.code,keyId},revision=Number(old.revision)+1;
    await tx.query('UPDATE site_claim_registry SET snapshot_json=?,revision=?,updated_at=? WHERE organisation_kind=? AND organisation_id=?',[JSON.stringify(snapshot),revision,clock(),input.kind,input.id]);
    result={ok:true,keyId,requestId:input.requestId,usedChunks:snapshot.usedChunks,capacity:plan.chunks,revision,message:'Estate recorded: '+snapshot.usedChunks+' / '+plan.chunks+' chunks. Native claim projection follows this key.'};
   }else{
    const companyHome=input.kind==='company' && input.action==='travel-home';
    if(!boardingOpen(clock()) && (!companyHome || (await currentWars(tx)).some(w=>w.active)))throw fail('Boarding opens at :00, :20 and :40 for five minutes.');
    const row=state[arrays[input.kind]].find(r=>r.id===input.id&&r.lifecycle==='active');if(!row)throw fail('The current organisation is unavailable.');
    if(input.action==='war-transport'){const wars=await currentWars(tx);state.wars=wars;}
    const destination=transportDestination(state,input.kind,row,input.action,input.warKeyId,input.uuid);
    const target=await tx.first('SELECT snapshot_json,revision FROM site_claim_registry WHERE organisation_kind=? AND organisation_id=? FOR UPDATE',[destination.organisationKind,destination.organisationId]);
    if(!target||Number(target.revision)!==destination.homeBlock.revision||JSON.parse(target.snapshot_json).homeBlock?.id!==destination.homeBlock.id)throw fail('The destination changed. Reopen the menu.');
    await tx.query("UPDATE jarvis_game_organisation_actions SET state='cancelled' WHERE account_id=? AND minecraft_uuid=? AND state='pending'",[user.id,input.uuid]);
    result={ok:true,keyId,requestId:input.requestId,uuid:input.uuid,kind:input.kind,id:input.id,authorityVersion:p.version,action:input.action,warKeyId:destination.warKeyId||null,destination:{...destination,server:nativeServer(destination.homeBlock.worldName)},expiresAt:expires};stateName='pending';
   }
   await tx.query('INSERT INTO jarvis_game_organisation_actions(request_id,key_id,account_id,minecraft_uuid,action_id,input_hash,result_json,state,expires_at,created_at) VALUES(?,?,?,?,?,?,?,?,?,?)',[input.requestId,keyId,user.id,input.uuid,input.action,digest,JSON.stringify(result),stateName,expires,clock()]);
   await tx.query('INSERT INTO account_audit(id,actor_id,action,details,created_at) VALUES(?,?,?,?,?)',[randomUUID(),user.id,'game-organisation-'+input.action,JSON.stringify({keyId,requestId:input.requestId,kind:input.kind,id:input.id}),clock()]);
  }});
  const saved=await first(db,'SELECT result_json FROM jarvis_game_organisation_actions WHERE request_id=?',[input.requestId]);if(!saved)throw fail('The recorded action requires review.');return JSON.parse(saved.result_json);
 }
 async function arrival(input){
  const user=await actor(db,input.uuid),rows=await db.query("SELECT * FROM jarvis_game_organisation_actions WHERE minecraft_uuid=? AND account_id=? AND state='pending' AND expires_at>? ORDER BY created_at DESC LIMIT 10",[input.uuid,user.id,clock()]);
  for(const row of rows){const result=JSON.parse(row.result_json);if(result.destination.server!==input.server)continue;
   const p=await permission(db,user,result.kind,result.id);if(!p.member||p.version!==result.authorityVersion)continue;
   const state=await readState(),current=state[arrays[result.kind]].find(r=>r.id===result.id);if(!current)continue;
   let desired;try{desired=transportDestination(state,result.kind,current,result.action,result.warKeyId,input.uuid);}catch{continue;}
   if(JSON.stringify(desired)!==JSON.stringify(({organisationKind:result.destination.organisationKind,organisationId:result.destination.organisationId,...(result.destination.warKeyId?{warKeyId:result.destination.warKeyId}:{}),homeBlock:result.destination.homeBlock})))continue;
   if(input.action==='delivered'){
    if(input.requestId!==result.requestId)continue;
    await db.query("UPDATE jarvis_game_organisation_actions SET state='delivered' WHERE request_id=? AND state='pending' AND expires_at>?",[result.requestId,clock()]);return {ok:true,delivered:true};
   }return result;
  }return {ok:true,pending:false};
 }
 async function branding(input){
  const user=await actor(db,input.uuid);
  const current=await permission(db,user,input.kind,input.id);
  if(!current.member)throw fail('Current organisation membership is required.',403);
  let logoPng=null,mentat=null;
  if(input.kind==='protected'){
   const office=PUBLIC_OFFICES.find(o=>politicalOfficeId(o.key)===input.id);
   const advisor=HOUSE_MENTATS[office.key]||HOUSE_MENTATS[office.faction];
   if(advisor)mentat={name:MENTAT_NAMES[advisor],portrait:systemPortrait(advisor).cell};
   if(typeof office.art==='string'&&/^[a-z0-9_-]+\.(?:png|webp)$/.test(office.art)){
    try{
     const source=await readFile(new URL('../web/assets/seals/'+office.art,import.meta.url));
     logoPng=(await normalizeLogo(source,{png:true})).toString('base64');
    }catch{/* Keep the menu available if its emblem is missing. */}
   }
  }else{
   const query=input.kind==='clan'?'SELECT image_blob FROM site_clan_emblems WHERE clan_id=?':'SELECT image_blob FROM site_company_emblems WHERE company_id=?';
   const logo=await first(db,query,[input.id]);
   if(logo?.image_blob)try{logoPng=(await normalizeLogo(logo.image_blob,{png:true})).toString('base64');}catch{/* Keep the menu available. */}
  }
  return {ok:true,logoPng,mentat};
 }
 return {list,execute,arrival,branding};
}
export function createGameOrganisationsAPI(db,keys,settings,options={}){
 const service=keys?createGameOrganisations(db,keys,options):null;
 return async request=>{
  if(request.method!=='POST')return json({message:'Method not allowed'},405);
  if(!gameAuthorized(request,settings))return json({message:'Unauthorized'},401);
  if(!service)return json({message:'Organisation service unavailable'},503);
  if(new URL(request.url).search||!/^application\/json(?:;|$)/i.test(request.headers.get('content-type')||''))return json({message:'Invalid request'},400);
  const raw=await request.text();if(raw.length>4096)return json({message:'Request too large'},413);
  let b;try{b=JSON.parse(raw);}catch{return json({message:'Invalid JSON'},400);}
  if(!b||!validUuid(b.uuid)||!['list','branding','set-home','expand-claim','travel-home','war-transport','arrive','delivered'].includes(b.action))return json({message:'Invalid fields'},400);
  if(b.action==='branding'){
   if(Object.keys(b).sort().join(',')!=='action,id,kind,uuid'||!Object.hasOwn(arrays,b.kind)||!validUuid(b.id))return json({message:'Invalid branding fields'},400);
   try{return json(await service.branding(b));}catch(error){return json({message:error.status?error.message:'Organisation branding is temporarily unavailable'},error.status||503);}
  }
  if(b.action==='delivered'&&!validUuid(b.requestId))return json({message:'Invalid delivery reference'},400);
  const fields=b.action==='list'?['action','uuid']:['arrive','delivered'].includes(b.action)?['action','uuid','server',...(b.action==='delivered'?['requestId']:[])]:['action','uuid','kind','id','requestId','authorityVersion',...(['set-home','expand-claim'].includes(b.action)?['location','expectedRevision','confirmed',...(b.action==='expand-claim'?['direction']:[])]:b.action==='war-transport'?['warKeyId']:[])];
  if(b.action==='expand-claim'&&(!CLAIM_DIRECTIONS.includes(b.direction)||b.confirmed!==true||!Number.isSafeInteger(b.expectedRevision)||b.expectedRevision<1))return json({message:'Confirm a valid expansion and current estate revision'},400);
  if(Object.keys(b).some(k=>!fields.includes(k))||b.action!=='list'&&(['arrive','delivered'].includes(b.action)?!NATIVE_SERVERS.includes(b.server):!arrays[b.kind]||!validUuid(b.id)||!validUuid(b.requestId)||!(Number.isSafeInteger(b.authorityVersion)&&b.authorityVersion>0||validUuid(b.authorityVersion))||b.action==='set-home'&&(b.confirmed!==true||!Number.isSafeInteger(b.expectedRevision)||b.expectedRevision<0)||b.action==='war-transport'&&!validUuid(b.warKeyId)))return json({message:'Invalid fields'},400);
  try{return json(await (b.action==='list'?service.list(b.uuid):['arrive','delivered'].includes(b.action)?service.arrival(b):service.execute(b)));}catch(error){return json({message:error.status?error.message:'Organisation action is temporarily unavailable'},error.status||503);}
 };
}
