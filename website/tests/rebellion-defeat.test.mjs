import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {fixture} from './rebellion-fixture.mjs';
async function defeat(f){const q=await f.service.declare(f.winner,f.input),holder=await f.db.first('SELECT minecraft_uuid FROM site_game_links WHERE user_id=?',[f.incumbent.id]);const evidence=await f.capture(q,{outcome:'defender-victory',homeBlockId:f.rebelHome,worldUuid:f.rebelWorld,winnerUuid:holder.minecraft_uuid});return {q,evidence,input:{evidenceKeyId:evidence.evidenceKeyId,requestId:randomUUID(),confirmed:true}};}
test('office forces capturing the rebel Home Block unlock one current-office decision; the clan becomes an office subsidiary without changing its local ruler',async()=>{
 const f=await fixture();try{
  const {q,evidence,input}=await defeat(f);assert.equal((await f.service.applyCapture(f.producer,evidence)).state,'awaiting-office-decision');
  assert.equal((await f.service.officeDecisions(f.incumbent)).decisions[0].keyId,q.keyId);assert.equal((await f.service.officeDecisions(f.winner)).decisions.length,0);
  await assert.rejects(f.service.claimDefeatedClan(f.winner,input),/current office holder/);
  await assert.rejects(f.service.cancel(f.winner,{questKeyId:q.keyId}),/cannot be withdrawn/);
  const beforeMembers=JSON.stringify(await f.db.query('SELECT * FROM site_clan_members'));
  const result=await f.service.claimDefeatedClan(f.incumbent,input);assert.equal(result.outcome,'defender-victory');assert.equal(result.controllingOffice,'emperor');
  const parent=await f.db.first('SELECT * FROM jarvis_entity_relations WHERE child_id=?',[f.attacker]);assert.equal(parent.parent_kind,'politics');assert.equal(parent.parent_id,'emperor');assert.equal(parent.relation_origin,'conquest');
  assert.equal((await f.db.first('SELECT owner_id FROM site_clans WHERE id=?',[f.attacker])).owner_id,f.winner.id);assert.equal(JSON.stringify(await f.db.query('SELECT * FROM site_clan_members')),beforeMembers);
  assert.equal((await f.db.first('SELECT user_id FROM political_office_terms WHERE id=?',[f.term])).user_id,f.incumbent.id);
  assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_rebellion_rewards')).n,0);
  assert.equal((await f.service.claimDefeatedClan(f.incumbent,input)).replayed,true);assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_entity_relations')).n,1);
  assert.equal((await f.keys.list(f.winner.id)).find(k=>k.id===q.keyId).status,'used');
 }finally{f.db.close();}
});
test('wrong Home Block and stale defeated-clan deeds cannot be used to seize a clan',async()=>{
 const f=await fixture();try{
  const q=await f.service.declare(f.winner,f.input),holder=await f.db.first('SELECT minecraft_uuid FROM site_game_links WHERE user_id=?',[f.incumbent.id]);
  await assert.rejects(f.capture(q,{outcome:'defender-victory',winnerUuid:holder.minecraft_uuid}),/matching verified/);
  const evidence=await f.capture(q,{outcome:'defender-victory',homeBlockId:f.rebelHome,worldUuid:f.rebelWorld,winnerUuid:holder.minecraft_uuid});
  await f.db.query('UPDATE site_clan_deeds SET version=version+1 WHERE clan_id=?',[f.attacker]);
  await assert.rejects(f.service.claimDefeatedClan(f.incumbent,{evidenceKeyId:evidence.evidenceKeyId,requestId:randomUUID(),confirmed:true}),/deed changed/);
  assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_entity_relations')).n,0);assert.equal((await f.keys.list(f.winner.id)).find(k=>k.id===q.keyId).status,'available');
 }finally{f.db.close();}
});
test('House decisions show only the linked race/faction; a foreign House is also rejected at execution',async()=>{
 const f=await fixture({officeKey:'atreides'});try{const choices=await f.service.options(f.winner,f.attacker);assert.ok(choices.some(c=>c.officeKey==='atreides'));assert.ok(!choices.some(c=>['harkonnen','corrino','ordos','fremen','spacing_guild','veiled_concord'].includes(c.officeKey)));await f.db.query("UPDATE site_character_choices SET faction='harkonnen' WHERE user_id=?",[f.winner.id]);await assert.rejects(f.service.declare(f.winner,f.input),/alignment/);}finally{f.db.close();}
});
