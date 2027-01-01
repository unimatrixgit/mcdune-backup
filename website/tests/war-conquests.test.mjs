import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {companyFixture} from './company-deed-fixture.mjs';
import {GENERATOR_SCHEMA} from '../node/jarvis-master-generator.mjs';
import {createClanWarConquests} from '../node/war-conquests.mjs';
import {createWarCampaign,captureWarProvince} from '../node/war-campaign-model.mjs';
import {entityParent,setEntityParent} from '../node/entity-relations.mjs';
import {WAR_SETTLEMENT_JOB_SCHEMA,queueWarSettlement,drainWarSettlements} from '../node/war-settlement-jobs.mjs';

async function fixture(){
 const f=await companyFixture();await f.db.query(GENERATOR_SCHEMA);await f.db.query(WAR_SETTLEMENT_JOB_SCHEMA);
 f.db.sqlite.exec('CREATE TABLE account_audit(id TEXT PRIMARY KEY,actor_id TEXT,action TEXT,details TEXT,created_at INTEGER);CREATE TABLE site_clan_charters(clan_id TEXT PRIMARY KEY,charter_kind TEXT);CREATE TABLE site_clan_deeds(clan_id TEXT PRIMARY KEY,parent_clan_id TEXT,version INTEGER,updated_at INTEGER)');
 const winner=randomUUID(),loser=randomUUID(),client=randomUUID();
 for(const id of [winner,loser,client]){await f.db.query('INSERT INTO site_clans(id,name,owner_id,active) VALUES(?,?,?,1)',[id,id,id===winner?f.people.Owner.id:f.people.Other.id]);await f.db.query("INSERT INTO site_clan_charters VALUES(?,'royal')",[id]);await f.db.query('INSERT INTO site_clan_deeds VALUES(?,NULL,1,0)',[id]);}
 await f.db.transaction(tx=>setEntityParent(tx,{childKind:'clan',childId:client,parentKind:'clan',parentId:loser,origin:'created',keyId:randomUUID(),requestId:randomUUID(),actorId:f.people.Other.id}));
 const teams=[winner,loser].map(id=>({id,name:id,party:{kind:'clan',id},roster:[{uuid:randomUUID()}]}));
 const provinces=teams.map(t=>{const id=randomUUID();return {id,kind:'clan',organisationId:t.id,name:'Home',sideId:t.id,deedKeyId:randomUUID(),claimRevision:1,server:'arrakis',homeBlock:{id,source:'minecraft',worldUuid:randomUUID(),position:{x:0,y:64,z:0}}};});
 let campaign=createWarCampaign({id:randomUUID(),mode:'clan',startsAt:3600000,endsAt:7200000,teams,provinces});
 const p=provinces[1];campaign=captureWarProvince(campaign,{eventId:randomUUID(),playerUuid:teams[0].roster[0].uuid,provinceId:p.id,server:'arrakis',worldUuid:p.homeBlock.worldUuid,chunkX:0,chunkZ:0,claimRevision:1,expectedRevision:1},3600001).campaign;
 let valid=true;const settle=createClanWarConquests(f.db,f.keys,{readWinningCampaign:async()=>campaign,verifySnapshot:async()=>{if(!valid)throw Error('Current deed changed');return {winnerId:winner,winnerOwnerId:f.people.Owner.id,loserIds:[loser]};}});
 return {...f,winner,loser,client,campaign,settle,invalidate:()=>valid=false};
}
test('a verified victory consumes one system parent key, preserves owners and transfers the entire losing client branch',async()=>{
 const f=await fixture();try{
  const original=await entityParent(f.db,'clan',f.client),receipt=await f.settle(f.campaign.id);assert.equal(receipt.state,'applied');assert.equal((await entityParent(f.db,'clan',f.loser)).parent_id,f.winner);assert.deepEqual(await entityParent(f.db,'clan',f.client),original);
  assert.equal((await f.db.first('SELECT owner_id FROM site_clans WHERE id=?',[f.loser])).owner_id,f.people.Other.id);
  const key=await f.db.first('SELECT key_type,used_at FROM organisation_keys WHERE id=?',[receipt.keyId]);assert.equal(key.key_type,'staff-parent-link');assert.notEqual(key.used_at,null);
  f.invalidate();assert.equal((await f.settle(f.campaign.id)).replayed,true,'Already applied conquest is not undone or revalidated as a new grant.');
  assert.equal((await f.db.first('SELECT COUNT(*) n FROM organisation_keys WHERE scope_id=?',['war-conquest:'+f.campaign.id])).n,1);
 }finally{f.db.close();}
});
test('failed settlement rolls back parent changes and key consumption; the same issued key safely retries',async()=>{
 const f=await fixture();try{
  f.db.sqlite.exec("CREATE TRIGGER fail_conquest_audit BEFORE INSERT ON account_audit BEGIN SELECT RAISE(ABORT,'simulated audit failure'); END");
  await assert.rejects(f.settle(f.campaign.id),/simulated audit/);assert.equal(await entityParent(f.db,'clan',f.loser),null);
  const key=await f.db.first('SELECT id,used_at FROM organisation_keys WHERE scope_id=?',['war-conquest:'+f.campaign.id]);assert.equal(key.used_at,null);
  f.db.sqlite.exec('DROP TRIGGER fail_conquest_audit');const result=await f.settle(f.campaign.id);assert.equal(result.keyId,key.id);assert.equal((await entityParent(f.db,'clan',f.loser)).parent_id,f.winner);
 }finally{f.db.close();}
});
test('the bank-side victory outbox retains failed jobs with backoff and marks only an applied key complete',async()=>{
 const f=await fixture();try{
  let now=1000,calls=0;await f.db.transaction(tx=>queueWarSettlement(tx,f.campaign.id,now));
  await drainWarSettlements(f.db,async()=>{calls++;throw Error('Transient outage');},{clock:()=>now});
  assert.equal((await f.db.first('SELECT state FROM jarvis_war_settlement_jobs')).state,'pending');await drainWarSettlements(f.db,async()=>{calls++;},{clock:()=>now});assert.equal(calls,1);
  now+=30000;await drainWarSettlements(f.db,f.settle,{clock:()=>now});assert.equal((await f.db.first('SELECT state FROM jarvis_war_settlement_jobs')).state,'applied');
 }finally{f.db.close();}
});
