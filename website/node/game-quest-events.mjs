import {HOUSE_MENTOR_CONTACTS,housePrologueState} from './house-prologue.mjs';
import {gameAuthorized,validUuid,json} from './game-link.mjs';
import {createPersonalActivityEvents} from './personal-activity-events.mjs';
import {createPOLActivityEvents} from './pol-activity-events.mjs';
import {createPOLProgressionRuntime} from './progression-pol-runtime.mjs';
import {currentFremen} from './fremen-quest-authority.mjs';
import {FREMEN_HUSBANDRY_TASKS,FREMEN_TURNIN_TRACKS} from '../control-panel/public/cp-v2/cp-v2-fremen-husbandry.mjs';
import {verifiedMeatTurninRequest} from './fremen-meat-turnin.mjs';
import {SMUGGLER_DELIVERY_METRIC,smugglerDeliveryReference} from './smuggler-delivery-evidence.mjs';
import {bountyEvent,bountyReference,hasAcceptedBountyReceipt} from './bounty-quest-evidence.mjs';
import {POL_SUPPLY_TASKS} from '../control-panel/public/cp-v2/cp-v2-pol-supply-policy.mjs';
import {verifiedSupplyRequest} from './pol-supply-evidence.mjs';
import {letoObservation} from './leto-quest-evidence.mjs';

