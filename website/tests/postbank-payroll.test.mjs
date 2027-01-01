import {test} from 'node:test';import assert from 'node:assert/strict';
import {payrollRecipients,payrollCalendar,PostbankPayroll} from '../node/postbank-payroll.mjs';
import {BankFixture} from './postbank-fixture.mjs';
import {DEFAULT_PAYROLL_POLICY} from '../node/postbank-payroll-model.mjs';
const officer=(id,uuid)=>({id,username:id,role:'user',minecraft_uuid:uuid,scope_type:'branch',scope_key:'customer_support',role_key:'officer',game_link_exempt:0});
test('department count never stacks wages and the highest valid rank wins',()=>{
 const rows=[officer('one','abc'),{...officer('one','abc'),scope_type:'department',scope_key:'community_operations',role_key:'department_head'},officer('two','def')];
 const recipients=payrollRecipients(rows);assert.equal(recipients.length,2);assert.equal(recipients[0].role_key,'department_head');
});
test('official, exempt, unlinked and invalid appointments cannot receive payroll',()=>{
 const rows=[{...officer('official','a'),role:'official_account'},{...officer('dev','b'),game_link_exempt:1},{...officer('unlinked',''),minecraft_uuid:null},{...officer('invalid','c'),scope_key:'nonexistent'}];
 assert.deepEqual(payrollRecipients(rows),[]);
});
test('duplicate linked game identities receive only one highest-rank salary',()=>{
 const rows=[officer('one','ABC'),{...officer('two','abc'),scope_type:'department',scope_key:'community_operations',role_key:'department_head'}];
 assert.deepEqual(payrollRecipients(rows).map(p=>p.id),['two']);
});
test('payroll period follows Brussels calendar across UTC month boundaries',()=>{
 assert.deepEqual(payrollCalendar(Date.parse('2026-11-30T23:30:00Z')),{period:'2026-12',day:1});
});
async function payrollFixture(balance=10000000){
 const bank=new BankFixture(),person=officer('f3ffda37-01e4-41ea-b89d-fbeda82e453e','abc');
 const central={readSnapshot:async work=>work({query:async()=>[person]})};
 await bank.query('INSERT INTO pb_financial_policies(policy_key,policy_json,version,updated_by,updated_at) VALUES(?,?,1,?,0)',['payroll',JSON.stringify({...DEFAULT_PAYROLL_POLICY,enabled:true}),person.id]);
 for(const [key,amount] of [['sys_web_treasury',balance],['sys_payroll_po',0],['sys_tax_treasury',0]])await bank.query("INSERT INTO pb_accounts(system_key,type_code,display_name,balance_minor,reserved_minor,state,created_at) VALUES(?,'979',?,?,0,'active',0)",[key,key,amount]);
 return {bank,service:new PostbankPayroll(central,bank,{clock:()=>Date.parse('2026-11-15T12:00:00Z')})};
}
test('rollout creates basic personal account, pays once, and conserves all bank funds',async()=>{
 const {bank,service}=await payrollFixture();try{
  assert.equal((await service.process()).notDue,true);
  const results=await Promise.all([service.process({rollout:true}),service.process({rollout:true})]);
  assert.equal(results.reduce((n,r)=>n+r.paid,0),1);
  assert.equal((await bank.first("SELECT COUNT(*) n FROM pb_accounts WHERE type_code='108'")).n,1);
  assert.equal((await bank.first("SELECT balance_minor FROM pb_accounts WHERE type_code='108'")).balance_minor,280000);
  assert.equal((await bank.first('SELECT SUM(balance_minor) n FROM pb_accounts')).n,10000000);
  assert.equal((await bank.first("SELECT balance_minor FROM pb_accounts WHERE system_key='sys_payroll_po'")).balance_minor,-582344);
  assert.equal((await bank.first("SELECT balance_minor FROM pb_accounts WHERE system_key='sys_web_treasury'")).balance_minor,10000000);
  assert.equal((await bank.first('SELECT COUNT(*) n FROM pb_orders')).n,2);
  assert.equal((await service.process({rollout:true})).paid,0);
 }finally{bank.close();}
});
test('an inactive destination rolls back account creation and every payment leg',async()=>{
 const {bank,service}=await payrollFixture(100);try{
  await bank.query("UPDATE pb_accounts SET state='blocked' WHERE system_key='sys_tax_treasury'");
  assert.equal((await service.process({rollout:true})).failed,1);
  assert.equal((await bank.first("SELECT COUNT(*) n FROM pb_accounts WHERE type_code='108'")).n,0);
  assert.equal((await bank.first('SELECT COUNT(*) n FROM pb_orders')).n,0);
  assert.equal((await bank.first('SELECT SUM(balance_minor) n FROM pb_accounts')).n,100);
 }finally{bank.close();}
});

