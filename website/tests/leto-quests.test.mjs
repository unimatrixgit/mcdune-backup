import test from 'node:test';import assert from 'node:assert/strict';
import {categoryFor} from '../control-panel/public/cp-v2/cp-v2-quest-categories.mjs';
import {questCategoryArt} from '../control-panel/quest-category-art.mjs';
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
test('The Golden Path has its own category and serves both supplied PNGs',async()=>{
 assert.deepEqual(LETO_CATEGORY.branches,[LETO_BRANCH.id]);
 assert.equal(categoryFor(LETO_BRANCH.id).id,LETO_CATEGORY.id);
 for(const type of ['banner','icon']){
  const url='https://cp.dunerealms.com/v2/art/quests/golden-path-'+type+'.png';
  const get=await questCategoryArt(new Request(url));
  assert.equal(get.status,200);assert.equal(get.headers.get('Content-Type'),'image/png');
  assert.equal(Buffer.from(await get.arrayBuffer()).subarray(0,8).toString('hex'),'89504e470d0a1a0a');
  const head=await questCategoryArt(new Request(url,{method:'HEAD'}));
  assert.equal(head.status,200);assert.equal(await head.text(),'');
 }
});

import {letoObservation} from '../node/leto-quest-evidence.mjs';
test('every Golden Path observation binds a fixed producer kind, source and payload shape',()=>{
 const seen=new Set();
 for(const q of LETO_QUESTS){
  const {server,dimension}=q.executionRequirements.minecraft;
  const kind=q.metric.replaceAll('-','_'), isContact=q.metric.startsWith('leto-contact-');
  assert(!seen.has(kind));seen.add(kind);
  const event={eventId:'receipt',uuid:'player',kind,server,occurredAt:1,dimension:dimension==='END'?'THE_END':dimension,...(isContact?{npcRole:q.npcRole}:{quantity:q.target})};
  assert.deepEqual(letoObservation(event),{metric:q.metric,quantity:isContact?1:q.target});
  assert.equal(letoObservation({...event,metric:q.metric}),null);
  assert.equal(letoObservation({...event,server:'invalid'}),null);
  assert.equal(letoObservation({...event,dimension:'CUSTOM'}),null);
  assert.equal(letoObservation({...event,...(isContact?{npcRole:'unrelated'}:{quantity:q.target+1})}),null);
 }
 assert.equal(seen.size,13);
});

