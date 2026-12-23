import {test} from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {BankFixture} from './postbank-fixture.mjs';
import {PostbankPayrollCycle} from '../node/postbank-payroll-cycle.mjs';
import {PostbankPayroll} from '../node/postbank-payroll.mjs';
import {createPostbankApi} from '../node/postbank-api.mjs';
import {DEFAULT_PAYROLL_POLICY} from '../node/postbank-payroll-model.mjs';

async function fixture(){
 const bank=new BankFixture(),user={id:randomUUID(),username:'Payroll QA'},person={id:randomUUID(),username:'Officer QA',role:'user',minecraft_uuid:randomUUID(),scope_type:'branch',scope_key:'customer_support',role_key:'officer',game_link_exempt:0};
 const state={principal:'owner',user,people:[person],now:Date.parse('2026-11-15T12:00:00Z')};
 const central={prepare(sql){return {bind(){return this;},async first(){return sql.includes('org_control_principals')?{principal_kind:state.principal}:null;},async all(){return {results:[]};}};},readSnapshot:async fn=>fn({query:async()=>state.people})};
 const deps={clock:()=>state.now,authenticate:async()=>state.user,authority:async()=>({entities:[],readAdmin:true,manageAdmin:true})};
 await bank.query('INSERT INTO pb_financial_policies(policy_key,policy_json,version,updated_by,updated_at) VALUES(?,?,1,?,0)',['payroll',JSON.stringify({...DEFAULT_PAYROLL_POLICY,enabled:true}),user.id]);
 for(const key of ['sys_payroll_po','sys_tax_treasury'])await bank.query("INSERT INTO pb_accounts(system_key,type_code,display_name,balance_minor,reserved_minor,state,created_at) VALUES(?,'979',?,0,0,'active',0)",[key,key]);
 const cycle=new PostbankPayrollCycle(central,bank,deps),payroll=new PostbankPayroll(central,bank,deps),api=createPostbankApi(central,bank,{},deps);
 const payload=async()=>{const preview=await cycle.preview();return {requestId:randomUUID(),period:preview.period,previewKey:preview.previewKey,reason:'Confirmed manual monthly wages',confirmed:true};};
 const send=(body,{method='POST',origin='https://cp.dunerealms.com',type='application/json',query=''}={})=>api(new Request('https://cp.dunerealms.com/api/bank/admin/payroll/run'+query,{method,headers:{origin,'Content-Type':type},...(['GET','HEAD'].includes(method)?{}:{body:typeof body==='string'?body:JSON.stringify(body)})}));
 return {bank,user,state,cycle,payroll,payload,send};
}

test('manual current-month cycle previews exact amounts and posts through the existing issuer before payday',async()=>{
 const f=await fixture();try{
  const preview=await f.cycle.preview();assert.equal(preview.pendingCount,1);assert.equal(preview.netMinor,'280000');assert.equal(preview.employerCostMinor,'582344');assert.equal(preview.issuerBalanceMinor,'0');
  assert.equal((await f.payroll.process()).notDue,true);
  const input=await f.payload(),result=await f.cycle.run(f.user,input);assert.equal(result.paid,1);assert.equal(result.period,'2026-11');
  const audit=await f.bank.first('SELECT actor_id,action,details FROM pb_audit WHERE id=?',[input.requestId]),details=JSON.parse(audit.details);
  assert.equal(audit.actor_id,f.user.id);assert.equal(audit.action,'payroll_cycle_run');assert.equal(details.reason,input.reason);assert.equal(details.state,'completed');assert.equal(details.result.paid,1);
  assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_orders')).n,2);
  assert.equal((await f.bank.first('SELECT SUM(amount_minor) n FROM pb_entries')).n,0);
  assert.equal((await f.cycle.preview()).canRun,false);
 }finally{f.bank.close();}
});

