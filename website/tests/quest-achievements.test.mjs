import test from 'node:test';import assert from 'node:assert/strict';
import {questAchievementKeys,reconcileQuestAchievements} from '../node/quest-achievements.mjs';
import {QUEST_DEFINITIONS} from '../node/progression-definitions.mjs';
const evidence=ds=>ds.map(d=>({definition_id:d.id,reason:'verified-objective'}));
test('verified personal milestones count distinct known quests, not repeats or XP-only claims',()=>{
 const d=QUEST_DEFINITIONS[0];assert.deepEqual(questAchievementKeys([...evidence([d,d]),{definition_id:'POL-OTHER',reason:'verified-objective'}]),['quest-count-1']);assert.deepEqual(questAchievementKeys([{definition_id:d.id,reason:'xp-threshold'}]),[]);
 const core=QUEST_DEFINITIONS.filter(d=>!d.optional&&!d.prologue&&/^[a-i]$/.test(d.branch));assert.equal(questAchievementKeys(evidence(core)).length,10);assert.equal(questAchievementKeys([],{capReached:true}).length,10);
});
test('configured cap grants all ten once through badge ledger with no quest facts fabricated',async()=>{
 const keys=new Set();const db={questAchievementsEnabled:true,query:async sql=>sql.includes('jarvis_quest_states')?[]:sql.includes('website_badges')?[...keys].map(badge_key=>({badge_key})):[{level_cap:2,curve_base:25,effective_xp:25}],prepare:sql=>({bind:(id,key,now)=>({sql,id,key,now})}),batch:async rows=>{for(const r of rows){assert.match(r.sql,/ON CONFLICT/);if(r.sql.includes('website_badges'))keys.add(r.key);}}};await reconcileQuestAchievements(db,'user');await reconcileQuestAchievements(db,'user');assert.equal(keys.size,10);
});
