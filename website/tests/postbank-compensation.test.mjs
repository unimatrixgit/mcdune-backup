import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {BankFixture} from './postbank-fixture.mjs';import {PostbankService} from '../node/postbank-service.mjs';import {PostbankPayments} from '../node/postbank-payments.mjs';import {PostbankCompensation} from '../node/postbank-compensation.mjs';import {PostbankStandingInstructions,setupCompensationReserve} from '../node/postbank-standing-instructions.mjs';import {BANK_VERSION,bankNumber} from '../node/postbank-catalogue.mjs';
async function fixture(){const db=new BankFixture(),users=[0,1,2,3].map(()=>({id:randomUUID(),username:'Fixture'})),entities=users.slice(0,2).map(u=>({id:randomUUID(),kind:'person',key:u.id,name:'Fixture'}));let revoked=false,now=Date.parse('2026-11-15T10:00Z');
 const authority=async u=>({entities:entities.map(e=>({...e,canView:e.key===u.id,canActivate:e.key===u.id,canPay:e.key===u.id})),readAdmin:[users[2].id,users[3].id].includes(u.id),manageAdmin:u.id===users[3].id,manageClients:u.id===users[2].id&&!revoked});
 const service=new PostbankService(db,authority);for(const e of entities)await service.activate(users.find(u=>u.id===e.key),{entityId:e.id,packageKey:'pb_flow',termsVersion:BANK_VERSION,accepted:true,requestId:randomUUID()});
 const accounts=await db.query("SELECT a.*,c.entity_id FROM pb_accounts a JOIN pb_clients c ON c.client_number=a.client_number WHERE type_code='102' ORDER BY a.id"),source=accounts[0],target=accounts[1];await db.query('UPDATE pb_accounts SET balance_minor=100000 WHERE id=?',[source.id]);
 const treasury=await db.query("INSERT INTO pb_accounts(system_key,type_code,display_name,balance_minor,state,created_at) VALUES('sys_web_treasury','979','Web bank',10000000,'active',1)");await db.query('UPDATE pb_accounts SET account_number=? WHERE id=?',[bankNumber('979',treasury.insertId),treasury.insertId]);
 await setupCompensationReserve(db,{actorId:users[3].id,apply:true,clock:()=>now});const standing=new PostbankStandingInstructions(db,authority,{clock:()=>now});await standing.process();
 const payments=new PostbankPayments(db,authority,{clock:()=>now,resolveUser:async id=>users.find(u=>u.id===id)}),order=randomUUID();await payments.transfer(users[0],{requestId:order,sourceAccount:String(source.id),targetNumber:target.account_number,amount:'100.00',reference:'Original fixture',mode:'standard',confirmed:true});await payments.processQueue();
 const compensation=new PostbankCompensation(db,authority,{clock:()=>now}),input=()=>({requestId:randomUUID(),paymentId:order,amount:'40.00',reason:'Service disruption correction',confirmed:true});
 return {db,users,source,target,treasury,order,compensation,standing,input,revoke:()=>{revoked=true;},nextMonth:()=>{now=Date.parse('2026-12-01T10:00Z');}};
}
test('posted compensation recovers available beneficiary funds once, caps total and preserves original order',async()=>{const f=await fixture();try{
 const total=(await f.db.first('SELECT SUM(balance_minor) n FROM pb_accounts')).n,input=f.input();await assert.rejects(f.compensation.pay(f.users[0],input),e=>e.status===403);
 assert.equal((await f.compensation.pay(f.users[2],input)).funding,'recovery');assert.equal((await f.compensation.pay(f.users[2],input)).replayed,true);
 assert.equal((await f.db.first('SELECT SUM(balance_minor) n FROM pb_accounts')).n,total);assert.equal((await f.db.first('SELECT state FROM pb_orders WHERE id=?',[f.order])).state,'posted');
 await assert.rejects(f.compensation.pay(f.users[2],{...f.input(),amount:'61.00'}),e=>e.status===409);assert.equal((await f.db.first('SELECT COUNT(*) n FROM pb_service_compensations')).n,1);
 const legs=await f.db.first('SELECT SUM(amount_minor) n FROM pb_entries WHERE order_id=?',[input.requestId]);assert.equal(legs.n,0);
}finally{f.db.close();}});
test('unavailable recipient funds use only the shared reserve; holds and exhaustion are respected',async()=>{const f=await fixture();try{
 await f.db.query('UPDATE pb_accounts SET reserved_minor=10000 WHERE id=?',[f.target.id]);const reserve=await f.db.first("SELECT * FROM pb_accounts WHERE system_key='sys_service_compensation'");
 assert.equal((await f.compensation.pay(f.users[2],f.input())).funding,'reserve');assert.equal((await f.db.first('SELECT reserved_minor FROM pb_accounts WHERE id=?',[f.target.id])).reserved_minor,10000);
 assert.equal((await f.db.first('SELECT balance_minor FROM pb_accounts WHERE id=?',[reserve.id])).balance_minor,Number(reserve.balance_minor)-4000);
 await f.db.query('UPDATE pb_accounts SET reserved_minor=balance_minor WHERE id=?',[reserve.id]);await assert.rejects(f.compensation.pay(f.users[2],f.input()),e=>e.status===409);
}finally{f.db.close();}});
test('revoked officer rights or audit failure roll back the compensation in full',async()=>{for(const fail of ['rights','audit']){const f=await fixture();try{
 const before=(await f.db.first('SELECT balance_minor FROM pb_accounts WHERE id=?',[f.source.id])).balance_minor;
 if(fail==='audit')f.db.sqlite.exec("CREATE TRIGGER fail_comp_audit BEFORE INSERT ON pb_audit WHEN NEW.action='service_compensation' BEGIN SELECT RAISE(ABORT,'injected'); END;");
 await assert.rejects(f.compensation.pay(f.users[2],f.input(),{revalidate:async()=>{if(fail==='rights')f.revoke();return f.users[2];}}));assert.equal((await f.db.first('SELECT balance_minor FROM pb_accounts WHERE id=?',[f.source.id])).balance_minor,before);assert.equal((await f.db.first('SELECT COUNT(*) n FROM pb_service_compensations')).n,0);
}finally{f.db.close();}}});
test('monthly standing funding rolls over, runs once per period and edits affect the next unpaid period',async()=>{const f=await fixture();try{
 const reserve=await f.db.first("SELECT * FROM pb_accounts WHERE system_key='sys_service_compensation'");assert.equal(reserve.balance_minor,2500000);assert.equal((await f.standing.process()).funded,0);
 await assert.rejects(f.standing.save(f.users[2],{}),e=>e.status===403);
 const input={requestId:randomUUID(),amount:'30000.00',enabled:true,version:1,reason:'Increase monthly service reserve',confirmed:true};await f.standing.save(f.users[3],input);assert.equal((await f.standing.save(f.users[3],input)).replayed,true);assert.equal((await f.standing.process()).funded,0);
 f.nextMonth();assert.equal((await f.standing.process()).funded,1);assert.equal((await f.db.first('SELECT balance_minor FROM pb_accounts WHERE id=?',[reserve.id])).balance_minor,5500000);assert.equal((await f.standing.process()).funded,0);
}finally{f.db.close();}});

