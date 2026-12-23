import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {fixture} from './rebellion-fixture.mjs';
import {createClanWarConquests} from '../node/war-conquests.mjs';
import {politicalConquestAuthority,settlePoliticalConquest} from '../node/war-political-conquests.mjs';
import {entityParent} from '../node/entity-relations.mjs';
async function rig(){
 const f=await fixture(),incumbentUuid=(await f.db.first('SELECT minecraft_uuid FROM site_game_links WHERE user_id=?',[f.incumbent.id])).minecraft_uuid,teams=[{id:randomUUID(),party:{kind:'politics',id:'atreides'},mandates:[{officeKey:'atreides',ownerUuid:f.mc}],clanDeeds:[]},{id:randomUUID(),party:{kind:'politics',id:'emperor'},clanDeeds:[{id:f.defender}]},{id:randomUUID(),party:{kind:'politics',id:'harkonnen'},clanDeeds:[]}];
 const client=randomUUID();await f.db.query("INSERT INTO site_clans VALUES(?,?,?,'kaladam',1)",[client,'Nested client',f.people.Other.id]);await f.db.query('INSERT INTO site_clan_deeds VALUES(?,?,1,0)',[client,f.defender]);
 const campaign={id:randomUUID(),mode:'universal',winnerSideId:teams[0].id,teams,provinces:[{id:f.home,imperial:true,sideId:teams[1].id,ownerSideId:teams[0].id,mandateTermId:f.term,deedOwnerUuid:incumbentUuid}],captures:[{sideId:teams[0].id}]};
 const state={clans:[{id:f.defender,lifecycle:'active',ownerUuid:incumbentUuid,parent:{kind:'politics',id:'emperor'}},{id:client,lifecycle:'active',ownerUuid:randomUUID(),parent:{kind:'clan',id:f.defender}}],companies:[]};
 const settle=createClanWarConquests(f.db,f.keys,{readWinningCampaign:async()=>campaign,verifySnapshot:tx=>politicalConquestAuthority(tx,campaign,state),settlePolitical:settlePoliticalConquest,clock:f.now});
 return {...f,client,campaign,settle};
}
test('Imperial defeat atomically transfers the term and preserves original owners and nested clients under the institution',async()=>{
 const f=await rig();try{
  const old=await f.db.first('SELECT * FROM site_clan_deeds WHERE clan_id=?',[f.client]),result=await f.settle(f.campaign.id);
  assert.equal(result.state,'applied');assert.ok(result.imperialSuccession.termId);assert.equal((await entityParent(f.db,'clan',f.defender)).parent_id,'emperor');assert.equal((await entityParent(f.db,'clan',f.defender)).relation_origin,'conquest');assert.deepEqual(await f.db.first('SELECT * FROM site_clan_deeds WHERE clan_id=?',[f.client]),old);
  assert.equal((await f.db.first('SELECT owner_id FROM site_clans WHERE id=?',[f.defender])).owner_id,f.incumbent.id);
  const term=await f.db.first('SELECT * FROM political_office_terms WHERE id=?',[result.imperialSuccession.termId]);assert.equal(term.user_id,f.winner.id);assert.equal(term.player_uuid,f.mc);assert.equal((await f.db.first('SELECT outcome FROM political_office_terms WHERE id=?',[f.term])).outcome,'superseded');assert.equal((await f.settle(f.campaign.id)).replayed,true);
 }finally{f.db.close();}
});
test('a failure during Imperial succession rolls back every conquest write and leaves its original key available for retry',async()=>{
 const f=await rig();try{
  f.db.sqlite.exec("CREATE TRIGGER fail_succession BEFORE INSERT ON political_office_events BEGIN SELECT RAISE(ABORT,'succession failure'); END;");
  await assert.rejects(f.settle(f.campaign.id),/succession failure/);assert.equal(await entityParent(f.db,'clan',f.defender),null);assert.equal((await f.db.first('SELECT outcome FROM political_office_terms WHERE id=?',[f.term])).outcome,'winner');
  const key=await f.db.first('SELECT id,used_at FROM organisation_keys WHERE scope_id=?',['war-conquest:'+f.campaign.id]);assert.equal(key.used_at,null);
  f.db.sqlite.exec('DROP TRIGGER fail_succession');assert.equal((await f.settle(f.campaign.id)).keyId,key.id);
 }finally{f.db.close();}
});
