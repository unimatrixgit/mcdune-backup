import test from 'node:test';import assert from 'node:assert/strict';
import {QUEST_DEFINITIONS} from '../node/progression-definitions.mjs';
import {questGuidance,questVerification} from '../control-panel/public/cp-v2/cp-v2-quest-guidance.mjs';
test('every Personal quest supplies actionable objectives and a location, while unconnected turn-ins remain explicit',()=>{
 for(const row of QUEST_DEFINITIONS){assert(row.objective?.length>30,row.id);const help=questGuidance(row);assert(help.where.length>5,row.id);assert(help.verification.length>10,row.id);}
 assert.equal(questGuidance({metric:'starter-kit-repair'}).connected,true);
 assert.match(questGuidance({metric:'starter-kit-repair'}).objective,/Calibration piece/);
 const intro=QUEST_DEFINITIONS.find(q=>q.metric==='citizen-introduction');assert.match(intro.objective,/I understand/);assert.match(questVerification(intro,{pendingMetrics:[intro.metric]}),/Citizen briefing/);assert.doesNotMatch(questVerification(intro,{pendingMetrics:[intro.metric]}),/equipment/);
 assert.match(questVerification({metric:'starter-kit-repair',state:'claimed'}),/Verified reward/);
 assert.match(questGuidance({metric:'pol-verified-report',objective:'Verify an intelligence report.',issuerName:'Thufir Hawat'}).where,/Thufir/);
});
