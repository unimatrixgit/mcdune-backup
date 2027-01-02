import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {BankFixture} from './postbank-fixture.mjs';import {PostbankService} from '../node/postbank-service.mjs';import {PostbankCredit} from '../node/postbank-credit.mjs';import {PostbankCreditSupport} from '../node/postbank-credit-support.mjs';import {BANK_VERSION} from '../node/postbank-catalogue.mjs';import {CREDIT_VERSION} from '../node/postbank-credit-model.mjs';
async function fixture(){
 const db=new BankFixture(),user={id:randomUUID(),username:'Applicant'},entity={id:randomUUID(),kind:'person',key:user.id,name:'Applicant'};
 const authority=async()=>({entities:[{...entity,canActivate:true,canPay:true,canView:true}]});
 await new PostbankService(db,authority).activate(user,{entityId:entity.id,packageKey:'pb_flow',termsVersion:BANK_VERSION,accepted:true,requestId:randomUUID()});
 const account=await db.first("SELECT id FROM pb_accounts WHERE type_code='102'");
 const input={requestId:randomUUID(),accountId:String(account.id),productKey:'personal_loan',amount:'1000.00',months:12,motivation:'Working supplies and a repayment plan',accepted:true,termsVersion:CREDIT_VERSION};
 const central={prepare(){return{bind(){return this;},async first(){return{username:user.username};}};}};
 return{db,user,input,central,credit:new PostbankCredit(db,authority)};
}
test('New applications use their bank identity as Codex dossiers and create no Support job',async()=>{
 const f=await fixture();try{await f.credit.apply(f.user,f.input);await f.credit.apply(f.user,f.input);assert.equal((await f.db.first('SELECT COUNT(*) n FROM pb_credit_support_jobs')).n,0);}finally{f.db.close();}
 const g=await fixture();try{await g.credit.apply(g.user,{...g.input,productKey:'grant_start',amount:undefined,months:undefined,monthly:'250.00'});assert.equal((await g.db.first('SELECT COUNT(*) n FROM pb_credit_support_jobs')).n,0);}finally{g.db.close();}
});
test('Retained historical Support jobs can still be reconciled explicitly without altering bank decisions',async()=>{
 const f=await fixture();let unavailable=true,now=1000000;const seen=[];
 try{await f.credit.apply(f.user,f.input);await f.db.query('INSERT INTO pb_credit_support_jobs(loan_id) VALUES(?)',[f.input.requestId]);const worker=new PostbankCreditSupport(f.db,f.central,{clock:()=>now,createTicket:async payload=>{seen.push(payload);if(unavailable)throw Error('Outage');return{ok:true,ticketId:123,ticketNumber:'BANK-123'};}});
 assert.equal((await worker.process()).failed,1);assert.equal((await f.db.first('SELECT state FROM pb_credit_loans')).state,'submitted');assert.equal((await f.db.first('SELECT lease_until FROM pb_credit_support_jobs')).lease_until,0);
 unavailable=false;now+=61000;assert.equal((await worker.process()).linked,1);const job=await f.db.first('SELECT * FROM pb_credit_support_jobs');assert.equal(job.ticket_id,123);assert.equal(job.state,'linked');assert.equal(seen[0].applicationId,seen[1].applicationId);assert.equal(seen[1].userId,f.user.id);
 await f.db.query("UPDATE pb_credit_loans SET state='declined'");now+=61000;await worker.process();assert.equal((await f.db.first('SELECT state FROM pb_credit_support_jobs')).state,'closed');assert.equal(seen.at(-1).state,'declined');assert.equal((await f.db.first('SELECT COUNT(*) n FROM pb_orders')).n,0);
 }finally{f.db.close();}
});
test('Audit failure rolls back the loan and its review job together',async()=>{
 const f=await fixture();try{f.db.sqlite.exec("CREATE TRIGGER fail_loan_audit BEFORE INSERT ON pb_audit BEGIN SELECT RAISE(ABORT,'audit fault'); END;");await assert.rejects(f.credit.apply(f.user,f.input),/audit fault/);assert.equal((await f.db.first('SELECT COUNT(*) n FROM pb_credit_support_jobs')).n,0);assert.equal((await f.db.first('SELECT COUNT(*) n FROM pb_credit_loans')).n,0);}finally{f.db.close();}
});

import {defaultBankRates} from '../node/postbank-financial-policy.mjs';
test('published rates invalidate stale quotes and leave existing loan contracts unchanged',async()=>{const f=await fixture();try{const value=defaultBankRates();value.creditAnnualBps.personal_loan=1000;await f.db.query('INSERT INTO pb_financial_policies VALUES(?,?,1,?,1)',['bank_rates',JSON.stringify(value),f.user.id]);const details={accountId:f.input.accountId,productKey:f.input.productKey,amount:f.input.amount,months:f.input.months},quote=(await f.credit.simulate(f.user,details)).quote;assert.equal(quote.annualRate,'10.00');await assert.rejects(f.credit.apply(f.user,f.input),e=>e.status===409);await f.credit.apply(f.user,{...f.input,termsVersion:quote.termsVersion});value.creditAnnualBps.personal_loan=1100;await f.db.query('UPDATE pb_financial_policies SET policy_json=?,version=2 WHERE policy_key=?',[JSON.stringify(value),'bank_rates']);assert.equal((await f.credit.simulate(f.user,details)).quote.annualRate,'11.00');assert.equal((await f.db.first('SELECT annual_bps FROM pb_credit_loans')).annual_bps,1000);}finally{f.db.close();}});
