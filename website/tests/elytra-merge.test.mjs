import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {systemCharacterFixture} from './system-character-fixture.mjs';
import {initializePOLProgression,ensurePOLProgressionPolicy,ensureElytraQuestPolicy,ensureElytraMergePolicy} from '../node/progression-pol.mjs';
import {initializePOLActivityEvents} from '../node/pol-activity-events.mjs';
import {createGameQuestEventsAPI} from '../node/game-quest-events.mjs';
import {createPOLProgressionRuntime} from '../node/progression-pol-runtime.mjs';
import {applyElytraAlternative} from '../node/elytra-quest-policy.mjs';

const secret='elytra-merge-fixture-secret-at-least-32-characters';

test('ordinary elytra acquisition never fabricates a physical armour merge',()=>{
 const facts=new Map([['flight-elytra-acquired',1]]);
 applyElytraAlternative(facts);
 assert.equal(facts.get('flight-crafted'),1);
 assert.equal(facts.has('flight-merged'),false);
 facts.set('flight-merged',1);applyElytraAlternative(facts);
 assert.equal(facts.get('flight-merged'),1);
});

test('v10 installs only the merge configuration and preserves existing season and custom rewards',async()=>{
 const f=await systemCharacterFixture();try{
  await initializePOLProgression(f.db);
  await ensureElytraQuestPolicy(f.db,f.keys,{clock:()=>1000});
  await f.db.query("UPDATE jarvis_pol_quest_config SET xp=321 WHERE definition_id='POL-ELYTRA-CRAFT'");
  const before=await f.db.query('SELECT * FROM jarvis_pol_quest_config ORDER BY definition_id');
  const season=await f.db.first('SELECT * FROM jarvis_pol_progression_seasons');
  await ensureElytraMergePolicy(f.db,f.keys,{clock:()=>2000});
  await ensureElytraMergePolicy(f.db,f.keys,{clock:()=>3000});
  assert.deepEqual(await f.db.query("SELECT * FROM jarvis_pol_quest_config WHERE definition_id<>'POL-ELYTRA-MERGE' ORDER BY definition_id"),before);
  assert.deepEqual(await f.db.first('SELECT * FROM jarvis_pol_progression_seasons'),season);
  assert.equal((await f.db.first("SELECT xp FROM jarvis_pol_quest_config WHERE definition_id='POL-ELYTRA-MERGE'")).xp,0);
  assert.equal((await f.db.first("SELECT COUNT(*) n FROM organisation_keys WHERE scope_id='policy:POL:S01:v10'")).n,1);
 }finally{f.db.close();}
});

test('one authenticated native merge receipt completes only the merge, replays once and cannot assert a bulk or wrong-dimension merge',async()=>{
 const f=await systemCharacterFixture();try{
  const clock=()=>2000;
  await f.characters.provision(f.people.Owner,'esmar_tuek');
  await initializePOLProgression(f.db);await ensurePOLProgressionPolicy(f.db,f.keys,{clock:()=>1000});
  await ensureElytraMergePolicy(f.db,f.keys,{clock:()=>1000});
  await initializePOLActivityEvents(f.db);f.db.polActivityEventsEnabled=true;
  const uuid=randomUUID();await f.db.query('UPDATE site_game_links SET minecraft_uuid=? WHERE user_id=?',[uuid,f.people.Member.id]);
  const api=createGameQuestEventsAPI(f.db,f.keys,{GAME_LINK_SECRET:secret},{clock});
  const input={eventId:randomUUID(),uuid,kind:'flight_merged',server:'sigma-draconis-iv',occurredAt:2000,quantity:1,dimension:'NORMAL'};
  const send=(body,authenticated=true)=>api(new Request('https://cp.dunerealms.com/internal/game/quest-events',{method:'POST',headers:{...(authenticated?{authorization:'Bearer '+secret}:{}),'content-type':'application/json'},body:JSON.stringify(body)}));
  assert.equal((await send(input,false)).status,401);
  for(const bad of [{quantity:2},{quantity:0},{dimension:'NETHER'},{dimension:'THE_END'},{server:'lobby'},{source:'web'},{accountId:f.people.Owner.id}])assert.equal((await send({...input,...bad})).status,400);
  assert.equal((await send({...input,uuid:randomUUID()})).status,403);
  assert.equal((await send(input)).status,200);
  const replay=await (await send(input)).json();assert.equal(replay.replayed,true);
  assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_pol_activity_events')).n,1);
  const runtime=createPOLProgressionRuntime(f.db,f.keys,{clock});await runtime.collect(f.people.Member);
  const view=await runtime.quests.list(f.people.Member),merge=view.quests.find(q=>q.id==='POL-ELYTRA-MERGE');
  assert.equal(merge.progress,1);assert.equal(merge.canClaim,true);assert.equal(merge.xp,0);
  assert.equal(view.quests.find(q=>q.id==='POL-ELYTRA-CRAFT').progress,0);
  await runtime.quests.claim(f.people.Member,{definitionId:merge.id,revision:merge.revision,requestId:randomUUID()});
  const after=await runtime.quests.list(f.people.Member);
  assert.equal(after.profile.totalXP,view.profile.totalXP);
  assert.equal(after.quests.find(q=>q.id===merge.id).state,'claimed');
 }finally{f.db.close();}
});
