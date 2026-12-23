import {test} from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {BankFixture} from './postbank-fixture.mjs';import {createPostbankApi} from '../node/postbank-api.mjs';import {DEFAULT_PAYROLL_POLICY} from '../node/postbank-payroll-model.mjs';
function fixture(principal='owner'){
 const bank=new BankFixture(),user={id:randomUUID(),username:'QA'};
 const central={prepare(sql){return {bind(){return this;},async first(){return sql.includes('org_control_principals')?{principal_kind:principal}:null;},async all(){return {results:[]};}};},readSnapshot:async work=>work({query:async()=>[]})};
 const api=createPostbankApi(central,bank,{}, {authenticate:async()=>user,authority:async()=>({entities:[],readAdmin:true,manageAdmin:true})});
 const origin='https://cp.dunerealms.com',send=(body,from=origin)=>api(new Request(origin+'/api/bank/admin/payroll',body?{method:'POST',headers:{origin:from,'Content-Type':'application/json'},body:JSON.stringify(body)}:{}));
 return {bank,send};
}
test('general bank management cannot read or edit private P&O payroll',async()=>{
 const f=fixture('department_head');try{assert.equal((await f.send()).status,403);assert.equal((await f.send({confirmed:true})).status,403);}finally{f.bank.close();}
});
test('Big Four payroll edits enforce origin, policy version and idempotency',async()=>{
 const f=fixture();try{
  const initial=await (await f.send()).json();assert.equal(initial.policy.value.enabled,false);
  const payload={requestId:randomUUID(),version:0,value:{...DEFAULT_PAYROLL_POLICY,enabled:true},reason:'P&O rollout policy test',confirmed:true};
  assert.equal((await f.send(payload,'https://evil.invalid')).status,403);
  assert.equal((await f.send(payload)).status,200);assert.equal((await f.send(payload)).status,200);
  assert.equal((await f.send({...payload,requestId:randomUUID()})).status,409);
  assert.equal((await f.bank.first("SELECT COUNT(*) n FROM pb_audit WHERE action='financial_policy_changed'")).n,1);
  assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_orders')).n,0);
 }finally{f.bank.close();}
});
