import {letoContact,letoRewards} from './leto-quest-evidence.mjs';
import {housePrologueState,HOUSE_MENTOR_CONTACTS} from './house-prologue.mjs';
import {gameAuthorized,validUuid,json} from './game-link.mjs';
import {questChannel} from '../control-panel/public/cp-v2/cp-v2-quest-channels.mjs';
import {MISSION_BRANCHES} from '../control-panel/public/cp-v2/cp-v2-progression-catalogue.mjs';
import {meatTurninForMetric,meatTurninRequest} from './fremen-meat-turnin.mjs';
import {polSupplyTask} from '../control-panel/public/cp-v2/cp-v2-pol-supply-policy.mjs';
import {supplyRequest} from './pol-supply-evidence.mjs';
import {createSystemCharacters} from './system-characters.mjs';
import {systemPortrait} from '../control-panel/public/cp-v2/cp-v2-mentat-portraits.mjs';
import {xpReport} from '../control-panel/public/cp-v2/cp-v2-progression-sidebar.mjs';

const personalBranches=[...MISSION_BRANCHES.filter(branch=>branch.id!=='discoveries').map(({id,title})=>({id,title})),{id:'acquisitions',title:'Acquisitions'}];

// The existing game credential identifies the connector. Player identity is
// resolved again from the current central link for every underlying operation.
export function createGameQuestsAPI(db,settings,{personal=null,pol=null,starter=null,research=null,refits=null,dossiers=null,cargo=null,keys=null}={}){
 async function resolve(uuid){
  const rows=await db.query("SELECT a.id,a.username,a.display_name,a.role FROM site_accounts a JOIN site_game_links l ON l.user_id=a.id WHERE LOWER(l.minecraft_uuid)=? AND a.password_hash NOT LIKE '!%' AND a.role NOT IN ('system_account','official_account','memorial')",[uuid.toLowerCase()]);
  return rows.length===1&&validUuid(rows[0].id)?rows[0]:null;
 }
 return async request=>{
  if(!gameAuthorized(request,settings))return json({message:'Unauthorized'},401);
  const url=new URL(request.url);if(url.pathname!=='/internal/game/quests')return json({message:'Quest route not found.'},404);
  if(request.method!=='POST')return json({message:'Method not allowed.'},405);
  if(url.search||!/^application\/json(?:;|$)/i.test(request.headers.get('content-type')||''))return json({message:'A JSON quest action without identity overrides is required.'},400);
  const reader=request.body?.getReader();if(!reader)return json({message:'Quest action required.'},400);
  let input;
  try{const chunks=[];let size=0;while(true){const {done,value}=await reader.read();if(done)break;size+=value.byteLength;if(size>4096){await reader.cancel();return json({message:'Quest request too large.'},413);}chunks.push(value);}input=JSON.parse(Buffer.concat(chunks).toString('utf8'));}
  catch{return json({message:'Invalid quest action.'},400);}finally{reader.releaseLock();}
  if(input?.action==='read_leto_rewards'){
   if(!db.letoQuestEnabled)return json({message:'The Golden Path is unavailable.'},503);
   if(Array.isArray(input)||Object.keys(input).length!==2||!validUuid(input.uuid))return json({message:'A player UUID is required.'},400);
   try{
    const player=await resolve(input.uuid);if(!player)return json({message:'Link an active personal Minecraft account first.'},403);
    return json({ok:true,uuid:input.uuid.toLowerCase(),items:await letoRewards(db,player.id)});
   }catch{return json({message:'The Golden Path rewards remain available for retry.'},503);}
  }
  if(input?.action==='login_settle'){
   if(!input||typeof input!=='object'||Array.isArray(input)||Object.keys(input).some(k=>!['action','uuid'].includes(k))||!validUuid(input.uuid))return json({message:'A player UUID is required.'},400);
   try{
    const user=await resolve(input.uuid);if(!user)return json({message:'Link an active personal Minecraft account first.'},403);
    const actor={...user,revalidate:()=>resolve(input.uuid)},settled=[];let failed=0;
    for(const [kind,runtime] of [['personal',personal],['pol',pol]]){
     if(!runtime?.quests?.settleCompleted)continue;
     try{await runtime.collect?.(actor);const result=await runtime.quests.settleCompleted(actor);for(const row of result.settled)settled.push({...row,kind});failed+=result.failed;if(result.settled.length)await runtime.quests.processCompletions?.({accountId:actor.id});}catch{failed++;}
    }
    return json({ok:true,settled,failed});
   }catch{return json({message:'The quest payout was not confirmed. It will be retried on your next login.'},503);}
  }
  const refine=input?.action==='prepare_refine';
  const equipment=input?.action==='prepare_starter';
  const meatTurnin=input?.action==='prepare_husbandry_turnin',supply=input?.action==='prepare_pol_supply',dossier=input?.action==='dossier_step',cargoAction=input?.action==='prepare_pol_cargo',cargoPartner=input?.action==='cargo_partner';
  const rd=input?.action==='prepare_research';
  const workshop=input?.action==='prepare_refit',reading=['read','read_refits'].includes(input?.action);
  const allowed=reading?['action','uuid','kind','npcRole']:dossier?['action','uuid','kind','definitionId','requestId','confirmed','npcRole','npcUuid','stage','answer']:cargoAction?['action','uuid','kind','definitionId','requestId','confirmed','npcRole','npcUuid','server','phase']:cargoPartner?['action','uuid','kind','definitionId','requestId','confirmed','npcRole','npcUuid','server','phase','partnerId','pairId']:workshop?['action','uuid','kind','owner','snapshot','requestId','confirmed','server','npcUuid']:equipment?['action','uuid','kind','definitionId','requestId','confirmed','server','npcUuid','operation','access']:refine||rd||meatTurnin||supply?['action','uuid','kind','definitionId','requestId','confirmed','server','npcUuid']:input?.action==='start'?['action','uuid','kind','definitionId','requestId','confirmed']:['action','uuid','kind','definitionId','requestId','revision','confirmed'];
  if(!input||typeof input!=='object'||Array.isArray(input)||Object.keys(input).some(k=>!allowed.includes(k))||!['read','read_refits','prepare_refit','start','claim','prepare_refine','prepare_starter','prepare_research','prepare_husbandry_turnin','prepare_pol_supply','dossier_step','prepare_pol_cargo','cargo_partner'].includes(input.action)||!['personal','pol'].includes(input.kind)||!validUuid(input.uuid))return json({message:'Choose a valid linked-player quest action.'},400);
  if(!reading&&(input.confirmed!==true||!validUuid(input.requestId)||!workshop&&(typeof input.definitionId!=='string'||input.definitionId.length>64)||input.action==='claim'&&(!Number.isSafeInteger(input.revision)||input.revision<1)))return json({message:'Confirm the selected quest and its current reward revision.'},400);
  const runtime=input.kind==='pol'?pol:personal;if(!runtime?.quests)return json({message:'The central quest service is unavailable.'},503);
  try{
   const user=await resolve(input.uuid);if(!user)return json({message:'Link an active personal Minecraft account first.'},403);
   const actor={...user,revalidate:()=>resolve(input.uuid)};
   if(input.action==='read_refits'||workshop){if(!refits||input.kind!=='pol')return json({message:'The organisation workshop is unavailable.'},503);return json(workshop?await refits.prepare(actor,input):await refits.list(actor));}
   await runtime.collect?.(actor);
   const journal=await runtime.quests.list(actor);
   if(input.action==='read'){let npcFaction=null,npcContact=null,housePrologue=null;if(input.npcRole!==undefined){if(typeof input.npcRole!=='string'||! /^[a-z_]{1,32}$/.test(input.npcRole)||input.kind==='personal'&&!Object.values(HOUSE_MENTOR_CONTACTS).includes(input.npcRole))return json({message:'Invalid quest contact.'},400);try{const rows=await db.query('SELECT faction FROM site_character_choices WHERE user_id=? AND minecraft_uuid=?',[user.id,input.uuid.toLowerCase()]);if(rows.length===1)npcFaction=rows[0].faction;}catch{/* Missing faction never authorises a faction NPC. */}try{const contact=await createSystemCharacters(db,null,{authorizeOperator:async()=>false}).inspect(input.npcRole);if(contact?.capabilities.includes('quest.issue'))npcContact={key:input.npcRole,name:contact.name,role:contact.characterRole,avatar:systemPortrait(contact.username)};}catch{/* Invalid or revoked system character is not presented as an issuer. */}if(input.kind==='personal')housePrologue=await housePrologueState(db,keys,actor,input.uuid);if(db.letoQuestEnabled&&input.kind==='pol')npcContact??=letoContact(input.npcRole);if(input.npcRole==='imperial_attendant')npcContact={key:input.npcRole,name:'Imperial attendant',role:'Imperial audience · representation',avatar:systemPortrait('imperial_attendant')};}const quests=input.npcRole&&(dossiers||cargo)&&input.kind==='pol'?await Promise.all(journal.quests.map(async q=>{if(!["active","completed"].includes(q.state)){const initial=q.canStart&&input.npcRole==="edric"?await cargo?.initialContact?.(actor,q.id,input.uuid):null;return initial?{...q,cargo:initial}:q;}const current=await dossiers?.presentation(actor,q,input.npcRole),shipment=await cargo?.presentation(actor,q,input.uuid);return current||shipment?{...q,...(current?{dossier:current}:{}),...(shipment?{cargo:shipment}:{})}:q;})):journal.quests;return json({ok:true,...journal,quests,branches:journal.branches||(input.kind==='personal'?personalBranches:[]),kind:input.kind,npcFaction,npcContact,housePrologue,npcSummary:input.npcRole?((r)=>r?{level:r.level,xp:r.xp,nextXP:r.nextXP,percent:r.percent}:null)(xpReport(journal)):null});}
   const quest=journal.quests?.find(q=>q.id===input.definitionId);
   if(!quest)return json({message:'This quest is not in the current mission journal.'},409);
   if(cargoPartner){if(!cargo?.partner||input.kind!=='pol')return json({message:'Cooperative cargo assignments are unavailable.'},503);return json(await cargo.partner(actor,input,quest));}
   if(cargoAction){if(!cargo||input.kind!=='pol')return json({message:'This cargo mission is unavailable.'},503);return json(await cargo.prepare(actor,input,quest));}
   if(dossier){if(!dossiers||input.kind!=='pol')return json({message:'This mission contact is unavailable.'},503);const receipt=await dossiers.advance(actor,input,quest);if(receipt.complete)await runtime.collect?.(actor);return json(receipt);}
   if(supply){const task=polSupplyTask(quest.id);if(!db.polSupplyEnabled||input.kind!=='pol'||!task||input.server!==task.server||!validUuid(input.npcUuid)||quest.state==='claimed'||quest.canClaim||!quest.canStart&&quest.state!=='active')return json({message:'Visit the named quest contact with the current supply mission.'},409);if(task.faction){const current=await db.query('SELECT faction FROM site_character_choices WHERE user_id=? AND minecraft_uuid=?',[actor.id,input.uuid.toLowerCase()]);if(current.length!==1||current[0].faction!==task.faction)return json({message:'Current House affiliation required.'},403);}await runtime.quests.start(actor,{definitionId:quest.id});return json({ok:true,allowed:true,action:'prepare_pol_supply',playerUuid:input.uuid.toLowerCase(),server:task.server,role:task.role,npcUuid:input.npcUuid,definitionId:quest.id,requestId:supplyRequest(actor.id,'S01',quest.id),kind:task.kind,item:task.item,quantity:task.quantity,expiresAt:Date.now()+30000});}
   if(meatTurnin){const track=meatTurninForMetric(quest.metric);if(input.kind!=='pol'||input.server!=='arrakis'||!validUuid(input.npcUuid)||!track||quest.state==='claimed'||quest.canClaim||!quest.canStart&&!['active','completed'].includes(quest.state))return json({message:'Visit Shadout Mapes on Arrakis with the current cooked Jerboa meat quest.'},409);await runtime.quests.start(actor,{definitionId:quest.id});return json({ok:true,allowed:true,action:'prepare_husbandry_turnin',playerUuid:input.uuid.toLowerCase(),server:'arrakis',npcUuid:input.npcUuid,definitionId:quest.id,requestId:meatTurninRequest(actor.id,quest.id),quantity:track.units,expiresAt:Date.now()+30000});}
   if(rd){if(!research||input.kind!=='pol'||!quest.research||!quest.canStart&&!['active','completed'].includes(quest.state))return json({message:'Complete the preceding research and visit Gurney Halleck.'},409);await runtime.quests.start(actor,{definitionId:quest.id});return json(await research.prepare(actor,input));}
   if(equipment){
    if(!starter||input.kind!=='personal'||!['S1-H-01','S1-H-02'].includes(quest.id)||!quest.canStart&&!['active','completed','claimed'].includes(quest.state)||input.operation==='obtain'&&quest.id!=='S1-H-01'||input.operation!=='obtain'&&quest.id!=='S1-H-02')return json({message:'Complete the preparation quests and reopen /start.'},409);
    return json(await starter.prepare(actor,input));
   }
   if(refine){
    if(input.kind!=='pol'||input.server!=='arrakis'||!validUuid(input.npcUuid)||!['POL-ELYTRA-REFINE','POL-ELYTRA-CONTAMINATE','POL-SPICE-UPGRADE-REFINE','POL-SPICE-UPGRADE-CONTAMINATE'].includes(quest.id)||!quest.canStart&&!['active','completed','claimed'].includes(quest.state))return json({message:'Complete the preparation quests and visit the Arrakis refiner.'},409);
    return json({ok:true,allowed:true,action:'prepare_refine',playerUuid:input.uuid.toLowerCase(),requestId:input.requestId,definitionId:quest.id,npcUuid:input.npcUuid,server:'arrakis',expiresAt:Date.now()+30000});
   }
   if(questChannel(quest.executionRequirements)==='website')return json({message:'Complete this website quest in your online mission journal.'},409);
   const result=input.action==='start'?await runtime.quests.start(actor,{definitionId:quest.id}):await runtime.quests.claim(actor,{definitionId:quest.id,revision:input.revision,requestId:input.requestId});
   if(input.action==='claim')await runtime.quests.processCompletions?.({accountId:actor.id});
   return json({ok:true,keyId:result.keyId||result.id,replayed:!!result.replayed,created:!!result.created,...(result.autoNext?{autoNext:result.autoNext,nextQuestId:result.autoNext.nextQuestId}:{})});
  }catch(error){const safe=/^(Quest |Repeatable quest cooldown|Current player identity|Current POL season|Current Personal season|Verified|A matching)/.test(error.message||'');return json({message:safe?error.message:'The quest action was not confirmed. Refresh the journal before retrying.'},409);}
 };
}
