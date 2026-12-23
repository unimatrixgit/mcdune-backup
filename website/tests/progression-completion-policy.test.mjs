import test from 'node:test';
import assert from 'node:assert/strict';
import {QUEST_DEFINITIONS,acquisitionMetric,questAwardXP,completionByXP} from '../node/progression-definitions.mjs';

test('acquisitions exclude founding and accept both clan settlement paths',()=>{
 assert.equal(acquisitionMetric('clan','conquest'),'acquired-clan');
 assert.equal(acquisitionMetric('clan','bend-the-knee'),'acquired-clan');
 assert.equal(acquisitionMetric('company','purchase'),'acquired-company');
 for(const kind of ['clan','company'])assert.equal(acquisitionMetric(kind,'creation'),null);
 assert.deepEqual(QUEST_DEFINITIONS.filter(d=>d.metric==='acquired-company').map(d=>d.target),[1,3,5]);
 assert.deepEqual(QUEST_DEFINITIONS.filter(d=>d.metric==='acquired-clan').map(d=>d.target),[1,5,10]);
});
test('optional rewards double XP and do not enter mandatory completion',()=>{
 assert.equal(questAwardXP({optional:true},75),150);
 assert.equal(questAwardXP({optional:false},75),75);
 const definitions=[{id:'required'},{id:'side',optional:true}];
 assert.deepEqual(completionByXP(definitions,{earnedXP:99,thresholdXP:100}),[]);
 assert.deepEqual(completionByXP(definitions,{earnedXP:100,thresholdXP:100}),[{definitionId:'required',reason:'xp-threshold'}]);
 assert.deepEqual(completionByXP(definitions,{earnedXP:100,thresholdXP:100,completed:new Set(['required'])}),[]);
});
