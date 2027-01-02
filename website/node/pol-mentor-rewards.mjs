import {randomUUID} from 'node:crypto';
import {STAFF_OFFICE_ACCOUNT_ID} from './organisation-keys.mjs';
import {polPolicyKeys} from './progression-pol.mjs';
export const POL_MENTOR_POLICY=Object.freeze({schema:'pol-mentor-bonus-v1',xpBonusBps:1000,dmBonusBps:1000,maximumBps:2500});
const definitionId='POL-MENTOR-BONUS',scopeId='policy:POL:S01:v3';
export async function ensurePOLMentorPolicy(db,keys,{clock=Date.now}={}){
 const policyKeys=polPolicyKeys(keys),grant=await policyKeys.issue({accountId:STAFF_OFFICE_ACCOUNT_ID,keyType:'progression-policy',scopeId,authorize:async()=>{}}),key=(await policyKeys.list(STAFF_OFFICE_ACCOUNT_ID)).find(k=>k.id===grant.id);if(key.status==='used')return {replayed:true};if(!key.code||key.status!=='available')throw Error('Mentor policy instrument unavailable');
 return policyKeys.consume({accountId:STAFF_OFFICE_ACCOUNT_ID,keyType:'progression-policy',code:key.code,targetId:STAFF_OFFICE_ACCOUNT_ID,requestId:grant.id,apply:async(tx,{keyId})=>{
  const prior=await tx.first('SELECT definition_id FROM jarvis_quest_config WHERE definition_id=? FOR UPDATE',[definitionId]);if(prior)throw Error('Existing mentor configuration requires explicit review');
  await tx.query('INSERT INTO jarvis_quest_config(definition_id,revision,xp,reward_json,updated_by,updated_at) VALUES(?,1,0,?,?,?)',[definitionId,JSON.stringify(POL_MENTOR_POLICY),STAFF_OFFICE_ACCOUNT_ID,clock()]);
  await tx.query('INSERT INTO jarvis_progression_history(id,account_id,key_id,action,details_json,created_at) VALUES(?,?,?,?,?,?)',[randomUUID(),STAFF_OFFICE_ACCOUNT_ID,keyId,'mentor-bonus-policy',JSON.stringify(POL_MENTOR_POLICY),clock()]);
 }});
}
export async function currentMentorPolicy(tx,{lock=false}={}){
 const sql="SELECT h.key_id,h.details_json,k.used_at,k.revoked_at,k.key_type,k.account_id,k.scope_id FROM jarvis_pol_progression_history h JOIN organisation_keys k ON k.id=h.key_id WHERE h.action='mentor-bonus-policy' AND k.scope_id=?"+(lock?' FOR UPDATE':'');
 const row=typeof tx.first==='function'?await tx.first(sql,[scopeId]):(await tx.query(sql,[scopeId]))[0];if(!row||row.used_at==null||row.revoked_at!==null||row.key_type!=='progression-policy'||row.account_id!==STAFF_OFFICE_ACCOUNT_ID)return null;
 const p=JSON.parse(row.details_json);if(p.schema!=='pol-mentor-bonus-v1'||!['xpBonusBps','dmBonusBps'].every(k=>Number.isSafeInteger(p[k])&&p[k]>=0&&p[k]<=2500)||p.maximumBps!==2500)throw Error('Mentor bonus policy requires review');return {...p,keyId:row.key_id};
}
const increased=(base,bps)=>{if(!Number.isSafeInteger(base)||base<0)throw Error('Invalid base quest reward');const value=BigInt(base)+(BigInt(base)*BigInt(bps)+9999n)/10000n;if(value>BigInt(Number.MAX_SAFE_INTEGER))throw Error('Quest reward overflow');return Number(value);};
export async function mentorAward(tx,keys,{actor,definition,issuer,award,enabled}){
 if(!enabled)return award;const policy=await currentMentorPolicy(tx,{lock:true});if(!policy)throw Error('Current mentor policy required');
 const saved=await tx.first('SELECT issuer_key_id,issuer_name FROM jarvis_pol_quest_issuers WHERE quest_key_id=? FOR UPDATE',[award.keyId]);if(!saved||saved.issuer_key_id!==issuer.keyId||saved.issuer_name!==definition.issuer)throw Error('Current quest issuer binding required');
 const eligible=issuer.capabilities.includes('quest.reward-bonus'),xp=increased(award.xp,eligible?policy.xpBonusBps:0),basis={policyKeyId:policy.keyId,issuerKeyId:issuer.keyId,baseXP:award.xp,xpBonusBps:eligible?policy.xpBonusBps:0};
 let reward=award.reward;if(reward.schema==='pol-dm-reward-v1'){
  if(Object.keys(reward).some(k=>!['schema','amountMinor'].includes(k))||!Number.isSafeInteger(reward.amountMinor)||reward.amountMinor<1||reward.amountMinor>1000000)throw Error('Explicit bounded POL reward required');
  reward={schema:'pol-funded-reward-v1',baseAmountMinor:reward.amountMinor,amountMinor:increased(reward.amountMinor,eligible?policy.dmBonusBps:0),bonusBps:eligible?policy.dmBonusBps:0,policyKeyId:policy.keyId,issuerKeyId:issuer.keyId,definitionId:definition.id,accountId:actor.id,seasonId:definition.season};
 }
 return {...award,xp,reward,basis};
}

export const mentorXP=(base,bps)=>increased(base,bps);
