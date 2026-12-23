import {faithQuestInitialReward} from '../control-panel/public/cp-v2/cp-v2-faith-quests.mjs';
import {repeatablePolicyDefinitions} from './pol-repeatable-quests.mjs';
import {PROGRESSION_SCHEMA} from './progression-schema.mjs';
import {ensureProgressionPolicy} from './progression-policy.mjs';
import {createQuestProgression} from './progression-quests.mjs';
import {POL_QUEST_DEFINITIONS} from '../control-panel/public/cp-v2/cp-v2-pol-quest-catalogue.mjs';
import {fremenInitialReward} from '../control-panel/public/cp-v2/cp-v2-fremen-husbandry.mjs';
// Reuse the quest engine with a fixed, server-owned storage namespace. Account
// identity, authority and organisation keys remain in their original stores.
const tables=new Map(PROGRESSION_SCHEMA.map(sql=>{const name=sql.match(/CREATE TABLE IF NOT EXISTS ([a-z_]+)/)[1];return[name,name.replace(/^jarvis_/,'jarvis_pol_')];}));
export const polProgressionSQL=sql=>sql.replace(/\bjarvis_[a-z_]+\b/g,name=>tables.get(name)||name);
export function polProgressionStore(db){
 const query=(sql,args=[])=>db.query(polProgressionSQL(sql),args);
 const first=async(sql,args=[])=>{const rows=await query(sql,args);return rows[0]||null;};
 return {query,first,sourceStore:db,transaction:work=>db.transaction(tx=>work(polProgressionStore(tx)))};
}
export const POL_ISSUER_SCHEMA='CREATE TABLE IF NOT EXISTS jarvis_pol_quest_issuers(quest_key_id CHAR(36) PRIMARY KEY,issuer_key_id CHAR(36) NOT NULL,issuer_name VARCHAR(32) NOT NULL) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4';
export async function initializePOLProgression(db){for(const sql of PROGRESSION_SCHEMA)await db.query(polProgressionSQL(sql));await db.query(POL_ISSUER_SCHEMA);}
const scoped=scope=>{if(!/^S\d{2,4}:[A-Za-z0-9_-]+$/.test(scope))throw Error('Invalid POL quest scope');return scope.replace(':',':POL_');};
const unscoped=scope=>{if(!/^S\d{2,4}:POL_/.test(scope))throw Error('POL quest scope mismatch');return scope.replace(':POL_',':');};
export function polQuestKeys(keys,{authorizeIssuer,definitions=POL_QUEST_DEFINITIONS}={}){return Object.freeze({
 issue:input=>{if(input.keyType!=='quest'||typeof authorizeIssuer!=='function')throw Error('Verified POL quest issuer required');return keys.issue({...input,scopeId:scoped(input.scopeId),authorize:async(tx,context)=>{
  const definition=definitions.find(d=>input.scopeId===d.season+':'+d.id);if(!definition)throw Error('Unknown POL quest');
  const issuer=await authorizeIssuer(tx,definition);if(!issuer||!/^[a-f0-9-]{36}$/i.test(issuer.keyId)||issuer.username!==definition.issuer)throw Error('Verified POL quest issuer required');
  const prior=await tx.first('SELECT key_id FROM jarvis_pol_quest_states WHERE account_id=? AND definition_id=? AND season_id=?',[input.accountId,definition.id,definition.season]);
  if(prior){const saved=await tx.first('SELECT issuer_key_id,issuer_name FROM jarvis_pol_quest_issuers WHERE quest_key_id=?',[prior.key_id]);if(saved?.issuer_key_id!==issuer.keyId||saved?.issuer_name!==issuer.username)throw Error('POL quest issuer changed; review required');}
  await input.authorize(polProgressionStore(tx),{...context,scopeId:unscoped(context.scopeId)});
  if(definition.repeatable||definition.research||definition.imperialRaid){const config=await tx.first('SELECT definition_id FROM jarvis_pol_quest_config WHERE definition_id=? FOR UPDATE',[definition.id]);if(!config)await tx.query('INSERT INTO jarvis_pol_quest_config(definition_id,revision,xp,reward_json,updated_by,updated_at) VALUES(?,?,?,?,?,?)',[definition.id,1,definition.xp,definition.research?JSON.stringify({schema:'organisation-research-reward-v1',owner:{kind:definition.owner.kind,id:definition.owner.id},amountMinor:definition.amountMinor,personalXP:definition.personalXP}):definition.reward?JSON.stringify(definition.reward):null,issuer.id,Date.now()]);}
  if(!prior)await tx.query('INSERT INTO jarvis_pol_quest_issuers(quest_key_id,issuer_key_id,issuer_name) VALUES(?,?,?)',[context.keyId,issuer.keyId,issuer.username]);
 }});},
 list:async id=>(await keys.list(id)).filter(k=>k.keyType==='quest'&&/^S\d{2,4}:POL_/.test(k.scopeId)).map(k=>({...k,scopeId:unscoped(k.scopeId)})),
 consume:async input=>{
  if(input.keyType!=='quest')throw Error('Only POL quest instruments are supported');
  const own=(await keys.list(input.accountId)).find(k=>k.code===input.code&&k.keyType==='quest'&&/^S\d{2,4}:POL_/.test(k.scopeId));
  if(!own)throw Error('POL quest instrument unavailable');
  return keys.consume({...input,apply:(tx,context)=>input.apply(polProgressionStore(tx),{...context,scopeId:unscoped(context.scopeId)})});
 }
});}
export function createPOLProgression(db,keys,adapters){
 return createQuestProgression(polProgressionStore(db),polQuestKeys(keys,adapters),{...adapters,definitions:adapters.definitions||POL_QUEST_DEFINITIONS});
}

