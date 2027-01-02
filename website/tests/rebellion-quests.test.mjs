import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {fixture} from './rebellion-fixture.mjs';

test('leader decision -> signed declaration -> game capture record -> website deed/XP -> acknowledgement round trip',async()=>{const f=await fixture();try{
 const declared=await f.service.declare(f.winner,f.input);assert.equal(declared.state,'issued');assert.equal((await f.service.declare(f.winner,f.input)).keyId,declared.keyId);assert.equal((await f.db.first('SELECT user_id FROM political_office_terms WHERE id=?',[f.term])).user_id,f.incumbent.id);
 const evidence=await f.capture(declared),receipt=await f.service.applyCapture(f.producer,evidence);assert.equal(receipt.winnerId,f.winner.id);assert.equal(receipt.winnerUuid,f.mc);assert.equal(receipt.officeTermId,declared.keyId);assert.equal(receipt.rewardState,'awaiting-funding');assert.equal((await f.service.applyCapture(f.producer,evidence)).replayed,true);
 assert.equal((await f.db.first('SELECT user_id FROM political_office_terms WHERE id=?',[receipt.officeTermId])).user_id,f.winner.id);assert.equal((await f.db.first('SELECT total_xp FROM jarvis_pol_progression_accounts WHERE account_id=?',[f.winner.id])).total_xp,60000);assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_progression_accounts')).n,0);assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_rebellion_rewards')).n,1);assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_pol_quest_reward_jobs')).n,1);assert.equal((await f.db.first('SELECT winner_id FROM political_election_rounds WHERE id=?',[f.round])).winner_id,f.incumbent.id);
 }finally{f.db.close();}});
test('ordinary members, wrong alignment and wrong homeblocks cannot start or complete the quest',async()=>{const f=await fixture({officeKey:'atreides'});try{
 await assert.rejects(f.service.declare(f.people.Member,f.input),/clan leader/);await f.db.query("UPDATE site_character_choices SET faction='harkonnen' WHERE user_id=?",[f.winner.id]);await assert.rejects(f.service.declare(f.winner,f.input),/alignment/);await f.db.query("UPDATE site_character_choices SET faction='atreides' WHERE user_id=?",[f.winner.id]);const declared=await f.service.declare(f.winner,f.input);await assert.rejects(f.capture(declared,{homeBlockId:randomUUID()}),/matching verified/);assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_rebellion_rewards')).n,0);
 }finally{f.db.close();}});
test('untrusted producers, development blocks, stale office deeds and revoked declarations fail without office or XP writes',async()=>{
 const f=await fixture({source:'web-development'});try{const declared=await f.service.declare(f.winner,f.input);await assert.rejects(f.capture(declared),/Development Home Blocks/);await assert.rejects(f.service.recordCapture(f.winner,{questKeyId:declared.keyId,eventId:randomUUID()}),/registered game/);await f.service.cancel(f.winner,{questKeyId:declared.keyId});assert.equal((await f.keys.list(f.winner.id)).find(k=>k.id===declared.keyId).status,'revoked');}finally{f.db.close();}
 const g=await fixture();try{const declared=await g.service.declare(g.winner,g.input),evidence=await g.capture(declared);await g.db.query("UPDATE political_office_terms SET outcome='resigned' WHERE id=?",[g.term]);await assert.rejects(g.service.applyCapture(g.producer,evidence));assert.equal((await g.db.first('SELECT COUNT(*) n FROM jarvis_rebellion_rewards')).n,0);assert.equal((await g.keys.list(g.winner.id)).find(k=>k.id===declared.keyId).status,'available');}finally{g.db.close();}
});

test('stale confirmation and revoked evidence cannot transfer a deed or consume the declaration',async()=>{
 const f=await fixture();try{
  await assert.rejects(f.service.declare(f.winner,{...f.input,expectedTermId:randomUUID()}),/changed/);
  assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_generated_instructions')).n,0);
  const declared=await f.service.declare(f.winner,f.input),evidence=await f.capture(declared);
  await f.db.query('UPDATE organisation_keys SET revoked_at=? WHERE id=?',[Date.now(),evidence.evidenceKeyId]);
  await assert.rejects(f.service.applyCapture(f.producer,evidence),/evidence key/);
  assert.equal((await f.keys.list(f.winner.id)).find(k=>k.id===declared.keyId).status,'available');
  assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_rebellion_rewards')).n,0);
  assert.equal((await f.db.first('SELECT outcome FROM political_office_terms WHERE id=?',[f.term])).outcome,'winner');
 }finally{f.db.close();}
});

test('a request UUID from an earlier season cannot create an orphan declaration key',async()=>{
 const f=await fixture();try{
  await f.service.declare(f.winner,f.input);const before=(await f.keys.list(f.winner.id)).length;
  await f.db.query("UPDATE jarvis_pol_progression_seasons SET state='closed' WHERE season_id='S01'");
  await f.db.query("INSERT INTO jarvis_pol_progression_seasons(season_id,starts_at,ends_at,level_cap,curve_base,state) VALUES('S02',0,?,0,25,'active')",[f.now()+100000]);
  await assert.rejects(f.service.declare(f.winner,f.input),/reference conflict/);
  assert.equal((await f.keys.list(f.winner.id)).length,before);
 }finally{f.db.close();}
});


test('a client ruler cannot bypass delegated politics through rebellion, including cross-type parent deeds',async()=>{
 for(const parentKind of ['clan','politics']){const f=await fixture();try{
  const before=(await f.db.first('SELECT COUNT(*) n FROM organisation_keys')).n;
  if(parentKind==='clan')await f.db.query('UPDATE site_clan_deeds SET parent_clan_id=? WHERE clan_id=?',[f.defender,f.attacker]);
  else await f.db.query('INSERT INTO jarvis_entity_relations VALUES(?,?,?,?,?,?,?,?,?)',['clan',f.attacker,'politics','emperor','conquest',randomUUID(),randomUUID(),f.incumbent.id,f.now()]);
  await assert.rejects(f.service.declare(f.winner,f.input),e=>e.status===403&&/mother organisation/.test(e.message));
  await assert.rejects(f.service.options(f.winner,f.attacker),e=>e.status===403);
  assert.equal((await f.db.first('SELECT COUNT(*) n FROM organisation_keys')).n,before);
  assert.equal((await f.service.list(f.winner,f.attacker)).length,0);
  if(parentKind==='clan')assert.equal((await f.service.list(f.incumbent,f.attacker)).length,0);
 }finally{f.db.close();}}
});
