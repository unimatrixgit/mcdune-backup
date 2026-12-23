import test from 'node:test';import assert from 'node:assert/strict';
import {createLifeStatus} from '../node/life-status.mjs';
const actor='11111111-1111-4111-8111-111111111111',target='22222222-2222-4222-8222-222222222222',origin='https://cp.dunerealms.com';
function fixture(kind='owner'){
 let state={life:null,memorial:null,audits:[],identity:{id:target,username:'citizen',display_name:'Citizen'}};let auditFails=false;
 const db={transaction:async work=>{const draft=structuredClone(state);const tx={
  first:async sql=>sql.includes('org_control_principals')?{principal_kind:kind}:sql.includes('SELECT id FROM site_accounts')?{id:actor}:sql.includes('SELECT a.id')?draft.identity:sql.includes('site_life_status')?draft.life:sql.includes('site_memorials')?draft.memorial:null,
  query:async(sql,args)=>{if(sql.startsWith('INSERT INTO site_memorials'))draft.memorial={slug:args[0]};else if(sql.startsWith('INSERT INTO site_life_status'))draft.life={status:args[1],version:args[2]};else if(sql.startsWith('INSERT INTO account_audit')){if(auditFails)throw Error('Audit unavailable');draft.audits.push(args);}}
 };const result=await work(tx);state=draft;return result;}};
 const handle=createLifeStatus(db,{origin,authenticate:async()=>({id:actor}),authorize:async()=>true});
 const send=(body,from=origin)=>handle(new Request(origin+'/api/admin/life-status',{method:'POST',headers:{origin:from,'Content-Type':'application/json'},body:JSON.stringify({userId:target,status:'deceased',confirm:'citizen',reason:'Verified community notification',version:0,...body})}));
 return{send,get:()=>handle(new Request(origin+'/api/admin/life-status?userId='+target)),state:()=>state,failAudit:()=>{auditFails=true;}};
}
test('Only pinned control principals may record death; branch authority and cross-origin requests cannot',async()=>{
 const f=fixture('branch_lead');assert.equal((await f.send({})).status,403);assert.equal((await f.get()).status,200);assert.deepEqual(await(await f.get()).json(),{canEdit:false});assert.equal(f.state().life,null);
 assert.equal((await fixture().send({},'https://evil.invalid')).status,403);
});
test('Explicit confirmation creates one memorial and audited marker; retry cannot create another page',async()=>{
 const f=fixture();assert.equal((await f.send({confirm:'someone_else'})).status,400);
 const response=await f.send({});assert.equal(response.status,200);assert((await response.json()).memorial.startsWith('/memorial/citizen-'));
 const first=structuredClone(f.state());assert.equal(first.audits.length,1);assert.equal((await f.send({})).status,200);assert.deepEqual(f.state(),first);
 const correction=await f.send({status:'living',version:1});assert.equal(correction.status,200);assert.equal(f.state().life.status,'living');assert.deepEqual(f.state().memorial,first.memorial);
});
test('Stale conflicting changes and audit failure cannot leave a partial status or memorial',async()=>{
 const f=fixture();await f.send({});assert.equal((await f.send({status:'living',version:0})).status,409);assert.equal(f.state().life.status,'deceased');
 const broken=fixture();broken.failAudit();await assert.rejects(broken.send({}),/Audit unavailable/);assert.equal(broken.state().life,null);assert.equal(broken.state().memorial,null);
});