test('duplicate requests replay the recorded result; a reused reference with changed intent conflicts',async()=>{
 const f=await fixture();try{const input=await f.payload();await f.cycle.run(f.user,input);assert.equal((await f.cycle.run(f.user,input)).replayed,true);await assert.rejects(f.cycle.run(f.user,{...input,reason:'Different instruction'}),e=>e.status===409);assert.equal((await f.bank.first("SELECT COUNT(*) n FROM pb_audit WHERE action='payroll_cycle_run'")).n,1);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_orders')).n,2);}finally{f.bank.close();}
});

test('concurrent manual submissions cannot duplicate a salary and record intent before issuing it',async()=>{
 const f=await fixture();try{
  const input=await f.payload(),original=f.cycle.payroll.pay.bind(f.cycle.payroll);f.cycle.payroll.pay=async(...args)=>{assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_audit WHERE id=?',[input.requestId])).n,1);return original(...args);};
  const results=await Promise.all([f.cycle.run(f.user,input),f.cycle.run(f.user,input)]);assert(results.some(r=>r.replayed));assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_orders')).n,2);
  assert.equal((await f.payroll.process({rollout:true})).paid,0);
 }finally{f.bank.close();}
});

test('a scheduler racing the manual cycle still pays each frozen recipient once',async()=>{
 const f=await fixture();try{const input=await f.payload();await Promise.allSettled([f.cycle.run(f.user,input),f.payroll.process({rollout:true})]);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_orders')).n,2);assert.equal((await f.bank.first("SELECT COUNT(*) n FROM pb_payroll_items WHERE state='paid'")).n,1);}finally{f.bank.close();}
});

test('stale amounts, recipients and calendar periods require a new confirmation',async()=>{
 const f=await fixture();try{
  const input=await f.payload();f.state.people=[];await assert.rejects(f.cycle.run(f.user,input),e=>e.status===409);f.state.people=[{id:randomUUID(),username:'New staff',role:'user',minecraft_uuid:randomUUID(),scope_type:'branch',scope_key:'customer_support',role_key:'officer'}];
  const next=await f.payload();await f.bank.query("UPDATE pb_financial_policies SET version=2 WHERE policy_key='payroll'");await assert.rejects(f.cycle.run(f.user,next),e=>e.status===409);
  const month=await f.payload();f.state.now=Date.parse('2026-12-01T12:00:00Z');await assert.rejects(f.cycle.run(f.user,month),e=>e.status===409);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_orders')).n,0);
 }finally{f.bank.close();}
});

test('authorization and confirmation are checked again before payments',async()=>{
 const f=await fixture();try{
  const input=await f.payload();await assert.rejects(f.cycle.run(f.user,{...input,confirmed:false}),e=>e.status===400);
  await assert.rejects(f.cycle.run(f.user,input,{revalidate:async()=>({id:randomUUID()})}),e=>e.status===403);
  f.state.principal='department_head';await assert.rejects(f.cycle.run(f.user,input),e=>e.status===403);f.state.principal='owner';
  let checks=0;await assert.rejects(f.cycle.run(f.user,input,{revalidate:async()=>{if(++checks===2)f.state.principal='department_head';return f.user;}}),e=>e.status===403);
  const audit=await f.bank.first('SELECT details FROM pb_audit WHERE id=?',[input.requestId]);assert.equal(JSON.parse(audit.details).state,'failed');assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_orders')).n,0);
 }finally{f.bank.close();}
});

test('failed payroll items can resume with a fresh confirmation without repaying successful items',async()=>{
 const f=await fixture();try{
  await f.bank.query("UPDATE pb_accounts SET state='blocked' WHERE system_key='sys_tax_treasury'");assert.equal((await f.cycle.run(f.user,await f.payload())).failed,1);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_orders')).n,0);
  await f.bank.query("UPDATE pb_accounts SET state='active' WHERE system_key='sys_tax_treasury'");assert.equal((await f.cycle.run(f.user,await f.payload())).paid,1);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_orders')).n,2);
 }finally{f.bank.close();}
});

test('run endpoint enforces method, origin, JSON, size, strict fields and fresh authority',async()=>{
 const f=await fixture();try{
  const input=await f.payload();assert.equal((await f.send(input,{method:'GET'})).status,405);assert.equal((await f.send(input,{origin:'https://evil.invalid'})).status,403);assert.equal((await f.send(input,{type:'text/plain'})).status,415);assert.equal((await f.send('x'.repeat(4001))).status,413);assert.equal((await f.send('{')).status,400);assert.equal((await f.send({...input,rollout:true})).status,400);assert.equal((await f.send(input,{query:'?period=2027-01'})).status,400);
  f.state.principal='department_head';assert.equal((await f.send(input)).status,403);f.state.principal='owner';assert.equal((await f.send(input)).status,200);assert.equal((await f.send(input)).status,200);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_orders')).n,2);
 }finally{f.bank.close();}
});

test('disabled and empty wage cycles cannot be forced manually',async()=>{
 const f=await fixture();try{
  f.state.people=[];await assert.rejects(f.cycle.run(f.user,await f.payload()),e=>e.status===409);
  await f.bank.query("UPDATE pb_financial_policies SET policy_json=? WHERE policy_key='payroll'",[JSON.stringify(DEFAULT_PAYROLL_POLICY)]);await assert.rejects(f.cycle.run(f.user,await f.payload()),e=>e.status===409);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_orders')).n,0);
 }finally{f.bank.close();}
});

test('an audit write failure stops the cycle before any salary or monthly freeze',async()=>{
 const f=await fixture();try{
  f.bank.sqlite.exec("CREATE TRIGGER fail_cycle_audit BEFORE INSERT ON pb_audit WHEN NEW.action='payroll_cycle_run' BEGIN SELECT RAISE(ABORT,'audit unavailable'); END;");
  await assert.rejects(f.cycle.run(f.user,await f.payload()),/audit unavailable/);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_orders')).n,0);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_payroll_runs')).n,0);
 }finally{f.bank.close();}
});

