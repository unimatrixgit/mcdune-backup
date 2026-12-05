import test from 'node:test';import assert from 'node:assert/strict';
import {LETO_QUESTS,LETO_BRANCH,LETO_CATEGORY} from '../control-panel/public/cp-v2/cp-v2-leto-quests.mjs';
test('arc is structurally valid',()=>{
 const ids=new Set(LETO_QUESTS.map(q=>q.id));assert.equal(ids.size,LETO_QUESTS.length);
 for(const q of LETO_QUESTS){assert.ok(Number.isSafeInteger(q.target)&&q.target>0);assert.ok(q.xp>0&&q.xp<=9000);
  assert.ok(Number.isSafeInteger(q.amountMinor)&&q.amountMinor>=1&&q.amountMinor<=1000000);
  for(const r of q.requires)assert.ok(ids.has(r),q.id+' requires '+r);assert.equal(q.branch,LETO_BRANCH.id);}
});
test('prerequisites are acyclic and form a chain',()=>{
 const by=new Map(LETO_QUESTS.map(q=>[q.id,q]));const seen=new Set();
 const visit=(id,path)=>{assert.ok(!path.has(id),'cycle '+id);if(seen.has(id))return;const n=new Set(path).add(id);for(const r of by.get(id).requires)visit(r,n);seen.add(id);};
 for(const q of LETO_QUESTS)visit(q.id,new Set());
});
test('every world is visited',()=>{
 const worlds=new Set(LETO_QUESTS.map(q=>q.executionRequirements.minecraft.world));
 for(const w of ['Vaerkring','Arrakduin','Kaladam','Giedermark','Giedermark Nether','Kaiterhof','Sigmadraken IV','Sigmadraken IV End'])assert.ok(worlds.has(w),w);
});
test('category lists the branch',()=>{assert.deepEqual(LETO_CATEGORY.branches,[LETO_BRANCH.id]);});

import {letoObservation} from '../node/leto-quest-evidence.mjs';
test('every Golden Path observation binds a fixed producer kind, source and payload shape',()=>{
 const seen=new Set();
 for(const q of LETO_QUESTS){
  const {server,dimension}=q.executionRequirements.minecraft;
  const kind=q.metric.replaceAll('-','_');
  assert(!seen.has(kind));seen.add(kind);
  const event={eventId:'receipt',uuid:'player',kind,server,occurredAt:1,dimension:dimension==='END'?'THE_END':dimension,...(q.npcRole?{npcRole:q.npcRole}:{quantity:q.target})};
  assert.deepEqual(letoObservation(event),{metric:q.metric,quantity:q.npcRole?1:q.target});
  assert.equal(letoObservation({...event,metric:q.metric}),null);
  assert.equal(letoObservation({...event,server:'invalid'}),null);
  assert.equal(letoObservation({...event,dimension:'CUSTOM'}),null);
  assert.equal(letoObservation({...event,...(q.npcRole?{npcRole:'unrelated'}:{quantity:q.target+1})}),null);
 }
 assert.equal(seen.size,13);
});
