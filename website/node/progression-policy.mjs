import {randomUUID} from 'node:crypto';
import {QUEST_DEFINITIONS,XP_POLICY} from './progression-definitions.mjs';
import {STAFF_OFFICE_ACCOUNT_ID} from './organisation-keys.mjs';
export function sixMonthsAfter(timestamp){
 const start=new Date(timestamp),day=start.getUTCDate(),target=new Date(timestamp);target.setUTCDate(1);target.setUTCMonth(target.getUTCMonth()+6);
 const last=new Date(Date.UTC(target.getUTCFullYear(),target.getUTCMonth()+1,0)).getUTCDate();target.setUTCDate(Math.min(day,last));return target.getTime();
}
// Installation is an ordinary recorded system instrument, not manual data editing.
// Custom configuration is never overwritten by an application restart.
export async function ensureProgressionPolicy(db,keys,{clock=Date.now,policy=XP_POLICY,definitions=QUEST_DEFINITIONS,rewardForDefinition=()=>null}={}){
 const scopeId='policy:'+(policy.namespace==='pol'?'POL:':'')+policy.season+':v'+policy.version;
 const grant=await keys.issue({accountId:STAFF_OFFICE_ACCOUNT_ID,keyType:'progression-policy',scopeId,authorize:async()=>{}});
 const key=(await keys.list(STAFF_OFFICE_ACCOUNT_ID)).find(k=>k.id===grant.id);
 if(key.status==='used')return {configured:false,replayed:true};
 if(!key.code||key.status!=='available')throw Error('Progression policy instrument unavailable');
 return keys.consume({accountId:STAFF_OFFICE_ACCOUNT_ID,keyType:'progression-policy',code:key.code,targetId:STAFF_OFFICE_ACCOUNT_ID,requestId:grant.id,apply:async(tx,{keyId})=>{
  const now=clock(),existing=await tx.first('SELECT * FROM jarvis_progression_seasons WHERE season_id=? FOR UPDATE',[policy.season]);
  if(!existing){
   const active=await tx.query("SELECT season_id FROM jarvis_progression_seasons WHERE state='active' FOR UPDATE");if(active.length)throw Error('A different active season requires an explicit transition');
   await tx.query("INSERT INTO jarvis_progression_seasons(season_id,starts_at,ends_at,level_cap,curve_base,state) VALUES(?,?,?,?,?,'active')",[policy.season,now,sixMonthsAfter(now),policy.seasonCap,policy.base]);
  }
  let added=0;for(const d of definitions){const previous=await tx.first('SELECT definition_id FROM jarvis_quest_config WHERE definition_id=? FOR UPDATE',[d.id]);if(previous)continue;
   const reward=rewardForDefinition(d);if(reward!==null&&(!reward||typeof reward!=='object'||Array.isArray(reward)||JSON.stringify(reward).length>4096))throw Error('Invalid initial quest reward');
   await tx.query('INSERT INTO jarvis_quest_config(definition_id,revision,xp,reward_json,updated_by,updated_at) VALUES(?,?,?,?,?,?)',[d.id,1,d.xp,reward===null?null:JSON.stringify(reward),STAFF_OFFICE_ACCOUNT_ID,now]);added++;
  }
  await tx.query('INSERT INTO jarvis_progression_history(id,account_id,key_id,action,details_json,created_at) VALUES(?,?,?,?,?,?)',[randomUUID(),STAFF_OFFICE_ACCOUNT_ID,keyId,'policy-configured',JSON.stringify({season:policy.season,added,monetaryPayouts:false}),now]);
 }});
}