test('all 13 chapters advance and claim in sequence from authenticated evidence',async()=>{
 const {randomUUID}=await import('node:crypto');
 const {systemCharacterFixture}=await import('./system-character-fixture.mjs');
 const {initializePOLProgression,ensurePOLProgressionPolicy,ensureLetoQuestPolicy}=await import('../node/progression-pol.mjs');
 const {initializePOLActivityEvents}=await import('../node/pol-activity-events.mjs');
 const {createGameQuestEventsAPI}=await import('../node/game-quest-events.mjs');
 const {createGameQuestsAPI}=await import('../node/game-quests.mjs');
 const {supplyEvent,supplyRequest}=await import('../node/pol-supply-evidence.mjs');
 const {createPOLProgressionRuntime}=await import('../node/progression-pol-runtime.mjs');
 const f=await systemCharacterFixture();try{
  const actor=f.people.Member,uuid=randomUUID(),clock=()=>2000,secret='golden-path-fixture-secret-at-least-32-characters';
  await f.characters.provision(f.people.Owner,'stilgar');
  await initializePOLProgression(f.db);
  await ensurePOLProgressionPolicy(f.db,f.keys,{clock});
  assert.equal((await f.db.first("SELECT COUNT(*) n FROM jarvis_pol_quest_config WHERE definition_id LIKE 'POL-LETO-%'")).n,0);
  await ensureLetoQuestPolicy(f.db,f.keys,{clock});await ensureLetoQuestPolicy(f.db,f.keys,{clock});
  assert.equal((await f.db.first("SELECT COUNT(*) n FROM jarvis_pol_quest_config WHERE definition_id LIKE 'POL-LETO-%'")).n,13);
  await initializePOLActivityEvents(f.db);f.db.polActivityEventsEnabled=true;f.db.polSupplyEnabled=true;
  await f.db.query('UPDATE site_game_links SET minecraft_uuid=? WHERE user_id=?',[uuid,actor.id]);
  const api=createGameQuestEventsAPI(f.db,f.keys,{GAME_LINK_SECRET:secret},{clock});
  const send=(input,authenticated=true)=>api(new Request('https://cp.dunerealms.com/internal/game/quest-events',{
   method:'POST',headers:{...(authenticated?{authorization:'Bearer '+secret}:{}),'content-type':'application/json'},body:JSON.stringify(input)
  }));
  const event=q=>{const {server,dimension}=q.executionRequirements.minecraft;return{
   eventId:randomUUID(),uuid,kind:q.metric.replaceAll('-','_'),server,dimension:dimension==='END'?'THE_END':dimension,occurredAt:clock(),
   ...(q.metric.startsWith('leto-contact-')?{npcRole:q.npcRole}:{quantity:q.target})
  };};
  const first=event(LETO_QUESTS[0]);
  assert.equal((await send(first,false)).status,401);
  assert.equal((await send(first)).status,503);
  assert(!(await createPOLProgressionRuntime(f.db,f.keys,{clock}).quests.list(actor)).quests.some(q=>q.branch===LETO_BRANCH.id));
  f.db.letoQuestEnabled=true;
  const runtime=createPOLProgressionRuntime(f.db,f.keys,{clock});
  const quests=runtime.quests;
  const questApi=createGameQuestsAPI(f.db,{GAME_LINK_SECRET:secret},{pol:runtime});
  const callQuest=(body,authenticated=true)=>questApi(new Request('https://cp.dunerealms.com/internal/game/quests',{
   method:'POST',headers:{...(authenticated?{authorization:'Bearer '+secret}:{}),'content-type':'application/json'},body:JSON.stringify(body)
  }));
  const items={action:'read_leto_rewards',uuid};
  assert.equal((await callQuest(items,false)).status,401);
  assert.deepEqual((await (await callQuest(items)).json()).items,[]);
  const runner=await (await callQuest({action:'read',uuid,kind:'pol',npcRole:'leto_runner'})).json();
  assert.equal(runner.npcContact.name,'Ishaq the Runner');
  for(const [index,definition] of LETO_QUESTS.entries()){
   const page=await quests.list(actor);
   assert.equal(page.quests.find(q=>q.id===definition.id).canStart,true,definition.id);
   if(index+1<LETO_QUESTS.length)assert.equal(page.quests.find(q=>q.id===LETO_QUESTS[index+1].id).canStart,false);
   const evidence=event(definition);
   if(['POL-LETO-WATER','POL-LETO-JACURUTU'].includes(definition.id)){
    assert.equal((await send(evidence)).status,409);
    await quests.start(actor,{definitionId:definition.id});
    evidence.eventId=supplyEvent(evidence.kind,supplyRequest(actor.id,'S01',definition.id));
    assert.equal((await send({...evidence,quantity:evidence.quantity-1})).status,400);
   }
   assert.equal((await send({...evidence,dimension:'CUSTOM'})).status,400);
   const accepted=await send(evidence);assert.equal(accepted.status,200,await accepted.text());
   assert.equal((await (await send(evidence)).json()).replayed,true);
   if(evidence.npcRole)assert.equal((await (await send({...evidence,occurredAt:clock()+1})).json()).replayed,true);
   const current=(await quests.list(actor)).quests.find(q=>q.id===definition.id);
   assert.equal(current.progress,definition.target);
   assert.equal(current.canClaim,true,definition.id);
   await quests.claim(actor,{definitionId:current.id,revision:current.revision,requestId:randomUUID()});
  }
  const entitled=(await (await callQuest(items)).json()).items;
  assert.equal(entitled.length,8);
  assert.equal(new Set(entitled.map(item=>item.receiptId)).size,8);
  assert.deepEqual(new Set(entitled.map(item=>item.itemId)),new Set(LETO_QUESTS.flatMap(q=>q.itemReward?[q.itemReward]:[])));
  assert.deepEqual((await (await callQuest(items)).json()).items,entitled);
  assert.equal((await callQuest({...items,uuid:randomUUID()})).status,403);
  const done=await quests.list(actor);
  assert.equal(done.quests.filter(q=>q.branch===LETO_BRANCH.id&&q.state==='claimed').length,13);
  assert.equal(done.profile.totalXP,LETO_QUESTS.reduce((total,q)=>total+q.xp,0));
  assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_pol_activity_events')).n,13);
 }finally{f.db.close();}
});
