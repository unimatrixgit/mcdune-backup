import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {systemCharacterFixture} from './system-character-fixture.mjs';
import {initializePOLProgression,ensurePOLProgressionPolicy} from '../node/progression-pol.mjs';
import {initializePOLActivityEvents,createPOLActivityEvents,verifiedPOLActivities} from '../node/pol-activity-events.mjs';
import {createPOLProgressionRuntime} from '../node/progression-pol-runtime.mjs';
import {createPOLActivityAPI} from '../node/pol-activity-api.mjs';
async function setup(){const f=await systemCharacterFixture(),clock=()=>2000;await f.characters.provision(f.people.Owner,'thufir_hawat');await initializePOLProgression(f.db);await ensurePOLProgressionPolicy(f.db,f.keys,{clock});await initializePOLActivityEvents(f.db);f.db.polActivityEventsEnabled=true;const minecraftUuid=randomUUID();await f.db.query('UPDATE site_game_links SET minecraft_uuid=? WHERE user_id=?',[minecraftUuid,f.people.Member.id]);const producer={},events=createPOLActivityEvents(f.db,f.keys,{clock,authorizeProducer:async actor=>actor===producer}),runtime=createPOLProgressionRuntime(f.db,f.keys,{clock}),input={eventId:randomUUID(),accountId:f.people.Member.id,minecraftUuid,seasonId:'S01',metric:'pol-verified-report',quantity:1,occurredAt:2000,reference:randomUUID()};return{...f,events,runtime,producer,input,clock};}
test('current quest giver and immutable QSM evidence credit the existing POL quest engine once while Personal XP stays separate',async()=>{
 const f=await setup();try{
  const actor=f.people.Member;await assert.rejects(f.events.record(actor,f.input),/producer/);const proof=await f.events.record(f.producer,f.input);assert.equal((await f.events.record(f.producer,f.input)).created,false);
  await f.runtime.quests.start(actor,{definitionId:'POL-ATREIDES-01'});await f.runtime.collect(actor);let q=(await f.runtime.quests.list(actor)).quests.find(q=>q.id==='POL-ATREIDES-01');assert.equal(q.canClaim,true);
  const claim={definitionId:q.id,revision:q.revision,requestId:randomUUID()};await f.runtime.quests.claim(actor,claim);assert.equal((await f.runtime.quests.claim(actor,claim)).replayed,true);assert.equal((await f.runtime.quests.list(actor)).profile.totalXP,150);
  assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_pol_quest_claims')).n,1);assert.equal((await f.db.first('SELECT key_type FROM organisation_keys WHERE id=?',[proof.keyId])).key_type,'quest-milestone');assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_pol_progression_observations')).n,1);
 }finally{f.db.close();}
});
test('revoked or modified source evidence cannot grant a new reward even after a previously verified counter was collected',async()=>{
 for(const failure of ['revoked','payload','issuer','identity']){const f=await setup();try{
  const proof=await f.events.record(f.producer,f.input);await f.runtime.quests.start(f.people.Member,{definitionId:'POL-ATREIDES-01'});await f.runtime.collect(f.people.Member);
  if(failure==='revoked')await f.db.query('UPDATE organisation_keys SET revoked_at=1 WHERE id=?',[proof.keyId]);
  if(failure==='payload')await f.db.query("UPDATE jarvis_pol_activity_events SET quantity=2 WHERE key_id=?",[proof.keyId]);
  if(failure==='issuer')await f.db.query("UPDATE organisation_keys SET revoked_at=1 WHERE key_type='system-identity'");
  if(failure==='identity')await f.db.query('UPDATE site_game_links SET minecraft_uuid=? WHERE user_id=?',[randomUUID(),f.people.Member.id]);
  await assert.rejects(f.runtime.quests.claim(f.people.Member,{definitionId:'POL-ATREIDES-01',revision:1,requestId:randomUUID()}));assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_pol_quest_claims')).n,0);
 }finally{f.db.close();}}
});
test('source identity, season, objective, quantity and actual evidence reference are server validated',async()=>{
 const f=await setup();try{
  await f.events.record(f.producer,f.input);
  for(const change of [{eventId:randomUUID()},{quantity:2},{accountId:f.people.Other.id},{minecraftUuid:randomUUID()},{seasonId:'S02'},{metric:'browser-completed'},{quantity:0},{occurredAt:1999},{quantity:1.5}])await assert.rejects(f.events.record(f.producer,{...f.input,...change}));
  assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_pol_activity_events')).n,1);
  const p=await verifiedPOLActivities(f.db,f.keys,{accountId:f.input.accountId,minecraftUuid:f.input.minecraftUuid,seasonId:'S01',startsAt:2000,endsAt:3000,now:2000});assert.equal(p.totals.get(f.input.metric),1);assert.equal(p.proofIds.length,1);
 }finally{f.db.close();}
});
test('private activity transport rejects browser sessions, overrides and oversized messages',async()=>{
 const f=await setup();try{const secret='s'.repeat(32),api=createPOLActivityAPI(f.db,f.keys,{GAME_LINK_SECRET:secret},{clock:f.clock}),url='https://cp.dunerealms.com/internal/progression/pol/event',request=(body,authorization='Bearer '+secret,suffix='')=>new Request(url+suffix,{method:'POST',headers:{authorization,'Content-Type':'application/json'},body:typeof body==='string'?body:JSON.stringify(body)});
  assert.equal((await api(request(f.input,'browser-cookie'))).status,401);assert.equal((await api(request(f.input,undefined,'?accountId=other'))).status,400);assert.equal((await api(request('x'.repeat(5000)))).status,413);assert.equal((await api(request(f.input))).status,200);
 }finally{f.db.close();}
});