// Only fixed native observations cross this boundary. No supplied account,
// metric, progress, quantity or reward can be interpreted as quest authority.
const servers=new Set(['lobby','arrakis','caladan','giedi-prime','kaitain','sigma-draconis-iv']);
const metrics={arrakis_visit:'arrakduin-visit',active_minute:'arrakduin-active-minutes',equipment_use:'equipment-use',spice_harvest:'spice-harvest',citizen_introduction:'citizen-introduction',house_mentor_intro:'house-prologue-mentat',smuggler_introduction:'pol-smuggler-introduction'};
const fauna=Object.freeze({fauna_jerboa_kill:'pol-jerboa-kill',fauna_jerboa_breed:'pol-jerboa-breed',fauna_chukka_kill:'pol-chukka-kill',fauna_chukka_breed:'pol-chukka-breed'});Object.assign(metrics,fauna);
const husbandry=Object.freeze(Object.fromEntries([...FREMEN_HUSBANDRY_TASKS,...FREMEN_TURNIN_TRACKS].map(t=>[t.kind,t.metric])));Object.assign(metrics,husbandry);
metrics.smuggler_delivery=SMUGGLER_DELIVERY_METRIC;
for(const task of POL_SUPPLY_TASKS)metrics[task.kind]=task.metric;
metrics.bounty_accept='pol-bounty-accepted';metrics.bounty_complete='pol-bounty-completed';
const flight={flight_spice:['arrakis','NORMAL'],flight_refined:['arrakis','NORMAL'],flight_contaminated:['arrakis','NORMAL'],flight_debris:['giedi-prime','NETHER'],flight_scrap:['giedi-prime','NETHER'],flight_gold:['giedi-prime','NETHER'],flight_netherite:['giedi-prime','NETHER'],flight_membrane:['caladan','NORMAL'],flight_iron:['kaitain','NORMAL'],flight_diamond:['sigma-draconis-iv','NORMAL'],flight_crafted:['arrakis','NORMAL'],flight_elytra_acquired:null,flight_merged:null};
for(const kind of Object.keys(flight))metrics[kind]=kind.replaceAll('_','-');
export function createGameQuestEventsAPI(db,keys,settings,{clock=Date.now,events:provided=null,starter=null,research=null,cargo=null}={}){
 const producer=Object.freeze({source:'native-quest-observation'});
 const events=provided||(keys?createPersonalActivityEvents(db,keys,{clock,authorizeProducer:async actor=>actor===producer}):null);
 const polEvents=keys?createPOLActivityEvents(db,keys,{clock,authorizeProducer:async actor=>actor===producer}):null;
 return async request=>{
  if(!gameAuthorized(request,settings))return json({message:'Unauthorized'},401);
  const url=new URL(request.url);
  if(url.pathname!=='/internal/game/quest-events')return json({message:'Not found'},404);
  if(request.method!=='POST'||url.search||!/^application\/json(?:;|$)/i.test(request.headers.get('content-type')||''))return json({message:'A native quest observation is required.'},400);
  const reader=request.body?.getReader();if(!reader)return json({message:'Observation required'},400);
  let input;try{let size=0;const chunks=[];while(true){const {done,value}=await reader.read();if(done)break;size+=value.byteLength;if(size>2048){await reader.cancel();return json({message:'Observation too large'},413);}chunks.push(value);}input=JSON.parse(Buffer.concat(chunks).toString());}catch{return json({message:'Invalid observation'},400);}finally{reader.releaseLock();}
  if(input?.kind==='research_submitted'){if(!research||Object.keys(input).sort().join(',')!=='eventId,kind,occurredAt,server,uuid')return json({message:'Invalid native research receipt'},400);try{return json(await research.record(input));}catch{return json({message:'The physical research receipt remains queued.'},409);}}
  if(['cargo_seal','cargo_pickup','cargo_deliver'].includes(input?.kind)){if(!cargo)return json({message:'Native cargo service unavailable'},503);if(!input||Object.keys(input).sort().join(',')!=='eventId,kind,occurredAt,server,uuid')return json({message:'Invalid cargo receipt fields'},400);try{const result=await cargo.record(input);if(input.kind==='cargo_deliver')for(const accountId of result.accounts||[result.accountId])await createPOLProgressionRuntime(db,keys,{clock}).collect({id:accountId});return json({ok:true,eventId:result.eventId});}catch{return json({message:'Cargo receipt must retain its original mission binding; retry the same event.'},409);}}
  if(['starter_acquired','starter_repaired'].includes(input?.kind)){
   if(!starter)return json({message:'The starter equipment service is unavailable.'},503);
   if(!input||Array.isArray(input)||Object.keys(input).sort().join(',')!=='eventId,kind,occurredAt,server,uuid')return json({message:'Invalid starter receipt fields'},400);
   try{return json(await starter.record(input));}catch{return json({message:'The physical starter receipt could not be verified. It remains queued.'},409);}
  }
  const isLeto=typeof input?.kind==='string'&&input.kind.startsWith('leto_');
  const leto=isLeto?letoObservation(input):null;
  if(isLeto&&(!leto||!validUuid(input.eventId)||!validUuid(input.uuid)||!Number.isSafeInteger(input.occurredAt)||input.occurredAt<=0||input.occurredAt>clock()+30000))return json({message:'Invalid Golden Path observation.'},400);
  if(isLeto&&!db.letoQuestEnabled)return json({message:'The Golden Path is unavailable.'},503);
  const supply=POL_SUPPLY_TASKS.find(t=>t.kind===input?.kind),isFlight=Object.hasOwn(flight,input?.kind||''),isHusbandry=Object.hasOwn(husbandry,input?.kind||''),isFauna=Object.hasOwn(fauna,input?.kind||'')||isHusbandry,isDelivery=input?.kind==='smuggler_delivery',isBounty=['bounty_accept','bounty_complete'].includes(input?.kind),isPOL=isLeto||isFlight||isFauna||isDelivery||isBounty||!!supply||input?.kind==='smuggler_introduction';
  const fields=['eventId','uuid','kind','server','occurredAt',...(input?.kind==='house_mentor_intro'?['npcRole']:isFlight?['quantity','dimension',...(input.kind==='flight_elytra_acquired'?['source']:[])]:isDelivery?['commodity','amount','distance','opposed','source','destination',...(input.startedAt!==undefined?['startedAt']:[])]:isBounty?['source']:input?.kind==='spice_harvest'||isHusbandry?['quantity']:[])];
  if(!isLeto&&(!input||Array.isArray(input)||Object.keys(input).length!==fields.length||fields.some(f=>!Object.hasOwn(input,f))||!validUuid(input.eventId)||!validUuid(input.uuid)||!Object.hasOwn(metrics,input.kind)||!servers.has(input.server)||!isFlight&&!supply&&input.kind!=='citizen_introduction'&&input.kind!=='house_mentor_intro'&&!(input.kind==='smuggler_introduction'&&input.server==='lobby')&&(input.server==='lobby'||input.kind!=='equipment_use'&&input.server!=='arrakis')||!Number.isSafeInteger(input.occurredAt)||input.occurredAt<=0||input.occurredAt>clock()+30000))return json({message:'Invalid observation fields'},400);
  if(input.kind==='house_mentor_intro'&&(input.server!=='lobby'||!Object.values(HOUSE_MENTOR_CONTACTS).includes(input.npcRole)))return json({message:'Meet your matching House Mentat in the Guild lobby.'},400);
  if(isFlight&&(!Number.isSafeInteger(input.quantity)||input.quantity<1||input.quantity>64||!['NORMAL','NETHER','THE_END'].includes(input.dimension)||flight[input.kind]&&(flight[input.kind][0]!==input.server||flight[input.kind][1]!==input.dimension)||input.kind==='flight_elytra_acquired'&&(!['end','exchange'].includes(input.source)||input.source==='end'&&input.dimension!=='THE_END')))return json({message:'Invalid flight objective location'},400);
  if(input.kind==='flight_merged'&&(input.quantity!==1||input.dimension!=='NORMAL'||input.server==='lobby'))return json({message:'A single completed physical armour merge on a shared-profile planet is required.'},400);
  if(input.kind==='spice_harvest'&&(!Number.isSafeInteger(input.quantity)||input.quantity<1||input.quantity>64))return json({message:'Invalid harvest quantity'},400);
  const turnin=FREMEN_TURNIN_TRACKS.find(t=>t.kind===input.kind);
  if(isHusbandry&&(!Number.isSafeInteger(input.quantity)||input.quantity<1||(turnin?input.quantity!==turnin.units:input.quantity>(['husbandry_leather','husbandry_collect_egg','husbandry_collect_hide','husbandry_hide_paste','husbandry_spice_paste','husbandry_spice_bread','husbandry_spice_cake'].includes(input.kind)?64:1))))return json({message:'Invalid husbandry observation quantity'},400);
  if(!events)return json({message:'Quest evidence is unavailable'},503);
  let deliveryReference=null;if(isDelivery){if(!db.smugglerContractsEnabled)return json({message:'Smuggling contract evidence is unavailable'},503);try{deliveryReference=smugglerDeliveryReference(input);}catch{return json({message:'Invalid native smuggling contract receipt'},400);}}
  if(supply&&(input.server!==supply.server||isLeto&&input.quantity!==supply.quantity))return json({message:'Wrong supply mission world'},400);
  if(isBounty&&!db.bountyQuestsEnabled)return json({message:'Bounty job evidence is unavailable'},503);
  if(isBounty&&(!validUuid(input.source)||bountyEvent(input.kind,input.source.toLowerCase())!==input.eventId.toLowerCase()))return json({message:'Invalid native bounty receipt'},400);
  try{
   const users=await db.query("SELECT a.id FROM site_accounts a JOIN site_game_links l ON l.user_id=a.id WHERE LOWER(l.minecraft_uuid)=? AND a.password_hash NOT LIKE '!%' AND a.role NOT IN ('system_account','official_account','memorial')",[input.uuid]);
   if(users.length!==1)return json({message:'Link an active personal account first.'},403);
   if(input.kind==='house_mentor_intro'){const prologue=await housePrologueState(db,keys,users[0],input.uuid,{clock});if(!prologue.required||prologue.mentor!==input.npcRole)return json({message:'Current House Prologue and matching Mentat required.'},409);}
   if(isFauna){if(!db.faunaQuestsEnabled)return json({message:'Fremen quest evidence is unavailable'},503);if(!await currentFremen(db,users[0].id,{minecraftUuid:input.uuid}))return json({ok:true,eventId:input.eventId,skipped:true});}
   const seasons=await db.query("SELECT season_id FROM "+(isPOL?'jarvis_pol_progression_seasons':'jarvis_progression_seasons')+" WHERE state='active' AND starts_at<=? AND ends_at>?",[input.occurredAt,Math.max(clock(),input.occurredAt)]);
   if(seasons.length!==1||seasons[0].season_id!=='S01')return json({message:'No matching active quest season'},409);
   if(supply&&(!db.polSupplyEnabled||!await verifiedSupplyRequest(db,users[0].id,seasons[0].season_id,supply,input.eventId)))return json({message:'No verified supply mission instruction.'},409);
   if(turnin&&!await verifiedMeatTurninRequest(db,users[0].id,seasons[0].season_id,turnin,input.eventId))return json({message:'No verified meat turn-in instruction.'},409);
   if(input.kind==='bounty_complete'&&!await hasAcceptedBountyReceipt(db,users[0].id,input.uuid,seasons[0].season_id,input.source.toLowerCase()))return json({message:'The matching accepted native bounty receipt is pending.'},409);
   if(leto?.metric.startsWith('leto-contact-')){
    const prior=await db.query('SELECT key_id FROM jarvis_pol_activity_events WHERE event_id=? AND account_id=? AND minecraft_uuid=? AND season_id=? AND metric=?',[input.eventId,users[0].id,input.uuid,seasons[0].season_id,leto.metric]);
    if(prior.length===1)return json({ok:true,eventId:input.eventId,keyId:prior[0].key_id,replayed:true});
   }
   const evidence={eventId:input.eventId,accountId:users[0].id,minecraftUuid:input.uuid,seasonId:seasons[0].season_id,metric:leto?.metric??metrics[input.kind],quantity:leto?.quantity??(isFlight||isHusbandry||input.kind==='spice_harvest'?input.quantity:1),occurredAt:input.occurredAt,reference:input.kind==='house_mentor_intro'?'native:lobby:house_mentor_intro:'+input.npcRole+':'+input.eventId:deliveryReference||(isBounty?bountyReference(input.kind,input.source):'native:'+input.server+':'+input.kind+':'+input.eventId)};
   if(isPOL&&(!db.polActivityEventsEnabled||!polEvents))return json({message:'Reputation quest evidence is unavailable'},503);
   const result=await (isPOL?polEvents:events).record(producer,evidence);
   if(isPOL)await createPOLProgressionRuntime(db,keys,{clock}).collect({id:users[0].id});
   if(input.kind==='spice_harvest'&&db.polActivityEventsEnabled&&polEvents)await polEvents.record(producer,{...evidence,metric:'pol-repeat-spice'});
   return json({ok:true,eventId:input.eventId,keyId:result.keyId,replayed:!result.created});
  }catch{return json({message:'Quest evidence could not be confirmed. Retry the same observation.'},409);}
 };
}
