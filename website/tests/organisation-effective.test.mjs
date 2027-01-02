import {createOrganisationManagement} from '../node/organisation-management.mjs';
import test from 'node:test';import assert from 'node:assert/strict';
import {effectiveOrganisationAccess} from '../node/organisation-effective.mjs';
const registry={'web.posts.view':'read','web.posts.manage':'write','web.bank.staff.manage':'bank','web.payroll.manage':'payroll','web.luckperms.edit':'native'};
const position=(role,scope='news_media',type='branch')=>({id:role,scope_type:type,scope_key:scope,role_key:role,status:'active',starts_at:10,ends_at:null});
const policy=(role,nodes,scope='news_media',type='branch')=>({scope_type:type,scope_key:scope,role_key:role,permissions_json:JSON.stringify(nodes),version:2});
const run=(assignments,policies,principalKind=null)=>effectiveOrganisationAccess({assignments,policies,registry,principalKind,now:100});
test('Lead inherits only its own branch officer policy; multiple assignments union explicit grants',()=>{
 const result=run([position('branch_lead')],[policy('officer',['web.posts.view']),policy('branch_lead',['web.posts.manage']),policy('officer',['web.bank.staff.manage'],'engineering')]);
 assert.deepEqual(result.nodes,['web.posts.manage','web.posts.view']);assert.equal(result.sources.length,2);assert.equal(result.permissionsChanged,false);
});
test('Expired, revoked, future and invalid assignments cannot contribute',()=>{
 const result=run([{...position('officer'),ends_at:100},{...position('officer'),status:'revoked'},{...position('officer'),starts_at:101},position('officer','invented')],[policy('officer',['web.posts.manage'])]);assert.deepEqual(result.nodes,[]);
});
test('Stored unsafe nodes are blocked even if an old policy bypassed current validation',()=>{
 const result=run([position('officer')],[policy('officer',['web.posts.view','web.bank.staff.manage','web.payroll.manage','web.luckperms.edit','*'])]);assert.deepEqual(result.nodes,['web.posts.view']);assert.equal(result.blocked.length,4);
});
test('Department heads have bank management but payroll remains executive-only',()=>{
 const head=run([position('department_head','community_operations','department')],[policy('department_head',['web.bank.staff.manage','web.payroll.manage'],'community_operations','department')]);assert.deepEqual(head.nodes,['web.bank.staff.manage']);
 const exec=run([position('executive','dunerealms','organisation')],[policy('executive',['web.bank.staff.manage','web.payroll.manage'],'dunerealms','organisation')],'executive');assert.deepEqual(exec.nodes,['web.bank.staff.manage','web.payroll.manage']);
});
test('Missing policies are explicit and corrupt stored data fails closed',()=>{
 assert.equal(run([position('officer')],[]).missingPolicies.length,1);
 assert.throws(()=>run([position('officer')],[{...policy('officer',[]),permissions_json:'bad'}]),/Invalid stored/);
});

test('Executive title alone cannot bypass the pinned Big Four payroll boundary',()=>{const result=run([position('executive','dunerealms','organisation')],[policy('executive',['web.payroll.manage'],'dunerealms','organisation')]);assert.deepEqual(result.nodes,[]);assert.equal(result.blocked.length,1);});

test('Effective access endpoint requires policy-view authority and returns a non-mutating target preview',async()=>{
 const actor={id:'11111111-1111-4111-8111-111111111111'},target='22222222-2222-4222-8222-222222222222';const queries=[];
 const tx={first:async(sql,args)=>{queries.push([sql,args]);return sql.includes('site_accounts')?actor:{principal_kind:'executive'};},query:async(sql,args)=>{queries.push([sql,args]);if(sql.startsWith('SELECT id,scope_type'))return [position('officer')];if(sql.includes('org_role_policies'))return [policy('officer',['web.posts.view'])];return [];}};
 const db={transaction:fn=>fn(tx)};const endpoint=new Request('https://cp.dunerealms.com/api/admin/organisation/effective?userId='+target);
 const denied=createOrganisationManagement(db,{authenticate:async()=>actor,authorize:async()=>false});assert.equal((await denied(endpoint)).status,403);assert.equal(queries.length,0);
 const api=createOrganisationManagement(db,{authenticate:async()=>actor,authorize:async(_db,_user,node)=>node==='web.ranks.manage',clock:()=>100});const response=await api(endpoint);assert.equal(response.status,200);const data=await response.json();assert.deepEqual(data.nodes,['web.posts.view']);assert.equal(data.permissionsChanged,false);assert(queries.every(([sql])=>sql.startsWith('SELECT')));assert(queries.some(([sql,args])=>sql.startsWith('SELECT id,scope_type')&&args[0]===target));
});
