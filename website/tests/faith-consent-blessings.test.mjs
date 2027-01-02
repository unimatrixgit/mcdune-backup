import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {clanFaithFixture} from './clan-faith-fixture.mjs';
import {FAITH_BLESSING_SCHEMA,createFaithBlessings,faithMultipliers,validFaithReward} from '../node/faith-blessings.mjs';
import {ensureFaithQuestPolicy} from '../node/progression-pol.mjs';
import {STAFF_OFFICE_ACCOUNT_ID} from '../node/organisation-keys.mjs';
test('parallel faith blessings require owner consent and retain historical reward proof after a later lawful conversion',async()=>{
 const f=await clanFaithFixture();try{
  await f.db.query(FAITH_BLESSING_SCHEMA);f.db.faithBlessingsEnabled=true;await ensureFaithQuestPolicy(f.db,f.keys,{clock:f.clock});await f.db.query("UPDATE organisation_keys SET used_at=? WHERE account_id=? AND scope_id='policy:POL:S01:v6'",[f.clock(),STAFF_OFFICE_ACCOUNT_ID]);
  const service=createFaithBlessings(f.db,f.keys,{clock:f.clock}),request=id=>({decisionId:id,requestId:randomUUID(),clanId:f.clan});
  await assert.rejects(service.grant(f.people.Owner,request('holy-day')),/first accept/);
  const offer=f.offer('BG-CONVERT');await f.service.offer(f.people.Ceo,offer);await f.service.reply(f.people.Other,f.reply(offer.requestId));
  const production=createFaithBlessings({...f.db,first:undefined,query:f.db.query.bind(f.db)},f.keys,{clock:f.clock});assert.equal((await production.read(f.people.Ceo)).clans[0].decisions.length,3);
  await assert.rejects(service.grant(f.people.Owner,request('holy-day')),/first accept/);await assert.rejects(service.grant(f.people.Owner,request('sisterhood-patronage')),/authority/);
  await service.grant(f.people.Ceo,request('sisterhood-patronage'));const boost=await faithMultipliers(f.db,f.db,f.people.Member.id,{clock:f.clock});assert.equal(boost.dm,2);assert.equal(boost.xp,1);assert.ok(boost.dmProof.faithConsentRequestId);
  const valid=proof=>validFaithReward(f.db,proof,{accountId:f.people.Member.id,claimedAt:1000});assert.equal(await valid(boost.dmProof),true);assert.equal(await valid({...boost.dmProof,faithConsentRequestId:randomUUID()}),false);const {faithConsentRequestId:_,...stripped}=boost.dmProof;assert.equal(await valid(stripped),false);
  f.setTime(1000+7*86400000);const next=f.offer();await f.service.offer(f.people.Owner,next);await f.service.reply(f.people.Other,f.reply(next.requestId));assert.equal(await valid(boost.dmProof),true);
  await assert.rejects(service.grant(f.people.Ceo,request('sisterhood-discipline')),/first accept/);await service.grant(f.people.Owner,request('holy-day'));assert.equal((await faithMultipliers(f.db,f.db,f.people.Member.id,{clock:f.clock})).xp,2);
 }finally{f.db.close();}
});
test('new faith officers cannot grant a bonus beyond their appointment and existing pre-consent blessings keep only their original term',async()=>{
 const f=await clanFaithFixture();try{
  await f.db.query(FAITH_BLESSING_SCHEMA);f.db.faithBlessingsEnabled=true;const service=createFaithBlessings(f.db,f.keys,{clock:f.clock});f.db.clanFaithEnabled=false;await service.grant(f.people.Owner,{decisionId:'holy-day',requestId:randomUUID(),clanId:f.clan});assert.equal((await faithMultipliers(f.db,f.db,f.people.Member.id,{clock:f.clock})).xp,2);
  f.setTime(1001);await ensureFaithQuestPolicy(f.db,f.keys,{clock:f.clock});await f.db.query("UPDATE organisation_keys SET used_at=? WHERE account_id=? AND scope_id='policy:POL:S01:v6'",[f.clock(),STAFF_OFFICE_ACCOUNT_ID]);f.db.clanFaithEnabled=true;assert.equal((await faithMultipliers(f.db,f.db,f.people.Member.id,{clock:f.clock})).xp,2);
  const offer=f.offer('BG-CONVERT');await f.service.offer(f.people.Ceo,offer);await f.service.reply(f.people.Other,f.reply(offer.requestId));assert.equal((await faithMultipliers(f.db,f.db,f.people.Member.id,{clock:f.clock})).xp,1);
  await f.db.query("INSERT INTO political_appointment_deeds(id,office_key,source_term_id,user_id,role_key,title,appointment_type,target_kind,target_id,starts_at,expires_at,issuer_id,request_id) VALUES(?,'veiled_concord',?,?,'officer','Reverend Mother','job','clan',?,0,2000,?,?)",[randomUUID(),f.terms.veiled_concord,f.people.Member.id,f.clan,f.people.Ceo.id,randomUUID()]);
  await service.grant(f.people.Member,{decisionId:'reverend-blessing',requestId:randomUUID(),clanId:f.clan});assert.equal((await f.db.first("SELECT expires_at FROM jarvis_faith_blessings WHERE decision_id='reverend-blessing'")).expires_at,2000);assert.equal((await faithMultipliers(f.db,f.db,f.people.Member.id,{clock:f.clock})).xp,2);f.setTime(2000);assert.equal((await faithMultipliers(f.db,f.db,f.people.Member.id,{clock:f.clock})).xp,1);
 }finally{f.db.close();}
});
