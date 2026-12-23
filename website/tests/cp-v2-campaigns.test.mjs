import test from 'node:test';import assert from 'node:assert/strict';
import {campaignPayload} from '../control-panel/public/cp-v2/cp-v2-campaigns.mjs';
import {validateQuestDefinition} from '../control-panel/quests.mjs';
const input={key:'worm-survival',title:'Worm survival',description:'Survive an assigned encounter.',intervalSeconds:'3600',surviveSeconds:'300',enabled:false,hidden:true};
test('campaign editor payload matches the existing quest engine contract and preserves optimistic version',()=>{const payload=campaignPayload(input,{key:input.key,version:7});assert.equal(payload.version,7);assert.equal(payload.rewardDunemarks,0);assert.deepEqual(validateQuestDefinition(payload),payload);assert.equal(campaignPayload(input,null).version,0);});
test('campaign editor rejects invalid schedules and cannot rename an existing definition',()=>{for(const bad of [{intervalSeconds:3599},{intervalSeconds:604801},{surviveSeconds:59},{surviveSeconds:1801},{key:'Bad Key'},{title:'x'},{description:'short'}])assert.throws(()=>campaignPayload({...input,...bad},null));assert.throws(()=>campaignPayload(input,{key:'other-quest',version:1}),/cannot be changed/);});

test('campaign revisions stop before database integer overflow',()=>{assert.throws(()=>campaignPayload(input,{key:input.key,version:2147483647}));assert.ok(validateQuestDefinition(campaignPayload(input,{key:input.key,version:2147483646})));});
