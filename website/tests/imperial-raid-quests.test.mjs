import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {imperialRaidFixture} from './imperial-raid-fixture.mjs';
import {initializeProgression} from '../node/progression-schema.mjs';
import {initializeSystemCharacters} from '../node/system-characters.mjs';
import {systemCharacter} from '../node/system-character-catalogue.mjs';
import {STAFF_OFFICE_ACCOUNT_ID} from '../node/organisation-keys.mjs';
import {createImperialRaidQuests} from '../node/imperial-raid-quests.mjs';
const id=n=>'00000000-0000-4000-8000-'+String(n).padStart(12,'0');
test('players without paid raids see no raid quests and need no issuer/key or empty SQL IN list',async()=>{
 const f=await imperialRaidFixture();try{const query=f.db.query.bind(f.db);f.db.query=(sql,args)=>{assert.doesNotMatch(sql,/IN\s*\(\s*\)/i);return query(sql,args);};assert.deepEqual((await createImperialRaidQuests(f.db,f.keys,{clock:f.clock}).list({id:id(10)})).quests,[]);assert.equal((await f.db.first('SELECT COUNT(*) n FROM organisation_keys')).n,0);}finally{f.close();}
});
async function fixture(){
 const f=await imperialRaidFixture();await initializeProgression(f.db);await initializeSystemCharacters(f.db);
 await f.db.query('ALTER TABLE site_accounts ADD COLUMN display_name TEXT');
 const c=systemCharacter('gurney_halleck'),grant=await f.keys.issue({accountId:STAFF_OFFICE_ACCOUNT_ID,keyType:'system-identity',scopeId:'character:gurney_halleck:v1',authorize:async()=>undefined});
 await f.db.query("INSERT INTO site_accounts(id,username,display_name,role,password_hash) VALUES(?,?,?,'system_account','!system')",[id(80),c.username,c.name]);
 await f.db.query('INSERT INTO site_game_links VALUES(?,?)',[id(80),id(81)]);
 await f.db.query('INSERT INTO jarvis_system_identities VALUES(?,?,?,?,?,?,?)',[id(80),grant.id,'gurney_halleck',id(81),JSON.stringify(c),id(10),f.clock()]);
 const {response}=await f.accept(),p=response.order,quests=createImperialRaidQuests(f.db,f.keys,{clock:f.clock});
 async function terminal(outcome){
  let start=0,active=0;if(!['spawn_failed','cancelled'].includes(outcome)){start=p.acceptedAt+600000;f.setTime(start);await f.service.execute({action:'ack',server:'arrakis',orderId:p.id,eventId:randomUUID(),phase:'started',occurredAt:start});active=outcome==='survived'?900000:1000;f.setTime(start+active);}
  const eventId=randomUUID();await f.service.execute({action:'outcome',server:'arrakis',orderId:p.id,eventId,outcome,startedAt:start,occurredAt:f.clock(),activeMillis:active});
  return {orderId:p.id,eventId,actorId:id(10),outcome,xp:outcome==='survived'?1000:100};
 }
 return {...f,p,quests,terminal,actor:{id:id(10)}};
}
test('paid survival and defeat use existing Reputation keys/ledger, exact1000/100, no personal XP/cash/reward jobs',async()=>{
 for(const [outcome,xp]of [['survived',1000],['commander_defeated',100]]){
  const f=await fixture();try{
   const before=(await f.quests.list(f.actor)).quests[0];assert.equal(before.title,'Summon a Rival Raid');assert.equal(before.canClaim,false);
   const payload=await f.terminal(outcome),balances=await f.db.query('SELECT id,balance_minor FROM pb_accounts ORDER BY id');
   await f.quests.complete(null,payload);await f.quests.complete(null,payload);
   assert.equal((await f.db.first('SELECT total_xp FROM jarvis_pol_progression_accounts WHERE account_id=?',[f.actor.id])).total_xp,xp);
   assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_pol_quest_claims')).n,1);
   assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_progression_accounts')).n,0);
   assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_pol_quest_reward_jobs')).n,0);
   assert.deepEqual(await f.db.query('SELECT id,balance_minor FROM pb_accounts ORDER BY id'),balances);
   const q=(await f.quests.list(f.actor)).quests[0];assert.equal(q.state,'claimed');assert.equal(q.xp,xp);assert.equal(q.canClaim,false);
  }finally{f.close();}
 }
});
test('neutral or merely accepted orders cannot mint a reward; forged job outcome and event are rejected',async()=>{
 const f=await fixture();try{
  await assert.rejects(f.quests.claim(f.actor,{definitionId:'RAID-'+f.p.id,revision:1,requestId:randomUUID()}),/not complete/);
  const payload=await f.terminal('spawn_failed');await assert.rejects(f.quests.complete(null,payload),/binding/);
  assert.equal((await f.quests.list(f.actor)).quests[0].canStart,false);
  assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_pol_quest_claims')).n,0);
 }finally{f.close();}
 const g=await fixture();try{const p=await g.terminal('commander_defeated');await assert.rejects(g.quests.complete(null,{...p,xp:1000}),/binding/);await assert.rejects(g.quests.complete(null,{...p,eventId:randomUUID()}),/binding/);}finally{g.close();}
});
test('issuer, paid key, original identity, terminal proof and season must remain valid',async()=>{
 for(const mutate of [
  f=>f.db.query("UPDATE organisation_keys SET revoked_at=1 WHERE key_type='system-identity'"),
  f=>f.db.query('UPDATE organisation_keys SET revoked_at=1 WHERE id=?',[f.p.receiptKeyId]),
  f=>f.db.query('UPDATE site_game_links SET minecraft_uuid=? WHERE user_id=?',[randomUUID(),f.actor.id]),
  f=>f.db.query("UPDATE jarvis_imperial_raid_events SET event_hash='corrupt' WHERE event_id=(SELECT terminal_event_id FROM jarvis_imperial_raid_orders WHERE id=?)",[f.p.id]),
  f=>f.db.query("UPDATE jarvis_imperial_raid_orders SET season_id='S99' WHERE id=?",[f.p.id])
 ]){const f=await fixture();try{const p=await f.terminal('survived');await mutate(f);await assert.rejects(f.quests.complete(null,p));assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_pol_quest_claims')).n,0);}finally{f.close();}}
});
