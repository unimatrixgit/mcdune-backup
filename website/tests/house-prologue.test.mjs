import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {systemCharacterFixture} from './system-character-fixture.mjs';
import {initializeProgression} from '../node/progression-schema.mjs';
import {ensureProgressionPolicy} from '../node/progression-policy.mjs';
import {initializePersonalActivityEvents} from '../node/personal-activity-events.mjs';
import {initializeStarterKitEvents,createStarterKitEvents} from '../node/starter-kit-events.mjs';
import {initializeFirstLogin} from '../node/first-login.mjs';
import {initializeHousePrologue,housePrologueState,HOUSE_PROLOGUE_IDS} from '../node/house-prologue.mjs';
import {createProgressionRuntime} from '../node/progression-runtime.mjs';
import {createGameQuestEventsAPI} from '../node/game-quest-events.mjs';
import {defaultKitEquipment} from '../control-panel/public/kit-design-model.mjs';
const secret='house-prologue-test-secret-at-least-32';
test('new linked player must meet the matching lobby Mentat and obtain the original kit; verified steps award automatically once, existing players retain passage',async()=>{
 const f=await systemCharacterFixture();try{
  let now=Date.now(),clock=()=>now;await initializeProgression(f.db);await ensureProgressionPolicy(f.db,f.keys,{clock});await initializePersonalActivityEvents(f.db);await initializeStarterKitEvents(f.db);await initializeFirstLogin(f.db);await initializeHousePrologue(f.db,{clock});f.db.personalActivityEventsEnabled=true;f.db.starterKitEventsEnabled=true;
  await f.db.query('CREATE TABLE site_character_choices(user_id TEXT,minecraft_uuid TEXT,faction TEXT)');await f.db.query('CREATE TABLE site_profiles(user_id TEXT,bio TEXT)');
  const actor=f.people.Member,legacy=f.people.Other,uuid=randomUUID(),oldUuid=randomUUID();
  await f.db.query('UPDATE site_game_links SET minecraft_uuid=?,linked_at=? WHERE user_id=?',[uuid,now+1,actor.id]);await f.db.query('UPDATE site_game_links SET minecraft_uuid=?,linked_at=? WHERE user_id=?',[oldUuid,now-1,legacy.id]);now+=10;
  await f.db.query("INSERT INTO site_character_choices VALUES(?,?,'atreides')",[actor.id,uuid]);await f.db.query("INSERT INTO site_profiles VALUES(?,'A new citizen of the realm.')",[actor.id]);
  const state=()=>housePrologueState(f.db,f.keys,actor,uuid,{clock}),old=()=>housePrologueState(f.db,f.keys,legacy,oldUuid,{clock}),runtime=createProgressionRuntime(f.db,null,f.keys,{clock}),api=createGameQuestEventsAPI(f.db,f.keys,{GAME_LINK_SECRET:secret},{clock});
  const intro=role=>api(new Request('https://cp.dunerealms.com/internal/game/quest-events',{method:'POST',headers:{authorization:'Bearer '+secret,'content-type':'application/json'},body:JSON.stringify({eventId:randomUUID(),uuid,kind:'house_mentor_intro',npcRole:role,server:'lobby',occurredAt:now})}));
  assert.equal((await state()).ready,false);assert.equal((await old()).ready,true);
  assert.equal((await intro('piter_de_vries')).status,409);const response=await intro('thufir_hawat');assert.equal(response.status,200,await response.clone().text());
  assert.equal((await state()).introduced,true);assert.equal((await state()).ready,false);
  await runtime.collect(actor);let view=await runtime.quests.list(actor);assert.equal(view.quests.find(q=>q.id===HOUSE_PROLOGUE_IDS[0]).state,'claimed');assert.equal(view.quests.find(q=>q.id===HOUSE_PROLOGUE_IDS[1]).state,'active');assert.equal(view.quests.find(q=>q.id===HOUSE_PROLOGUE_IDS[1]).canClaim,false);
  const producer={},events=createStarterKitEvents(f.db,f.keys,{clock,authorizeProducer:async who=>who===producer});
  await events.record(producer,{eventId:randomUUID(),uuid,seasonId:'S01',kind:'acquired',occurredAt:now,kitInstanceId:randomUUID(),blueprintId:randomUUID(),blueprintVersion:1,faction:'atreides',snapshot:{name:'House starter',quality:'common',commerceKind:'faction_sale',color:'#336633',lore:['Original kit.'],equipment:defaultKitEquipment()},remainingDurabilityBps:5000});
  assert.equal((await state()).ready,true);await runtime.collect(actor);await runtime.collect(actor);view=await runtime.quests.list(actor);
  assert.deepEqual(HOUSE_PROLOGUE_IDS.map(id=>view.quests.find(q=>q.id===id).state),['claimed','claimed']);assert.equal(view.profile.totalXP,125);
  assert.equal((await runtime.quests.list(legacy)).quests.some(q=>HOUSE_PROLOGUE_IDS.includes(q.id)),false);
 }finally{f.db.close();}
});

test('staff completion unlocks both quests once without granting a kit',async()=>{
 const f=await systemCharacterFixture();try{
  let now=Date.now(),clock=()=>now;await initializeProgression(f.db);await ensureProgressionPolicy(f.db,f.keys,{clock});await initializePersonalActivityEvents(f.db);await initializeStarterKitEvents(f.db);await initializeFirstLogin(f.db);await initializeHousePrologue(f.db,{clock});f.db.personalActivityEventsEnabled=true;f.db.starterKitEventsEnabled=true;
  await f.db.query('CREATE TABLE site_character_choices(user_id TEXT,minecraft_uuid TEXT,faction TEXT)');await f.db.query('CREATE TABLE site_profiles(user_id TEXT,bio TEXT)');
  const actor=f.people.Member,legacy=f.people.Other,uuid=randomUUID(),oldUuid=randomUUID();
  await f.db.query('UPDATE site_game_links SET minecraft_uuid=?,linked_at=? WHERE user_id=?',[uuid,now+1,actor.id]);await f.db.query('UPDATE site_game_links SET minecraft_uuid=?,linked_at=? WHERE user_id=?',[oldUuid,now-1,legacy.id]);now+=10;
  await f.db.query("INSERT INTO site_character_choices VALUES(?,?,'atreides')",[actor.id,uuid]);await f.db.query("INSERT INTO site_profiles VALUES(?,'A new citizen of the realm.')",[actor.id]);
  const state=()=>housePrologueState(f.db,f.keys,actor,uuid,{clock}),old=()=>housePrologueState(f.db,f.keys,legacy,oldUuid,{clock}),runtime=createProgressionRuntime(f.db,null,f.keys,{clock}),api=createGameQuestEventsAPI(f.db,f.keys,{GAME_LINK_SECRET:secret},{clock});

  await f.db.query('INSERT INTO jarvis_staff_prologue VALUES(?,?,?,?,?)',[actor.id,uuid,now-9,'console',now]);
  assert.equal((await state()).ready,true);
  assert.equal((await state()).kit,false);
  await runtime.collect(actor);await runtime.collect(actor);
  const view=await runtime.quests.list(actor);
  assert.deepEqual(HOUSE_PROLOGUE_IDS.map(id=>view.quests.find(q=>q.id===id).state),['claimed','claimed']);
  assert.equal(view.profile.totalXP,125);
 }finally{f.db.close();}
});
