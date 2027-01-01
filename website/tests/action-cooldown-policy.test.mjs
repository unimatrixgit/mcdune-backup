import test from 'node:test';
import assert from 'node:assert/strict';
import {decisionCooldownMs,cooldownState,REPEATABLE_COOLDOWNS,FAITH_DECISION_COOLDOWNS} from '../control-panel/public/action-cooldown-policy.mjs';
import {DECISION_CATALOGUE} from '../control-panel/public/cp-v2/cp-v2-progression-catalogue.mjs';
import {repeatableEpisode} from '../node/pol-repeatable-quests.mjs';
test('every proposed decision has a positive cooldown and accepted durations are preserved',()=>{
 for(const d of DECISION_CATALOGUE)assert.ok(Number.isSafeInteger(d.cooldownMs)&&d.cooldownMs>0,d.id);
 assert.equal(decisionCooldownMs({cost:'50,000 / 7d'}),7*86400_000);
 assert.equal(decisionCooldownMs({id:'politics.rebellion'}),15*86400_000);
 assert.equal(decisionCooldownMs({id:'future-decision'}),3600_000);
 assert.equal(FAITH_DECISION_COOLDOWNS['holy-day'],7*86400_000);
});
test('repeatable cooldown groups do not change between episodes or seasons',()=>{
 const account='11111111-1111-4111-8111-111111111111';
 for(const key of Object.keys(REPEATABLE_COOLDOWNS)){
  const one=repeatableEpisode(account,key,1,{baseXP:10}),two=repeatableEpisode(account,key,2,{baseXP:10,season:'S02'});
  assert.equal(one.cooldownGroup,two.cooldownGroup);assert.ok(one.cooldownMs>0);
 }
});
test('cooldowns include timestamp zero, allow the exact boundary and reject invalid history',()=>{
 assert.equal(cooldownState(null,100,0).available,true);
 assert.equal(cooldownState(0,100,99).available,false);
 assert.equal(cooldownState(0,100,100).available,true);
 assert.throws(()=>cooldownState(-1,100,100),/Invalid/);
 assert.throws(()=>cooldownState(null,0,100),/Invalid/);
});
