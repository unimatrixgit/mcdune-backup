import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {fixture} from './rebellion-fixture.mjs';
import {verifyDeedAcquisition} from '../node/deed-acquisition-proof.mjs';
import {createProgressionRuntime} from '../node/progression-runtime.mjs';
async function prepare(f){
 const quest=await f.service.declare(f.winner,f.input);
 const holder=await f.db.first('SELECT minecraft_uuid FROM site_game_links WHERE user_id=?',[f.incumbent.id]);
 const evidence=await f.capture(quest,{outcome:'defender-victory',homeBlockId:f.rebelHome,worldUuid:f.rebelWorld,winnerUuid:holder.minecraft_uuid});
 return {quest,evidence,decision:{evidenceKeyId:evidence.evidenceKeyId,requestId:randomUUID(),confirmed:true},proof:{accountId:f.incumbent.id,kind:'clan',entityId:f.attacker,origin:'conquest',sourceKeyId:quest.keyId}};
}
test('only a completed defender decision counts as a conquest, and the existing quest collector counts it once',async()=>{
 const f=await fixture();try{
  const {quest,evidence,decision,proof}=await prepare(f);
  assert.equal(await verifyDeedAcquisition(f.db,null,proof),false,'A recorded victory is not an applied deed acquisition');
  await f.service.claimDefeatedClan(f.incumbent,decision);
  assert.equal(await verifyDeedAcquisition(f.db,null,proof),true);
  for(const invalid of [{accountId:f.winner.id},{entityId:f.defender},{kind:'company'},{sourceKeyId:evidence.evidenceKeyId},{sourceKeyId:null},{origin:'created'}])assert.equal(await verifyDeedAcquisition(f.db,null,{...proof,...invalid}),false);
  let held=false;
  const central={query:async(...args)=>{assert.equal(held,false,'Proof reader requested another central pool connection');return f.db.query(...args);},transaction:work=>f.db.transaction(async tx=>{held=true;try{return await work(tx);}finally{held=false;}})};
  const runtime=createProgressionRuntime(central,null,f.keys,{clock:f.now});
  const result=await runtime.collect(f.incumbent);assert.equal(result.sources.find(s=>s.name==='clan-conquests').state,'available');
  await runtime.collect(f.incumbent);
  assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_progression_acquisitions WHERE account_id=?',[f.incumbent.id])).n,1);
  assert.equal((await f.db.first("SELECT quantity FROM jarvis_progression_facts WHERE account_id=? AND metric='acquired-clan'",[f.incumbent.id])).quantity,1);
  assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_pol_progression_acquisitions')).n,0);
  assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_quest_claims')).n,0,'Collecting evidence does not claim XP');
  await f.db.query('INSERT INTO jarvis_quest_config(definition_id,revision,xp,reward_json,updated_by,updated_at) VALUES(?,1,1000,NULL,?,?)',['S1-ACQUIRE-CLAN-1',f.incumbent.id,f.now()]);
  const claim={definitionId:'S1-ACQUIRE-CLAN-1',requestId:randomUUID(),revision:1};
  await runtime.quests.claim(f.incumbent,claim);assert.equal((await runtime.quests.claim(f.incumbent,claim)).replayed,true);
  assert.equal((await f.db.first('SELECT total_xp FROM jarvis_progression_accounts WHERE account_id=?',[f.incumbent.id])).total_xp,2000,'Optional acquisition keeps the existing double XP rule');
  assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_pol_progression_accounts')).n,0);
  // Historical acquisition survives later loss of the office or parent relation.
  await f.db.query('DELETE FROM jarvis_entity_relations WHERE child_id=?',[f.attacker]);
  f.clock(f.now()+86400001);assert.equal(await verifyDeedAcquisition(f.db,null,proof),true);
  assert.equal((await f.keys.list(f.winner.id)).find(k=>k.id===quest.keyId).status,'used');
 }finally{f.db.close();}
});
test('revoked evidence, altered receipt bindings and missing deed audit never count as a verified conquest',async()=>{
 const f=await fixture();try{
  const {quest,evidence,decision,proof}=await prepare(f);await f.service.claimDefeatedClan(f.incumbent,decision);
  await f.db.query('UPDATE organisation_keys SET revoked_at=1 WHERE id=?',[evidence.evidenceKeyId]);assert.equal(await verifyDeedAcquisition(f.db,null,proof),false);
  await f.db.query('UPDATE organisation_keys SET revoked_at=NULL WHERE id=?',[evidence.evidenceKeyId]);
  const saved=await f.db.first('SELECT manifest_json FROM jarvis_generated_instructions WHERE key_id=?',[quest.keyId]),m=JSON.parse(saved.manifest_json);m.receipt.officeKey='atreides';await f.db.query('UPDATE jarvis_generated_instructions SET manifest_json=? WHERE key_id=?',[JSON.stringify(m),quest.keyId]);assert.equal(await verifyDeedAcquisition(f.db,null,proof),false);
  await f.db.query('UPDATE jarvis_generated_instructions SET manifest_json=? WHERE key_id=?',[saved.manifest_json,quest.keyId]);
  await f.db.query("DELETE FROM account_audit WHERE action='entity-parent-changed'");assert.equal(await verifyDeedAcquisition(f.db,null,proof),false);
 }finally{f.db.close();}
});
