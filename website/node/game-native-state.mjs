import {createHash} from 'node:crypto';
import {gameAuthorized,json} from './game-link.mjs';
import {readClanDeed,clanDeedAuthority} from './clan-deeds.mjs';
import {readCompanyDeed} from './company-deeds.mjs';
import {boardReadStore,createBoardDeedResolver} from './board-deed-source.mjs';
import {readPassiveOrder} from './political-passive-orders.mjs';
import {PUBLIC_OFFICES} from './public-government.mjs';
import {politicalOfficeId} from './political-office-charters.mjs';
import {currentOfficeController} from './entity-relations.mjs';
import {isClandestineInstitution} from './clandestine-identity.mjs';
import {createRebellionQuests} from './rebellion-quests.mjs';
import {readOrganisationMotd} from './organisation-motd.mjs';
import {nativeServer,scopeNativeState,NATIVE_SERVERS} from './native-server-scope.mjs';
import {registeredClaimChunks} from './game-claim-expansion.mjs';
import {projectMilitaryClans} from './war-military-projection.mjs';

const digest=value=>createHash('sha256').update(JSON.stringify(value)).digest('hex');
const bounded=(rows,max)=>{if(rows.length>max)throw Error('Native inventory exceeds supported batch');return rows;};
export function nativeClanControllerIds(deed,authority){return [...new Set([deed.owner?.id,...(deed.root===deed.clan.id?[deed.heir?.id]:[]),...(authority.parentControllerIds||[])].filter(Boolean))].sort();}
export function nativeHomeBlock(snapshot,revision){return snapshot?.source==='minecraft'&&snapshot.homeBlock?{...snapshot.homeBlock,revision:Number(revision),source:'minecraft'}:null;}
// A consumer view of current deeds/keys, not a new organisation or permission store.
// Initial creation and later edits/deletions use this same projection.
export async function readGameNativeState(db,{clock=Date.now}={}){
 const read=async store=>{
  const reader=boardReadStore(store,db),now=clock();
  const identities=bounded(await store.query('SELECT a.id,a.username,l.minecraft_uuid,p.total_xp reputation_xp,p.level_no reputation_level FROM site_accounts a JOIN site_game_links l ON l.user_id=a.id LEFT JOIN jarvis_pol_progression_accounts p ON p.account_id=a.id ORDER BY a.id LIMIT 5001'),5000);
  const people=new Map(identities.map(p=>[p.id,{uuid:p.minecraft_uuid.toLowerCase(),name:p.username,reputation:p.reputation_level===null?null:{xp:Number(p.reputation_xp),level:Number(p.reputation_level)}}]));
  const parentRows=bounded(await store.query('SELECT child_kind,child_id,parent_kind,parent_id,key_id,relation_origin FROM jarvis_entity_relations ORDER BY child_kind,child_id LIMIT 1001'),1000);
  const parent=(kind,id)=>{const p=parentRows.find(r=>r.child_kind===kind&&r.child_id===id);return p?{kind:p.parent_kind,id:p.parent_id,keyId:p.key_id,origin:p.relation_origin}:null;};
  const clans=[],companies=[],offices=[],review=[],relocations=[];
  const roster=members=>members.filter(m=>people.has(m.id)).map(m=>({...people.get(m.id),role:m.role||m.clan_role,binding:m.binding||null})).sort((a,b)=>a.uuid.localeCompare(b.uuid));
  for(const row of bounded(await store.query('SELECT c.id,c.name,c.active,i.institution_key FROM site_clans c LEFT JOIN site_clan_institutions i ON i.clan_id=c.id ORDER BY c.id LIMIT 501'),500)){
   if(Number(row.active)!==1){clans.push({id:row.id,lifecycle:'archived'});continue;}
   try{
    const deed=await readClanDeed(reader,row.id);if(!deed.owner&&!row.institution_key)throw Error('Unresolved owner');
    const p=parent('clan',row.id)||(deed.clan.parent_clan_id?{kind:'clan',id:deed.clan.parent_clan_id,keyId:null}:null);
    const authority=await clanDeedAuthority(reader,deed.owner?.id||'',row.id),managers=nativeClanControllerIds(deed,authority).filter(id=>people.has(id)).map(id=>people.get(id));
    const record={id:row.id,name:deed.clan.name,tag:deed.clan.tag,description:deed.clan.description,lifecycle:'active',protected:!!row.institution_key,hidden:isClandestineInstitution('clan',row.id),version:deed.version,parent:p,members:roster(deed.candidates.filter(m=>m.clan_id===row.id)),managers,source:{kind:'clan-deed',id:row.id}};
    record.ownerUuid=people.get(deed.owner?.id)?.uuid||null;record.homeServer=nativeServer(deed.clan.home_world);record.fingerprint=digest(record);clans.push(record);
   }catch{review.push({kind:'clan',id:row.id});}
  }
  for(const row of bounded(await store.query('SELECT c.id,c.status,i.institution_key FROM corrino_companies c LEFT JOIN site_company_institutions i ON i.company_id=c.id ORDER BY c.id LIMIT 501'),500)){
   if(row.status==='pending')continue;
   if(!['active','converted-order'].includes(row.status)){companies.push({id:row.id,lifecycle:'archived'});continue;}
   try{
    // Converted political orders retain their separate office authority.
    if(row.status==='converted-order'){
     const orderRow=await reader.first('SELECT id FROM political_passive_orders WHERE legacy_company_id=?',[row.id]);
     const order=orderRow&&await readPassiveOrder(reader,orderRow.id);if(!order)throw Error('Unresolved Order deed');
     const resolved=await createBoardDeedResolver(reader)(reader,'company',row.id);
     const record={id:row.id,name:resolved.organisation.name,lifecycle:'active',protected:true,hidden:false,version:Number(order.version),parent:{kind:'politics',id:order.parent_office,keyId:order.staff_key_id},members:roster(resolved.policy.members),source:resolved.source};
     record.fingerprint=digest(record);companies.push(record);continue;
    }
    const deed=await readCompanyDeed(reader,row.id),p=parent('company',row.id);
    const record={id:row.id,name:deed.company.name,lifecycle:'active',protected:!!row.institution_key,hidden:isClandestineInstitution('company',row.id),version:deed.version,parent:p,members:roster(deed.members),managers:deed.controllers.filter(id=>people.has(id)).map(id=>people.get(id)),source:{kind:'company-deed',id:row.id}};
    record.ownerUuid=people.get(deed.company.owner_account_id)?.uuid||null;
    record.fingerprint=digest(record);companies.push(record);
   }catch{review.push({kind:'company',id:row.id});}
  }
  for(const office of PUBLIC_OFFICES){
   const charter=await reader.first('SELECT staff_key_id FROM political_office_charters WHERE office_key=?',[office.key]);if(!charter)continue;
   const owner=await currentOfficeController(reader,office.key,now);
   const record={id:politicalOfficeId(office.key),officeKey:office.key,name:office.scope,protected:true,lifecycle:'active',leader:owner?people.get(owner.userId)||null:null,source:{kind:'office-deed',keyId:charter.staff_key_id,termId:owner?.termId||null}};
   if(owner){
    try{const resolved=await createBoardDeedResolver(reader,{clock,readOnly:true})(reader,'politics',record.id);if(resolved.organisation.lifecycle!=='active'||resolved.source.refs?.charterKeyId!==charter.staff_key_id||resolved.source.refs?.termId!==owner.termId)throw Error('Political military deed requires review');record.members=roster(resolved.policy.members);record.source.version=resolved.source.version;}
    catch{review.push({kind:'military',id:record.id});record.militaryReview=true;record.members=[];}
   }else record.members=[];
   record.fingerprint=digest(record);offices.push(record);
  }
  for(const [kind,records]of [['clan',clans],['company',companies],['protected',offices]])for(const record of records){
   if(record.lifecycle!=='active')continue;
   const order=record.source?.kind==='passive-order-deed';
   record.motd=await readOrganisationMotd(reader,order||kind==='protected'?'politics':kind,order?record.source.id:record.id);
   const claim=await reader.first('SELECT snapshot_json,revision FROM site_claim_registry WHERE organisation_kind=? AND organisation_id=?',[kind,record.id]);
   const snapshot=claim?JSON.parse(claim.snapshot_json):null;
   record.claimRevision=Number(claim?.revision||0);
   record.homeServer??=nativeServer(snapshot?.homeBlock?.worldName);
   record.homeBlock=nativeHomeBlock(snapshot,claim?.revision);
   record.claimTier=snapshot?.tier||null;record.claimedChunks=registeredClaimChunks(snapshot);record.usedChunks=record.claimedChunks.length;
   const relocation=snapshot?.relocation;
   if(relocation&&['cleanup','ready'].includes(relocation.phase)){
    record.homeServer=relocation.toServer;
    if(relocation.phase==='cleanup'){
     record.lifecycle='archived';
     relocations.push({kind,id:record.id,requestId:relocation.requestId,keyId:relocation.keyId,server:relocation.fromServer});
    }
   }
   record.fingerprint=digest({...record,fingerprint:undefined});
  }
  const wars=await createRebellionQuests(reader,null,{clock}).nativeWars();
  const imperial=offices.find(o=>o.officeKey==='emperor');const imperialAppearance=imperial?.leader&&imperial.source?.termId?{uuid:imperial.leader.uuid,name:imperial.leader.name,term:imperial.source.termId}:null;
  return {ok:true,schema:1,observedAt:now,clans,companies,offices,wars,review,relocations,imperialAppearance};
 };
 return db.readSnapshot?db.readSnapshot(read):read(db);
}

export function createGameNativeStateAPI(db,settings,{read=()=>readGameNativeState(db)}={}){
 return async request=>{
  if(request.method!=='POST')return json({message:'Method not allowed'},405);
  if(!gameAuthorized(request,settings))return json({message:'Unauthorized'},401);
  if(new URL(request.url).search||!/^application\/json(?:;|$)/i.test(request.headers.get('content-type')||''))return json({message:'Invalid request'},400);
  const raw=await request.text();if(raw.length>128)return json({message:'Invalid request'},400);
  let body;try{body=JSON.parse(raw);if(!body||body.action!=='read'||Object.keys(body).some(k=>!['action','server'].includes(k))||body.server!==undefined&&!NATIVE_SERVERS.includes(body.server))return json({message:'Invalid fields'},400);}catch{return json({message:'Invalid JSON'},400);}
  try{let state=await read();if(settings.MILITARY_PROJECTION_ENABLED==='true')state=projectMilitaryClans(state);return json(body.server?scopeNativeState(state,body.server):state);}catch{return json({message:'Native key view is temporarily unavailable'},503);}
 };
}
