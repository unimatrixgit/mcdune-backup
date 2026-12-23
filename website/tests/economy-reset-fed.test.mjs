import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {companyFixture} from './company-deed-fixture.mjs';
import {BankFixture} from './postbank-fixture.mjs';
import {GENERATOR_SCHEMA} from '../node/jarvis-master-generator.mjs';
import {ECONOMY_OPERATION_SCHEMA,createEconomyOperations} from '../node/economy-operations.mjs';
import {createEconomyReset} from '../node/economy-reset.mjs';
import {createFederalReserve,readFederalReserve} from '../node/federal-reserve.mjs';
import {STAFF_OFFICE_ACCOUNT_ID} from '../node/organisation-keys.mjs';
const start=Date.UTC(2026,10,24,12);
async function rig(){
 const f=await companyFixture(),bank=new BankFixture();await f.db.query(GENERATOR_SCHEMA);await bank.query(ECONOMY_OPERATION_SCHEMA.replace(' ENGINE=InnoDB DEFAULT CHARSET=utf8mb4',''));let now=start;
 for(const [key,amount]of [['sys_bank_capital_issuer',-1600],['sys_payroll_po',-300],['sys_tax_treasury',900],[null,1000]])await bank.query("INSERT INTO pb_accounts(system_key,type_code,display_name,balance_minor,created_at) VALUES(?,'979','Account',?,?)",[key,amount,now]);
 const user=await bank.first('SELECT * FROM pb_accounts WHERE system_key IS NULL'),po=await bank.first("SELECT * FROM pb_accounts WHERE system_key='sys_payroll_po'");
 const operate=createEconomyOperations(f.db,bank,f.keys,{authorize:async()=>{},clock:()=>now}),reset=createEconomyReset(operate,{actorId:f.people.Owner.id}),observations=[];
 const federal=createFederalReserve(bank,operate,{actorId:STAFF_OFFICE_ACCOUNT_ID,clock:()=>now,recordSnapshot:async o=>{if(!observations.some(x=>x.id===o.id))observations.push(o);}});
 async function mint(amount,mode='spice'){
  const id=randomUUID(),u=await bank.first('SELECT balance_minor FROM pb_accounts WHERE id=?',[user.id]),p=await bank.first('SELECT balance_minor FROM pb_accounts WHERE id=?',[po.id]);
  await bank.query('UPDATE pb_accounts SET balance_minor=? WHERE id=?',[String(BigInt(u.balance_minor)+BigInt(amount)),user.id]);await bank.query('UPDATE pb_accounts SET balance_minor=? WHERE id=?',[String(BigInt(p.balance_minor)-BigInt(amount)),po.id]);
  await bank.query("INSERT INTO pb_orders(id,actor_id,source_id,target_id,fingerprint,amount_minor,memo,mode,state,created_at,posted_at) VALUES(?,?,?,?,?,?,'Funding',?,'posted',?,?)",[id,f.people.Owner.id,po.id,user.id,'x'.repeat(64),amount,mode,now,now]);
 }
 return {...f,bank,user,po,reset,operate,federal,observations,mint,time:n=>now=n,close:()=>{bank.close();f.db.close();}};
}
test('all accounts including both issuers reach zero by balanced postings; replay preserves later earnings',async()=>{
 const f=await rig();try{
  const ids=(await f.bank.query('SELECT id FROM pb_accounts ORDER BY id')).map(a=>a.id),r=await f.reset();assert.equal(r.allBalancesZero,true);assert.equal(r.accounts,4);assert.equal(r.payrollExecuted,false);
  assert.equal((await f.bank.first('SELECT SUM(amount_minor) n FROM pb_entries')).n,0);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_accounts WHERE balance_minor<>0')).n,0);assert.deepEqual((await f.bank.query('SELECT id FROM pb_accounts ORDER BY id')).map(a=>a.id),ids);
  await f.mint(200);const count=(await f.bank.first('SELECT COUNT(*) n FROM pb_entries')).n;assert.equal((await f.reset()).replayed,true);assert.equal((await f.bank.first('SELECT balance_minor FROM pb_accounts WHERE id=?',[f.user.id])).balance_minor,200);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_entries')).n,count);
  assert.equal((await f.db.first("SELECT COUNT(*) n FROM organisation_keys WHERE key_type='economy-operation'")).n,1);
 }finally{f.close();}
});
test('a bank failure rolls back every reset leg and retries the consumed instruction exactly once',async()=>{
 const f=await rig();try{
  const before=await f.bank.query('SELECT id,balance_minor FROM pb_accounts ORDER BY id');f.bank.sqlite.exec("CREATE TRIGGER fail_reset BEFORE INSERT ON pb_entries BEGIN SELECT RAISE(ABORT,'ledger unavailable'); END");
  await assert.rejects(f.reset(),/ledger unavailable/);assert.deepEqual(await f.bank.query('SELECT id,balance_minor FROM pb_accounts ORDER BY id'),before);assert.equal((await f.db.first('SELECT state FROM jarvis_generated_instructions')).state,'queued');
  f.bank.sqlite.exec('DROP TRIGGER fail_reset');await f.reset();assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_economy_operations')).n,1);assert.equal((await f.db.first('SELECT state FROM jarvis_generated_instructions')).state,'applied');
 }finally{f.close();}
});
test('lost central acknowledgement recovers the bank receipt without resetting new money',async()=>{
 const f=await rig();try{const original=f.db.query.bind(f.db);let fail=true;f.db.query=async(sql,args)=>{if(fail&&sql.includes("SET state='applied',manifest_json=")){fail=false;throw Error('Lost acknowledgement');}return original(sql,args);};
  await assert.rejects(f.reset(),/Lost acknowledgement/);await f.mint(50);await f.reset();assert.equal((await f.bank.first('SELECT balance_minor FROM pb_accounts WHERE id=?',[f.user.id])).balance_minor,50);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_economy_operations')).n,1);
 }finally{f.close();}
});
test('reserved funds and an unbalanced ledger are rejected without wiping accounts',async()=>{
 const f=await rig();try{await f.bank.query('UPDATE pb_accounts SET reserved_minor=10 WHERE id=?',[f.user.id]);await assert.rejects(f.reset(),/reservations/);await f.bank.query('UPDATE pb_accounts SET reserved_minor=0,balance_minor=1001 WHERE id=?',[f.user.id]);await assert.rejects(f.reset(),/not balanced/);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_entries')).n,0);}finally{f.close();}
});
test('Fed waits for real completed post-reset payroll; baseline is positive and daily repricing is bounded and once-only',async()=>{
 const f=await rig();try{
  await f.reset();assert.equal((await f.federal.run()).state,'awaiting-payroll');assert.equal((await readFederalReserve(f.bank)).referenceMinor,null);assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_economy_operations')).n,1);
  f.time(start+1000);await f.mint(1000,'payroll');await f.bank.query("INSERT INTO pb_payroll_runs VALUES('2026-11',1,0,'completed',?)",[start+1000]);await f.federal.run();const base=await readFederalReserve(f.bank);assert.equal(base.referenceMinor,1000);assert.equal(base.prices['spice.guild'],1995);assert.equal(f.observations.length,1);
  await f.mint(15000);f.time(start+86400000);await f.federal.run();const next=await readFederalReserve(f.bank);assert.equal(next.indexMicros,2000000);assert.equal(next.prices['spice.guild'],2094);const rates=JSON.parse((await f.bank.first("SELECT policy_json FROM pb_financial_policies WHERE policy_key='bank_rates'")).policy_json);assert.equal(rates.creditAnnualBps.personal_loan,864);assert.equal(rates.creditAnnualBps.grant_start,0);assert.equal(f.observations.length,2);
  assert.equal((await f.federal.run()).unchanged,true);assert.equal(f.observations.length,2);assert.equal((await f.bank.first("SELECT COUNT(*) n FROM pb_orders WHERE mode='payroll'")).n,1,'Fed did not issue any payroll');
 }finally{f.close();}
});
test('economic keys cannot be issued to players or with arbitrary operation scopes',async()=>{const f=await rig();try{await assert.rejects(f.keys.issue({accountId:f.people.Owner.id,keyType:'economy-operation',scopeId:'arbitrary',authorize:async()=>{}}),/scoped system/);}finally{f.close();}});
