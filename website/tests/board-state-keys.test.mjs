import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {companyFixture} from './company-deed-fixture.mjs';
import {initializeBoardStates,createBoardStateKeys,boardPublicationRecords} from '../node/board-state-keys.mjs';
import {STAFF_OFFICE_ACCOUNT_ID} from '../node/organisation-keys.mjs';
import {createIntegrationSSO} from '../node/integration-sso.mjs';
async function fixture({time=10000}={}){
 const f=await companyFixture();await initializeBoardStates(f.db);const id=randomUUID(),publisher={};let now=time;
 const desired={organisation:{kind:'company',id,name:'Test company',lifecycle:'active'},source:{kind:'company-deed',id,version:1,ownerId:f.people.Owner.id,refs:{charterKeyId:null}},template:{id:'private-organisation',version:1},policy:{members:[{id:f.people.Owner.id,role:'owner'}],managers:[f.people.Owner.id]}};
 const service=createBoardStateKeys(f.db,f.keys,{clock:()=>now,resolveSource:async()=>structuredClone(desired),authorizePublisher:async actor=>actor===publisher});
 return {...f,id,desired,publisher,service,advance:()=>now+=300001};
}
const mapping={forumId:51,memberGroupId:71,leaderGroupId:72};
test('one BRD key tracks source changes and roster-only changes with its own revision, never rewriting the original deed',async()=>{
 const f=await fixture();try{
  const first=await f.service.refresh('company',f.id);assert.equal(first.revision,1);assert.equal(first.state,'pending');
  assert.equal((await f.service.refresh('company',f.id)).revision,1);
  f.desired.policy.members.push({id:f.people.Member.id,role:'member'});
  const roster=await f.service.refresh('company',f.id);assert.equal(roster.keyId,first.keyId);assert.equal(roster.revision,2);assert.equal(roster.desired.source.version,1);
  f.desired.organisation.name='Renamed company';f.desired.source.version=2;const rename=await f.service.refresh('company',f.id);assert.equal(rename.revision,3);
  const keys=(await f.keys.list(STAFF_OFFICE_ACCOUNT_ID)).filter(k=>k.keyType==='board-state');assert.equal(keys.length,1);assert.match(keys[0].code,/^BRD-/);
  await assert.rejects(f.keys.consume({accountId:STAFF_OFFICE_ACCOUNT_ID,keyType:'board-state',code:keys[0].code,targetId:f.id,requestId:randomUUID(),apply:async()=>{throw Error('must not run');}}),/cannot be redeemed/);
  assert.equal((await f.db.first('SELECT COUNT(*) n FROM site_company_deeds')).n,0);
 }finally{f.db.close();}
});
test('concurrent refreshes coalesce, stale acknowledgements retain newer work and native mappings cannot be replaced',async()=>{
 const f=await fixture();try{
  const [a,b]=await Promise.all([f.service.refresh('company',f.id),f.service.refresh('company',f.id)]);assert.equal(a.keyId,b.keyId);
  const [old]=await f.service.claimBatch(f.publisher);f.desired.source.version++;f.desired.organisation.name='New name';await f.service.refresh('company',f.id);
  assert.deepEqual(await f.service.acknowledge(f.publisher,{...old,native:mapping}),{accepted:false,stale:true});
  const [latest]=await f.service.claimBatch(f.publisher);assert.equal(latest.revision,2);assert.equal((await f.service.acknowledge(f.publisher,{...latest,native:mapping})).accepted,true);
  f.desired.organisation.lifecycle='archived';await f.service.refresh('company',f.id);const [archive]=await f.service.claimBatch(f.publisher);
  await assert.rejects(f.service.acknowledge(f.publisher,{...archive,native:{...mapping,forumId:999}}),/mapping must be preserved/);
  assert.equal((await f.service.acknowledge(f.publisher,{...archive,native:mapping})).accepted,true);assert.deepEqual((await f.service.read('company',f.id)).native,mapping);
 }finally{f.db.close();}
});
test('native outage preserves the desired key and retries only after backoff; unknown publishers and altered source data fail closed',async()=>{
 const f=await fixture();try{
  const original=await f.service.refresh('company',f.id);await assert.rejects(f.service.claimBatch({}),/Registered board publisher/);
  const [job]=await f.service.claimBatch(f.publisher);await f.service.retry(f.publisher,job);assert.deepEqual(await f.service.claimBatch(f.publisher),[]);
  f.advance();const [retry]=await f.service.claimBatch(f.publisher);assert.equal(retry.keyId,original.keyId);assert.equal(retry.fingerprint,original.fingerprint);
  f.desired.policy.managers.push(f.people.Other.id);await assert.rejects(f.service.refresh('company',f.id),/current roster/);
  await f.db.query("UPDATE jarvis_board_states SET fingerprint='tampered' WHERE key_id=?",[original.keyId]);await assert.rejects(f.service.read('company',f.id),/data changed/);
 }finally{f.db.close();}
});
test('the native bridge reads the leased key dossier and cannot accept caller-supplied state or stale references',async()=>{
 const f=await fixture();try{
  await f.service.refresh('company',f.id);const [job]=await f.service.claimBatch(f.publisher),ref={keyId:job.keyId,revision:job.revision,fingerprint:job.fingerprint,leaseToken:job.leaseToken};
  const result=await boardPublicationRecords(f.db,[ref],{clock:()=>10000});assert.equal(result.records.length,1);assert.equal(JSON.parse(result.records[0].desiredJson).organisation.id,f.id);
  await assert.rejects(boardPublicationRecords(f.db,[{...ref,desiredJson:'forged'}]),/bounded leased/);
  assert.equal((await boardPublicationRecords(f.db,[{...ref,leaseToken:randomUUID()}],{clock:()=>10000})).rejected[0].state,'stale');
  f.desired.organisation.name='Changed';await f.service.refresh('company',f.id);assert.equal((await boardPublicationRecords(f.db,[ref],{clock:()=>10000})).rejected[0].state,'stale');
 }finally{f.db.close();}
});
test('board publication verification requires the existing native integration secret and never accepts source overrides',async()=>{
 const f=await fixture({time:Date.now()});try{
  await f.service.refresh('company',f.id);const [job]=await f.service.claimBatch(f.publisher),secret='s'.repeat(64),handler=createIntegrationSSO(f.db,{SYSTEM_BOARDS_ENABLED:'1',INTEGRATION_SSO_SECRET:secret});
  const ref={keyId:job.keyId,revision:job.revision,fingerprint:job.fingerprint,leaseToken:job.leaseToken};
  const call=(body,token=secret,query='')=>handler(new Request('http://127.0.0.1/internal/integrations/board-keys'+query,{method:'POST',headers:{authorization:'Bearer '+token,'content-type':'application/json'},body:JSON.stringify(body)}));
  assert.equal((await call({records:[ref]},'wrong')).status,401);
  const response=await call({records:[ref]});assert.equal(response.status,200);assert.equal((await response.json()).records[0].keyId,job.keyId);
  assert.equal((await call({records:[ref],actorId:f.people.Owner.id})).status,400);assert.equal((await call({records:[{...ref,desiredJson:'forged'}]})).status,400);assert.equal((await call({records:[ref]},secret,'?override=1')).status,400);
 }finally{f.db.close();}
});
