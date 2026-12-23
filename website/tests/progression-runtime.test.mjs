import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {companyFixture} from './company-deed-fixture.mjs';
import {initializeProgression} from '../node/progression-schema.mjs';
import {ensureProgressionPolicy} from '../node/progression-policy.mjs';
import {createProgressionRuntime} from '../node/progression-runtime.mjs';
async function fixture(){
 const f=await companyFixture();await initializeProgression(f.db);await ensureProgressionPolicy(f.db,f.keys,{clock:()=>1000});
 f.db.sqlite.exec('CREATE TABLE site_kit_blueprints(id TEXT,owner_user_id TEXT,name TEXT,active INT,commerce_kind TEXT,version INT);CREATE TABLE site_kit_listings(id TEXT,blueprint_id TEXT,blueprint_version INT,active INT,published INT,price_cents INT);CREATE TABLE political_voters(round_id TEXT,player_uuid TEXT,user_id TEXT);CREATE TABLE political_ballots(id TEXT,round_id TEXT,player_uuid TEXT,created_at INT);CREATE TABLE political_ballot_allocations(ballot_id TEXT,votes INT);');
 return {...f,runtime:createProgressionRuntime(f.db,null,f.keys,{clock:()=>2000})};
}
test('atelier progression recognises only the player’s saved designs and confirmed current listing version',async()=>{
 const f=await fixture();try{
  const id=randomUUID();await f.db.query("INSERT INTO site_kit_blueprints VALUES(?,?,'Arena kit',1,'personal_sale',2)",[id,f.people.Owner.id]);
  await f.runtime.collect(f.people.Member);let view=await f.runtime.quests.list(f.people.Member);assert.equal(view.quests.find(q=>q.id==='S1-I-01').canClaim,false);
  await f.db.query('UPDATE site_kit_blueprints SET owner_user_id=? WHERE id=?',[f.people.Member.id,id]);
  await f.db.query('INSERT INTO site_kit_listings VALUES(?,?,1,1,1,100)',[randomUUID(),id]);await f.runtime.collect(f.people.Member);
  await f.runtime.quests.claim(f.people.Member,{definitionId:'S1-I-01',requestId:randomUUID(),revision:1});view=await f.runtime.quests.list(f.people.Member);assert.equal(view.quests.find(q=>q.id==='S1-I-02').canClaim,false);
  await f.db.query('UPDATE site_kit_listings SET blueprint_version=2');const status=await f.runtime.collect(f.people.Member);assert.equal(status.sources.find(s=>s.name==='atelier').state,'available');
  view=await f.runtime.quests.list(f.people.Member);assert.equal(view.quests.find(q=>q.id==='S1-I-02').canClaim,true);assert.equal(view.quests.find(q=>q.id==='S1-I-03').progress,0);
 }finally{f.db.close();}
});
test('civic counters use attributed, allocated ballots; an interface visit cannot fabricate a vote',async()=>{
 const f=await fixture();try{
  await f.runtime.recordPoliticalVisit(f.people.Member);await f.runtime.recordPoliticalVisit(f.people.Member);
  await f.runtime.quests.claim(f.people.Member,{definitionId:'S1-G-01',requestId:randomUUID(),revision:1});
  const round=randomUUID(),ballot=randomUUID(),player=randomUUID();await f.db.query('INSERT INTO political_voters VALUES(?,?,?)',[round,player,f.people.Other.id]);await f.db.query('INSERT INTO political_ballots VALUES(?,?,?,1500)',[ballot,round,player]);await f.db.query('INSERT INTO political_ballot_allocations VALUES(?,1)',[ballot]);
  await f.runtime.collect(f.people.Member);assert.equal((await f.runtime.quests.list(f.people.Member)).quests.find(q=>q.id==='S1-G-02').canClaim,false);
  await f.db.query('UPDATE political_voters SET user_id=?',[f.people.Member.id]);await f.runtime.collect(f.people.Member);
  assert.equal((await f.runtime.quests.list(f.people.Member)).quests.find(q=>q.id==='S1-G-02').canClaim,true);
  assert.equal((await f.db.query("SELECT event_id FROM jarvis_progression_observations WHERE source='verified-website-visit'")).length,1);
 }finally{f.db.close();}
});


test('saved organisation kitsets and their real publication advance the existing atelier quest chain',async()=>{
 const f=await fixture();try{
  const {initializeKitsets,createKitsets}=await import('../node/kitsets.mjs');const {defaultItemDesign}=await import('../control-panel/public/item-design-model.mjs');
  await initializeKitsets(f.db);const kits=createKitsets(f.db,f.keys,{authorize:async actor=>actor.id===f.people.Member.id}),id=randomUUID();
  await kits.save(f.people.Member,{id,revision:0,design:{version:1,name:'Atelier expedition',owner:{kind:'office',id:'emperor'},items:[{id:randomUUID(),quantity:1,design:defaultItemDesign('dr_s1_legendary_mk14_helmet')}]}});
  await f.runtime.collect(f.people.Member);let journal=await f.runtime.quests.list(f.people.Member);assert.equal(journal.quests.find(q=>q.id==='S1-I-01').canClaim,true);
  await f.runtime.quests.claim(f.people.Member,{definitionId:'S1-I-01',requestId:randomUUID(),revision:1});
  await f.runtime.collect(f.people.Member);journal=await f.runtime.quests.list(f.people.Member);assert.equal(journal.quests.find(q=>q.id==='S1-I-02').canClaim,false);
  await kits.publish(f.people.Member,{id,revision:1,priceMinor:100,confirmed:true});await f.runtime.collect(f.people.Member);
  journal=await f.runtime.quests.list(f.people.Member);assert.equal(journal.quests.find(q=>q.id==='S1-I-02').canClaim,true);
  await f.runtime.collect(f.people.Other);journal=await f.runtime.quests.list(f.people.Other);assert.equal(journal.quests.find(q=>q.id==='S1-I-01').canClaim,false);
 }finally{f.db.close();}
});