test('payment authorization is checked inside the salary transaction after its item lock',async()=>{
 const f=await fixture();try{
  const original=f.cycle.payroll.pay.bind(f.cycle.payroll);f.cycle.payroll.pay=async(...args)=>{f.state.principal='department_head';return original(...args);};
  const result=await f.cycle.run(f.user,await f.payload());assert.equal(result.paid,0);assert.equal(result.failed,1);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_orders')).n,0);assert.equal((await f.bank.first("SELECT COUNT(*) n FROM pb_payroll_items WHERE state='pending'")).n,1);
 }finally{f.bank.close();}
});

test('additional full cycles pay again with independent receipts while monthly payroll stays frozen',async()=>{
 const f=await fixture();try{
  await f.cycle.run(f.user,await f.payload());
  for(let i=0;i<2;i++){
   const preview=await f.cycle.previewAdditional();assert.equal(preview.canRun,true);assert.equal(preview.pendingCount,1);
   const input={mode:'additional',requestId:randomUUID(),period:preview.period,previewKey:preview.previewKey,reason:'Authorised additional full wages',confirmed:true};
   const result=await f.cycle.run(f.user,input);assert.equal(result.additional,true);assert.equal(result.paid,1);assert.equal((await f.cycle.run(f.user,input)).replayed,true);
  }
  assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_payroll_runs')).n,1);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_payroll_additional_runs')).n,2);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_orders')).n,6);
  assert.equal((await f.bank.first('SELECT SUM(amount_minor) n FROM pb_entries')).n,0);assert.equal((await f.cycle.preview()).canRun,false);assert.equal((await f.payroll.process({rollout:true})).paid,0);
  const overview=await f.payroll.overview();assert.equal(overview.records.filter(r=>r.additional).length,2);
 }finally{f.bank.close();}
});

test('concurrent additional confirmations from one preview create only one extra cycle',async()=>{
 const f=await fixture();try{const preview=await f.cycle.previewAdditional(),input={mode:'additional',requestId:randomUUID(),period:preview.period,previewKey:preview.previewKey,reason:'Concurrent additional wage test',confirmed:true};const results=await Promise.allSettled([f.cycle.run(f.user,input),f.cycle.run(f.user,{...input,requestId:randomUUID()})]);assert.equal(results.filter(r=>r.status==='fulfilled').length,1);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_payroll_additional_runs')).n,1);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_orders')).n,2);}finally{f.bank.close();}
});

test('partial additional cycle resumes its unpaid recipients without creating another full payment',async()=>{
 const f=await fixture();try{
  const second={...f.state.people[0],id:randomUUID(),username:'Second officer',minecraft_uuid:randomUUID()};f.state.people.push(second);
  const original=f.cycle.payroll.pay.bind(f.cycle.payroll);f.cycle.payroll.pay=async(period,actor,options)=>{if(actor===second.id)throw Error('Temporary payment failure');return original(period,actor,options);};
  const payload=async()=>{const p=await f.cycle.previewAdditional();return{mode:'additional',requestId:randomUUID(),period:p.period,previewKey:p.previewKey,reason:'Retry additional wage cycle',confirmed:true};};
  const first=await f.cycle.run(f.user,await payload());assert.equal(first.paid,1);assert.equal(first.failed,1);assert.equal((await f.cycle.previewAdditional()).pendingCount,1);f.cycle.payroll.pay=original;
  const retry=await f.cycle.run(f.user,await payload());assert.equal(retry.cycleId,first.cycleId);assert.equal(retry.paid,1);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_orders')).n,4);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_payroll_additional_runs')).n,1);
 }finally{f.bank.close();}
});

test('additional cycles reject stale policy previews and preserve intent audit before any payment',async()=>{
 const f=await fixture();try{
  const p=await f.cycle.previewAdditional(),input={mode:'additional',requestId:randomUUID(),period:p.period,previewKey:p.previewKey,reason:'Additional payroll validation',confirmed:true};
  await f.bank.query("UPDATE pb_financial_policies SET version=2 WHERE policy_key='payroll'");await assert.rejects(f.cycle.run(f.user,input),e=>e.status===409);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_payroll_additional_runs')).n,0);
  const current=await f.cycle.previewAdditional();input.previewKey=current.previewKey;const original=f.cycle.payroll.pay.bind(f.cycle.payroll);f.cycle.payroll.pay=async(...args)=>{const audit=await f.bank.first('SELECT action,details FROM pb_audit WHERE id=?',[input.requestId]);assert.equal(audit.action,'payroll_additional_cycle_run');assert.equal(JSON.parse(audit.details).state,'started');return original(...args);};await f.cycle.run(f.user,input);
  f.state.principal='department_head';await assert.rejects(f.cycle.run(f.user,{...input,requestId:randomUUID()}),e=>e.status===403);
 }finally{f.bank.close();}
});
