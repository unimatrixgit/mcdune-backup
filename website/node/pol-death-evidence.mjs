import {createEntityStateKeys} from './entity-state-keys.mjs';
import {currentPOLPlayer} from './pol-activity-events.mjs';
export async function verifiedPOLDeathTotals(store,keys,{accountId,minecraftUuid,startsAt,endsAt,now=Date.now(),lock=false}){
 if(!await currentPOLPlayer(store,accountId,minecraftUuid,{lock}))throw Error('Current death evidence identity required');
 const observer={},events=createEntityStateKeys(store,keys,{authorizeEvent:async()=>false,authorizeRead:async actor=>actor===observer,authorizeEvidence:async()=>false});
 const rows=await store.query("SELECT e.key_id FROM jarvis_entity_state_events e JOIN organisation_keys k ON k.id=e.key_id WHERE e.source='minecraft' AND e.action='death' AND e.occurred_at>=? AND e.occurred_at<? AND e.occurred_at<=? AND (e.target_uuid=? OR e.payload_json LIKE ?) ORDER BY e.occurred_at,e.key_id"+(lock?' FOR UPDATE':''),[startsAt,endsAt,now+30000,minecraftUuid,'%"actorUuid":"'+minecraftUuid+'"%']);
 const totals=new Map([['pol-repeat-pvp',0],['pol-repeat-mobs',0],['pol-repeat-death',0],['pol-repeat-pve-death',0]]),proofIds=[],victims=new Map(),seen=new Set();
 for(const row of rows){let e;try{e=await events.get(observer,row.key_id);}catch{continue;}
  if(e.source!=='minecraft'||e.action!=='death'||e.attributes.environment!=='production'||e.attributes.questEligible!==true||e.attributes.loreDeath===true||e.occurredAt<startsAt||e.occurredAt>=endsAt||e.occurredAt>now+30000||seen.has(e.eventId))continue;
  let used=false;seen.add(e.eventId);
  if(e.targetKind==='player'&&e.targetUuid===minecraftUuid){totals.set('pol-repeat-death',totals.get('pol-repeat-death')+1);used=true;if(e.attributes.damageSourceKind==='mob')totals.set('pol-repeat-pve-death',totals.get('pol-repeat-pve-death')+1);}
  if(e.actorUuid===minecraftUuid&&e.targetUuid!==minecraftUuid&&e.attributes.damageSourceKind==='player'){
   if(e.targetKind==='mob'){totals.set('pol-repeat-mobs',totals.get('pol-repeat-mobs')+1);used=true;}
   else if(e.targetKind==='player'){
    const linked=await store.query("SELECT a.id FROM site_accounts a JOIN site_game_links l ON l.user_id=a.id WHERE l.minecraft_uuid=? AND a.password_hash NOT LIKE '!%' AND a.role NOT IN ('system_account','official_account','memorial') AND NOT EXISTS(SELECT 1 FROM site_memorials m WHERE m.user_id=a.id)"+(lock?' FOR UPDATE':''),[e.targetUuid]);
    if(linked.length===1&&e.occurredAt-(victims.get(e.targetUuid)??-86400000)>=86400000){totals.set('pol-repeat-pvp',totals.get('pol-repeat-pvp')+1);victims.set(e.targetUuid,e.occurredAt);used=true;}
   }
  }
  if(used)proofIds.push(e.keyId);
 }
 return {totals,proofIds};
}