test('payroll issuer pays with zero bank treasury funds and never debits that treasury',async()=>{
 const {bank,service}=await payrollFixture(0);try{assert.equal((await service.process({rollout:true})).paid,1);assert.equal((await bank.first("SELECT balance_minor FROM pb_accounts WHERE system_key='sys_web_treasury'")).balance_minor,0);assert.equal((await bank.first("SELECT balance_minor FROM pb_accounts WHERE system_key='sys_payroll_po'")).balance_minor,-582344);}finally{bank.close();}
});
test('historical payroll funding correction restores only funding legs once and preserves salary records',async()=>{
 const {bank}=await payrollFixture(100);const {correctPayrollTreasuryFunding,postPayrollIssue}=await import('../node/postbank-payroll-issuer.mjs');const {randomUUID}=await import('node:crypto');try{
  const treasury=await bank.first("SELECT * FROM pb_accounts WHERE system_key='sys_web_treasury'"),issuer=await bank.first("SELECT * FROM pb_accounts WHERE system_key='sys_payroll_po'");
  for(const amount of [200,300])await bank.query("INSERT INTO pb_orders(id,actor_id,source_id,target_id,fingerprint,amount_minor,memo,mode,state,created_at) VALUES(?,?,?,?,?,?,?,'payroll','posted',0)",[randomUUID(),'test-actor',treasury.id,issuer.id,randomUUID(),amount,'P&O 2026-11 · employer funding']);
  const before=await bank.query('SELECT id,state,amount_minor FROM pb_orders ORDER BY id');
  const preview=await correctPayrollTreasuryFunding(bank,{period:'2026-11',actorId:'test-actor'});assert.equal(preview.amountMinor,'500');assert.equal((await bank.first('SELECT COUNT(*) n FROM pb_orders')).n,2);
  const result=await Promise.all([correctPayrollTreasuryFunding(bank,{period:'2026-11',actorId:'test-actor',apply:true}),correctPayrollTreasuryFunding(bank,{period:'2026-11',actorId:'test-actor',apply:true})]);assert.equal(result.filter(r=>r.applied).length,1);assert.equal(result.filter(r=>r.replayed).length,1);
  assert.equal((await bank.first('SELECT balance_minor FROM pb_accounts WHERE id=?',[treasury.id])).balance_minor,600);assert.equal((await bank.first('SELECT balance_minor FROM pb_accounts WHERE id=?',[issuer.id])).balance_minor,-500);assert.equal((await bank.first('SELECT COUNT(*) n FROM pb_entries')).n,2);assert.equal((await bank.first('SELECT SUM(amount_minor) n FROM pb_entries')).n,0);
  for(const order of before)assert.deepEqual(await bank.first('SELECT id,state,amount_minor FROM pb_orders WHERE id=?',[order.id]),order);
  await assert.rejects(postPayrollIssue(bank,{id:randomUUID(),amount_minor:1},treasury,issuer),/Invalid P&O/);
 }finally{bank.close();}
});
