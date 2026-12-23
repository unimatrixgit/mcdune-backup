import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {companyFixture} from './company-deed-fixture.mjs';
import {initializeBoardDelegations,createBoardDelegations} from '../node/board-control-delegation.mjs';
import {STAFF_OFFICE_ACCOUNT_ID} from '../node/organisation-keys.mjs';
async function fixture(){
 const f=await companyFixture();await initializeBoardDelegations(f.db);f.db.sqlite.exec('CREATE TABLE account_audit(id TEXT PRIMARY KEY,actor_id TEXT,action TEXT,details TEXT,created_at INT)');
 const id=randomUUID();let now=Date.now(),staff=true;
 const source={organisation:{kind:'company',id,name:'Company',lifecycle:'active'},source:{kind:'company-deed',id,version:1,ownerId:f.people.Owner.id,refs:{}},template:{id:'private-organisation',version:1},policy:{members:[{id:f.people.Owner.id,role:'owner',binding:'joined:1'},{id:f.people.Member.id,role:'member',binding:'joined:2'}],managers:[f.people.Owner.id]}};
 const service=createBoardDelegations(f.db,f.keys,{clock:()=>now,resolveSource:async()=>structuredClone(source),authorizeStaff:async actor=>staff&&actor.id===f.people.Other.id});
 return {...f,id,source,service,staff:f.people.Other,input:{kind:'company',id,memberId:f.people.Member.id,requestId:randomUUID(),expiresAt:now+86400000,reason:'Leader absence',ticketId:'411'},advance:()=>now+=86400001,revokeStaff:()=>staff=false};
}
test('an ordinary staff key temporarily transfers only board control, preserves ownership, and can be revoked without a timer',async()=>{
 const f=await fixture();try{
  await assert.rejects(f.service.issue(f.people.Member,f.input),/staff overwrite/);
  const grant=await f.service.issue(f.staff,f.input);assert.equal((await f.service.issue(f.staff,f.input)).created,false);
  const result=await f.service.effective('company',f.id,f.source);assert.deepEqual(result.policy.managers,[f.people.Member.id]);assert.equal(result.source.ownerId,f.people.Owner.id);assert.deepEqual(f.source.policy.managers,[f.people.Owner.id]);
  assert.equal(result.source.refs.boardControlKeyId,grant.keyId);assert.equal((await f.db.first('SELECT COUNT(*) n FROM site_company_deeds')).n,0);assert.equal((await f.db.first('SELECT COUNT(*) n FROM site_company_members')).n,0);
  const key=(await f.keys.list(STAFF_OFFICE_ACCOUNT_ID)).find(k=>k.id===grant.keyId);assert.equal(key.keyType,'staff-parent-link');assert.equal(key.status,'available');
  await f.keys.revoke({accountId:STAFF_OFFICE_ACCOUNT_ID,keyId:grant.keyId,authorize:async()=>true});assert.deepEqual((await f.service.effective('company',f.id,f.source)).policy.managers,[f.people.Owner.id]);
 }finally{f.db.close();}
});
test('expiry, leaving the roster or a deed transfer restores the current deed policy; a rename alone does not cancel control',async()=>{
 const f=await fixture();try{
  await f.service.issue(f.staff,f.input);f.source.source.version++;f.source.organisation.name='Renamed';assert.deepEqual((await f.service.effective('company',f.id,f.source)).policy.managers,[f.people.Member.id]);
  f.source.policy.members=f.source.policy.members.filter(m=>m.id!==f.people.Member.id);assert.deepEqual((await f.service.effective('company',f.id,f.source)).policy.managers,[f.people.Owner.id]);
  f.source.policy.members.push({id:f.people.Member.id,role:'member',binding:'joined:3'});assert.deepEqual((await f.service.effective('company',f.id,f.source)).policy.managers,[f.people.Owner.id],'Rejoining does not resurrect the previous overwrite');
  f.advance();assert.deepEqual((await f.service.effective('company',f.id,f.source)).policy.managers,[f.people.Owner.id]);
 }finally{f.db.close();}
 const g=await fixture();try{
  await g.service.issue(g.staff,g.input);g.source.source.ownerId=g.people.Member.id;g.source.policy.managers=[g.people.Member.id];g.source.policy.members.find(m=>m.id===g.people.Member.id).role='owner';g.source.policy.members.find(m=>m.id===g.people.Owner.id).role='member';
  const result=await g.service.effective('company',g.id,g.source);assert.equal(result.source.refs.boardControlKeyId,undefined);assert.deepEqual(result.policy.managers,[g.people.Member.id]);
 }finally{g.db.close();}
});
test('nonmembers, expired instructions, lost staff authority and mismatched repeated references cannot create board control',async()=>{
 const f=await fixture();try{
  await assert.rejects(f.service.issue(f.staff,{...f.input,memberId:f.people.Other.id}),/current membership/);
  await assert.rejects(f.service.issue(f.staff,{...f.input,expiresAt:1}),/expiry/);
  await f.service.issue(f.staff,f.input);await assert.rejects(f.service.issue(f.staff,{...f.input,memberId:f.people.Owner.id}),/reference conflict/);
  f.revokeStaff();await assert.rejects(f.service.issue(f.staff,{...f.input,requestId:randomUUID()}),/staff overwrite/);
 }finally{f.db.close();}
});
