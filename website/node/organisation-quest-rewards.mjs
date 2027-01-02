import {atomicBankAccess} from './atomic-bank-access.mjs';
import {boardReadStore} from './board-deed-source.mjs';
import {createOrganisationQuestPayments,organisationRewardRoute,organisationRewardRef} from './organisation-quest-payments.mjs';
import {POL_QUEST_DEFINITIONS} from '../control-panel/public/cp-v2/cp-v2-pol-quest-catalogue.mjs';
import {researchDefinitions} from './organisation-research.mjs';
import {RESEARCH_POLICY} from '../control-panel/public/organisation-research-policy.mjs';
import {validFaithReward} from './faith-blessings.mjs';
import {currentMentorPolicy} from './pol-mentor-rewards.mjs';
import {createSystemCharacters} from './system-characters.mjs';
import {OFFICIAL_ACCOUNT} from './official-account.mjs';
import {creditXP} from './progression-xp-ledger.mjs';
import {lockXPAccount,readActiveXPSeason,saveXPAccount} from './progression-xp-store.mjs';
import {xpAtLevel} from './progression-definitions.mjs';
export async function awardOrganisationMission(polStore,actor,d,issuer,award,{clock=Date.now,personalMultiplier=1,mentorEnabled=false}={}){
 const r=award.reward;if(!d.faithMission||r.schema!=='pol-organisation-reward-v1'||JSON.stringify(r.owner)!==JSON.stringify(d.owner)||r.amountMinor!==d.amountMinor||r.personalXP!==d.personalXP||![1,2].includes(personalMultiplier))throw Error('Configured organisation mission reward required');
 const policy=mentorEnabled?await currentMentorPolicy(polStore,{lock:true}):null,bps=policy&&issuer.capabilities.includes('quest.reward-bonus')?policy.dmBonusBps:0,amountMinor=d.amountMinor+Number((BigInt(d.amountMinor)*BigInt(bps)+9999n)/10000n),raw=polStore.sourceStore;if(!raw)throw Error('Atomic personal reward store required');
 const state=await lockXPAccount(raw,actor.id,clock()),season=await readActiveXPSeason(raw,clock(),d.season),capXP=Number(season.level_cap)===0?Number.MAX_SAFE_INTEGER:xpAtLevel(Number(season.level_cap),Number(season.curve_base));
 await saveXPAccount(raw,actor.id,creditXP(state,d.personalXP*personalMultiplier,{capXP}),season,award.keyId,'organisation-mission-claimed',{definitionId:d.id,xp:d.personalXP*personalMultiplier,organisation:d.owner},clock());
 return{...award,reward:{schema:'pol-organisation-funded-v1',owner:d.owner,accountId:actor.id,definitionId:d.id,seasonId:d.season,personalXP:d.personalXP,baseAmountMinor:d.amountMinor,amountMinor,bonusBps:bps,policyKeyId:policy?.keyId||null,issuerKeyId:issuer.keyId}};
}
const schemas=['organisation-research-funded-v2','pol-organisation-funded-v1'];
export function createOrganisationFundedRewards(base,bank,keys,{clock=Date.now,verifyStorage}={}){
 const central=boardReadStore(base,base),banking=atomicBankAccess(central,bank,{verifyStorage,bankTables:['pb_organisation_quest_rewards'],centralTables:['jarvis_pol_quest_reward_jobs','jarvis_pol_quest_states','jarvis_pol_quest_claims','organisation_keys','site_clans','site_clan_deeds','site_clan_charters','corrino_companies','site_company_deeds']});
 async function process(keyId){await banking.ready();return base.transaction(async raw=>{const tx=boardReadStore(raw,central),job=await tx.first('SELECT * FROM jarvis_pol_quest_reward_jobs WHERE key_id=? FOR UPDATE',[keyId]);if(!job||job.state!=='queued')return'unchanged';
  const row=await tx.first('SELECT s.definition_id,s.account_id,s.season_id,s.state,c.reward_json,c.claimed_at,c.account_id claim_account,k.used_at,k.revoked_at,k.key_type,k.scope_id,k.account_id key_account FROM jarvis_pol_quest_states s JOIN jarvis_pol_quest_claims c ON c.key_id=s.key_id JOIN organisation_keys k ON k.id=s.key_id WHERE s.key_id=? FOR UPDATE',[keyId]);
  if(!row||row.state!=='claimed'||row.used_at==null||row.revoked_at!==null||row.key_type!=='quest'||row.account_id!==job.account_id||row.claim_account!==job.account_id||row.key_account!==job.account_id||row.season_id!==job.season_id||row.scope_id!==job.season_id+':POL_'+row.definition_id||row.reward_json!==job.payload_json)throw Error('Consumed verified organisation claim required');
  const r=JSON.parse(job.payload_json);if(!schemas.includes(r.schema)||r.accountId!==row.account_id||r.definitionId!==row.definition_id||r.seasonId!==row.season_id)throw Error('Bound organisation reward required');organisationRewardRef(r.owner);
  let definition,baseAmount,purpose;
  if(r.schema==='organisation-research-funded-v2'){
   definition=researchDefinitions(r.owner,{season:row.season_id}).find(d=>d.id===row.definition_id);if(!definition||r.policy!==RESEARCH_POLICY||r.personalXP!==definition.personalXP)throw Error('Registered research reward required');baseAmount=definition.amountMinor;purpose='research';
  }else{
   definition=POL_QUEST_DEFINITIONS.find(d=>d.id===row.definition_id&&d.faithMission);if(!definition||JSON.stringify(r.owner)!==JSON.stringify(definition.owner)||r.personalXP!==definition.personalXP||r.baseAmountMinor!==definition.amountMinor)throw Error('Registered organisation mission reward required');
   const saved=await tx.first('SELECT issuer_key_id,issuer_name FROM jarvis_pol_quest_issuers WHERE quest_key_id=?',[keyId]),issuer=await createSystemCharacters(tx,keys,{authorizeOperator:async()=>false}).inspect(definition.issuer);if(!saved||saved.issuer_key_id!==r.issuerKeyId||saved.issuer_name!==definition.issuer||issuer?.keyId!==r.issuerKeyId||!issuer.capabilities.includes('quest.issue'))throw Error('Current scoped mission issuer required');
   const policy=r.policyKeyId?await currentMentorPolicy(tx,{lock:true}):null,bps=policy&&issuer.capabilities.includes('quest.reward-bonus')?policy.dmBonusBps:0;if(r.bonusBps!==bps||(r.policyKeyId||null)!==(policy?.keyId||null))throw Error('Current mission reward policy required');baseAmount=definition.amountMinor+Number((BigInt(definition.amountMinor)*BigInt(bps)+9999n)/10000n);purpose='mission';
  }
  if(!Number.isSafeInteger(r.amountMinor)||r.amountMinor!==baseAmount*(r.faith?2:1)||r.faith&&(!await validFaithReward(tx,r.faith,{accountId:row.account_id,claimedAt:Number(row.claimed_at)})||r.faithBaseAmountMinor!==baseAmount)||!r.faith&&Object.hasOwn(r,'faithBaseAmountMinor'))throw Error('Verified organisation reward amount required');
  const official=await tx.first("SELECT username,role FROM site_accounts WHERE id=? AND password_hash NOT LIKE '!%'",[OFFICIAL_ACCOUNT.id]);if(official?.username!==OFFICIAL_ACCOUNT.username||official.role!=='official_account')throw Error('Official payment identity required');
  const view=banking.view(tx),payments=createOrganisationQuestPayments({transaction:work=>work(view)},{clock,authorize:async()=>{const k=await tx.first('SELECT used_at,revoked_at FROM organisation_keys WHERE id=?',[keyId]);return k?.used_at!=null&&k.revoked_at===null;},resolveRoute:owner=>organisationRewardRoute(tx,owner)});
  await payments.pay({keyId,owner:r.owner,amountMinor:r.amountMinor,purpose});await tx.query("UPDATE jarvis_pol_quest_reward_jobs SET state='paid' WHERE key_id=?",[keyId]);return'paid';
 });}
 return{async drain(){const rows=await central.query("SELECT key_id FROM jarvis_pol_quest_reward_jobs WHERE state='queued' AND JSON_EXTRACT(payload_json,'$.schema') IN (?,?) ORDER BY created_at,key_id LIMIT 25",schemas),results=[];for(const row of rows)try{results.push({keyId:row.key_id,state:await process(row.key_id)});}catch{results.push({keyId:row.key_id,state:'awaiting-account-or-review'});}return{attempted:rows.length,results};}};
}
