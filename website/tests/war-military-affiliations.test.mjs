import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {companyFixture} from './company-deed-fixture.mjs';
import {GENERATOR_SCHEMA} from '../node/jarvis-master-generator.mjs';
import {planMilitaryAffiliations,createMilitaryAffiliations} from '../node/war-military-affiliations.mjs';
import {entityParent,setEntityParent} from '../node/entity-relations.mjs';
function state(kind='company'){
 const owner=randomUUID(),child={id:randomUUID(),ownerUuid:owner,lifecycle:'active',parent:null};
 return {clans:kind==='clan'?[child]:[],companies:kind==='company'?[child]:[],offices:[{id:randomUUID(),officeKey:'emperor',lifecycle:'active',source:{keyId:randomUUID(),termId:randomUUID()},members:[{uuid:owner,binding:'appointment:'+randomUUID()}]}],review:[]};
}
test('POL appointments attach only an owned mother, retain its clients and require an unambiguous office',()=>{
 const s=state('clan'),child=s.clans[0];s.clans.push({...child,id:randomUUID(),parent:{kind:'clan',id:child.id}});const before=structuredClone(s),planned=planMilitaryAffiliations(s);assert.equal(planned.plans.length,1);assert.equal(planned.plans[0].childId,child.id);assert.deepEqual(s,before);
 s.offices.push({...s.offices[0],officeKey:'atreides'});assert.equal(planMilitaryAffiliations(s).plans.length,0);assert.deepEqual(planMilitaryAffiliations(s).reviewOwners,[child.ownerUuid]);
 s.offices.pop();child.parent={kind:'clan',id:randomUUID(),origin:'conquest'};assert.equal(planMilitaryAffiliations(s).plans.length,0,'A previous mother/conquest is not overwritten');
});
async function rig(){
 const f=await companyFixture();await f.db.query(GENERATOR_SCHEMA);f.db.sqlite.exec('CREATE TABLE account_audit(id TEXT PRIMARY KEY,actor_id TEXT,action TEXT,details TEXT,created_at INTEGER)');
 const id=await f.create(),s=state();s.companies[0].id=id;
 let current=true;const runtime=createMilitaryAffiliations(f.db,f.keys,{readAssignments:async()=>planMilitaryAffiliations(s),lockAuthority:async()=>{if(!current)throw Error('Source term changed before the write lock');}});
 return {...f,state:s,id,runtime,sourceCurrent:value=>current=value};
}
test('a changed source under the write lock cannot issue or apply a military instruction',async()=>{
 const f=await rig();try{f.sourceCurrent(false);assert.equal((await f.runtime.drain()).failed,1);assert.equal(await entityParent(f.db,'company',f.id),null);assert.equal((await f.db.first("SELECT COUNT(*) n FROM jarvis_generated_instructions WHERE action_id='war.military-affiliation'")).n,0);f.sourceCurrent(true);assert.equal((await f.runtime.drain()).applied,1);}finally{f.db.close();}
});
test('one scoped system key installs an office supermother; expiry uses a second key and retains owner',async()=>{
 const f=await rig();try{
  const original=await f.db.first('SELECT owner_account_id FROM site_company_deeds WHERE company_id=?',[f.id]);
  assert.equal((await f.runtime.drain()).applied,1);const parent=await entityParent(f.db,'company',f.id);assert.equal(parent.parent_kind,'politics');assert.equal(parent.parent_id,'emperor');
  assert.equal((await f.runtime.drain()).applied,0);assert.equal((await f.db.first("SELECT COUNT(*) n FROM jarvis_generated_instructions WHERE action_id='war.military-affiliation'")).n,1);
  f.state.offices[0].members=[];assert.equal((await f.runtime.drain()).applied,1);assert.equal(await entityParent(f.db,'company',f.id),null);assert.deepEqual(await f.db.first('SELECT owner_account_id FROM site_company_deeds WHERE company_id=?',[f.id]),original);
  assert.equal((await f.db.first("SELECT COUNT(*) n FROM jarvis_generated_instructions WHERE action_id='war.military-affiliation' AND state='applied'")).n,2);
 }finally{f.db.close();}
});
test('failed audit rolls back attachment and consumption; retry uses the same issued key',async()=>{
 const f=await rig();try{
  f.db.sqlite.exec("CREATE TRIGGER fail_military BEFORE INSERT ON account_audit BEGIN SELECT RAISE(ABORT,'audit failure'); END");
  assert.equal((await f.runtime.drain()).failed,1);assert.equal(await entityParent(f.db,'company',f.id),null);const key=await f.db.first("SELECT id,used_at FROM organisation_keys WHERE scope_id LIKE 'military-attach:%'");assert.equal(key.used_at,null);
  f.db.sqlite.exec('DROP TRIGGER fail_military');assert.equal((await f.runtime.drain()).applied,1);assert.equal((await entityParent(f.db,'company',f.id)).key_id,key.id);assert.equal((await f.db.first("SELECT COUNT(*) n FROM organisation_keys WHERE scope_id LIKE 'military-attach:%'")).n,1);
 }finally{f.db.close();}
});
test('expiry never undoes a newer conquest and ambiguous POL data retains the old affiliation for review',async()=>{
 const f=await rig();try{
  await f.runtime.drain();const initial=await entityParent(f.db,'company',f.id);
  f.state.offices[0].militaryReview=true;assert.equal((await f.runtime.drain()).applied,0);assert.deepEqual(await entityParent(f.db,'company',f.id),initial);f.state.offices[0].militaryReview=false;
  await f.db.transaction(tx=>setEntityParent(tx,{childKind:'company',childId:f.id,parentKind:'politics',parentId:'atreides',origin:'conquest',keyId:randomUUID(),requestId:randomUUID(),actorId:f.people.Owner.id}));const conquest=await entityParent(f.db,'company',f.id);
  f.state.offices[0].members=[];await f.runtime.drain();assert.deepEqual(await entityParent(f.db,'company',f.id),conquest);assert.equal((await f.db.first('SELECT state FROM jarvis_war_affiliations')).state,'superseded');
 }finally{f.db.close();}
});