export const POL_XP_POLICY=Object.freeze({namespace:'pol',version:1,base:25,seasonCap:0,season:'S01',months:6});
export function polPolicyKeys(keys){return {
 issue:input=>{if(input.keyType!=='progression-policy'||!/^policy:POL:S\d{2,4}:v[1-9]\d*$/.test(input.scopeId))throw Error('POL policy scope required');return keys.issue({...input,authorize:(tx,c)=>input.authorize(polProgressionStore(tx),c)});},
 list:async id=>(await keys.list(id)).filter(k=>k.keyType==='progression-policy'&&k.scopeId.startsWith('policy:POL:')),
 consume:async input=>{const own=(await keys.list(input.accountId)).find(k=>k.code===input.code&&k.keyType==='progression-policy'&&k.scopeId.startsWith('policy:POL:'));if(!own)throw Error('POL policy instrument unavailable');return keys.consume({...input,apply:(tx,c)=>input.apply(polProgressionStore(tx),c)});}
};}
export const ensurePOLProgressionPolicy=(db,keys,options={})=>ensureProgressionPolicy(polProgressionStore(db),polPolicyKeys(keys),{...options,policy:POL_XP_POLICY,definitions:POL_QUEST_DEFINITIONS.filter(d=>!d.faction&&!['bounty-jobs','spice-upgrading','leto-search'].includes(d.branch)),rewardForDefinition:faithQuestInitialReward});

export const ensurePOLRepeatablePolicy=(db,keys,options={})=>ensureProgressionPolicy(polProgressionStore(db),polPolicyKeys(keys),{...options,policy:{...POL_XP_POLICY,version:2},definitions:repeatablePolicyDefinitions()});

export const ensureElytraQuestPolicy=(db,keys,options={})=>ensureProgressionPolicy(polProgressionStore(db),polPolicyKeys(keys),{...options,policy:{...POL_XP_POLICY,version:4},definitions:POL_QUEST_DEFINITIONS.filter(d=>d.branch==='elytra'&&d.id!=='POL-ELYTRA-MERGE')});

export const ensureWarQuestPolicy=(db,keys,options={})=>ensureProgressionPolicy(polProgressionStore(db),polPolicyKeys(keys),{...options,policy:{...POL_XP_POLICY,version:5},definitions:POL_QUEST_DEFINITIONS.filter(d=>d.branch==='war-service')});

export const ensureFaithQuestPolicy=(db,keys,options={})=>ensureProgressionPolicy(polProgressionStore(db),polPolicyKeys(keys),{...options,policy:{...POL_XP_POLICY,version:6},definitions:POL_QUEST_DEFINITIONS.filter(d=>d.faithMission),rewardForDefinition:faithQuestInitialReward});

export const ensureFaunaQuestPolicy=(db,keys,options={})=>ensureProgressionPolicy(polProgressionStore(db),polPolicyKeys(keys),{...options,policy:{...POL_XP_POLICY,version:7},definitions:[...POL_QUEST_DEFINITIONS.filter(d=>d.faction==='fremen'),...repeatablePolicyDefinitions({faction:'fremen'})],rewardForDefinition:fremenInitialReward});
export const ensureBountyQuestPolicy=(db,keys,options={})=>ensureProgressionPolicy(polProgressionStore(db),polPolicyKeys(keys),{...options,policy:{...POL_XP_POLICY,version:8},definitions:POL_QUEST_DEFINITIONS.filter(d=>d.branch==='bounty-jobs')});
export const ensureSpiceUpgradeQuestPolicy=(db,keys,options={})=>ensureProgressionPolicy(polProgressionStore(db),polPolicyKeys(keys),{...options,policy:{...POL_XP_POLICY,version:9},definitions:POL_QUEST_DEFINITIONS.filter(d=>d.branch==='spice-upgrading')});

export const ensureLetoQuestPolicy=(db,keys,options={})=>ensureProgressionPolicy(polProgressionStore(db),polPolicyKeys(keys),{
 ...options,policy:{...POL_XP_POLICY,version:11},definitions:POL_QUEST_DEFINITIONS.filter(d=>d.branch==='leto-search'),
 rewardForDefinition:d=>({schema:'pol-dm-reward-v1',amountMinor:d.amountMinor})
});

// Add the physical merge without replaying v4 or overwriting existing flight rewards.
export const ensureElytraMergePolicy=(db,keys,options={})=>ensureProgressionPolicy(polProgressionStore(db),polPolicyKeys(keys),{...options,policy:{...POL_XP_POLICY,version:10},definitions:POL_QUEST_DEFINITIONS.filter(d=>d.id==='POL-ELYTRA-MERGE')});
