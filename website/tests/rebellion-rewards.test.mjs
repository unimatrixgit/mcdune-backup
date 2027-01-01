import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {fixture} from './rebellion-fixture.mjs';import {BankFixture} from './postbank-fixture.mjs';
import {PostbankService} from '../node/postbank-service.mjs';import {PostbankPayments} from '../node/postbank-payments.mjs';import {BANK_VERSION} from '../node/postbank-catalogue.mjs';import {createRebellionRewards} from '../node/rebellion-rewards.mjs';
import {OFFICIAL_ACCOUNT} from '../node/official-account.mjs';
import {createQuestTreasuryPayments} from '../node/quest-treasury-payments.mjs';
async function setup(){
 const f=await fixture(),bank=new BankFixture(),fund=f.people.Other,entities=[{id:randomUUID(),kind:'person',key:fund.id,name:'Quest fund'},{id:randomUUID(),kind:'clan',key:f.attacker,name:'Winning clan'}];let allowed=true;
 const authority=async user=>({entities:entities.map(e=>({...e,canView:true,canActivate:true,canPay:allowed&&user.id===fund.id&&e.key===fund.id})),readAdmin:false,manageAdmin:false});
 const service=new PostbankService(bank,authority);for(const entity of entities)await service.activate(fund,{entityId:entity.id,packageKey:entity.kind==='clan'?'pb_connect':'pb_flow',termsVersion:BANK_VERSION,accepted:true,requestId:randomUUID()});
 const accounts=await bank.query("SELECT a.*,c.entity_id FROM pb_accounts a JOIN pb_clients c ON c.client_number=a.client_number WHERE a.type_code IN ('102','105')"),source=accounts.find(a=>a.entity_id===entities[0].id),target=accounts.find(a=>a.entity_id===entities[1].id);
 await bank.query('UPDATE pb_accounts SET balance_minor=18000000 WHERE id=?',[source.id]);
 const payments=new PostbankPayments(bank,authority,{clock:f.now,resolveUser:async id=>Object.values(f.people).find(p=>p.id===id)});
 const worker=createRebellionRewards(f.db,bank,{sourceAccount:source.id,sourceOwnerId:fund.id,authority,payments});
 const quest=await f.service.declare(f.winner,f.input),evidence=await f.capture(quest);await f.service.applyCapture(f.producer,evidence);
 return {...f,bank,worker,payments,source,target,quest,revoke:()=>allowed=false,close:()=>{f.db.close();bank.close();}};
}
test('verified rebellion reward reserves existing funds, posts balanced bank legs once and recovers a lost job acknowledgement',async()=>{
 const f=await setup();try{
  assert.equal((await f.worker.drain()).results[0].state,'submitted');
  assert.equal((await f.bank.first('SELECT reserved_minor FROM pb_accounts WHERE id=?',[f.source.id])).reserved_minor,15000000);
  // Simulate loss of the central acknowledgement after the bank accepted it.
  await f.db.query("UPDATE jarvis_pol_quest_reward_jobs SET state='awaiting_funding' WHERE key_id=?",[f.quest.keyId]);await f.worker.drain();
  assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_orders')).n,1);
  assert.equal((await f.payments.processQueue()).posted,1);assert.equal((await f.worker.drain()).results[0].state,'paid');
  assert.deepEqual({...await f.bank.first('SELECT COUNT(*) n,SUM(amount_minor) net FROM pb_entries WHERE order_id=?',[f.quest.keyId])},{n:2,net:0});
  assert.equal((await f.bank.first('SELECT balance_minor FROM pb_accounts WHERE id=?',[f.target.id])).balance_minor,15000000);
  assert.equal((await f.worker.drain()).attempted,0);
 }finally{f.close();}
});
test('missing funding configuration or expired debit authority cannot mint a reward',async()=>{
 const f=await setup();try{
  assert.equal((await createRebellionRewards(f.db,f.bank).drain()).state,'awaiting-funding-configuration');f.revoke();
  assert.equal((await f.worker.drain()).results[0].state,'awaiting-funding-or-review');
  assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_orders')).n,0);
  assert.equal((await f.bank.first('SELECT balance_minor FROM pb_accounts WHERE id=?',[f.target.id])).balance_minor,0);
 }finally{f.close();}
});

async function treasurySetup(){
 const f=await setup();await f.db.query('INSERT INTO site_accounts(id,username,role) VALUES(?,?,?)',[OFFICIAL_ACCOUNT.id,OFFICIAL_ACCOUNT.username,'official_account']);
 const treasury=await f.bank.query("INSERT INTO pb_accounts(system_key,type_code,display_name,balance_minor,reserved_minor,state,created_at) VALUES('sys_web_treasury','979','Website treasury',18000000,1000000,'active',1)");
 return {...f,treasuryId:treasury.insertId,worker:createRebellionRewards(f.db,f.bank,{useWebsiteTreasury:true})};
}
test('funded official quest consumer posts once from existing website reserves and recovers a lost central acknowledgement',async()=>{
 const f=await treasurySetup();try{
  const before=await f.bank.first('SELECT SUM(balance_minor) total FROM pb_accounts');
  assert.equal((await f.worker.drain()).results[0].state,'paid');
  assert.equal((await f.bank.first('SELECT balance_minor FROM pb_accounts WHERE id=?',[f.source.id])).balance_minor,18000000,'personal fund untouched');
  assert.equal((await f.bank.first('SELECT reserved_minor FROM pb_accounts WHERE id=?',[f.treasuryId])).reserved_minor,1000000,'existing reservations untouched');
  await f.db.query("UPDATE jarvis_pol_quest_reward_jobs SET state='awaiting_funding' WHERE key_id=?",[f.quest.keyId]);
  await Promise.all([f.worker.drain(),f.worker.drain()]);
  assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_orders')).n,1);
  assert.deepEqual({...await f.bank.first('SELECT COUNT(*) n,SUM(amount_minor) net FROM pb_entries')},{n:2,net:0});
  assert.equal((await f.bank.first('SELECT SUM(balance_minor) total FROM pb_accounts')).total,before.total);
  const order=await f.bank.first('SELECT * FROM pb_orders');assert.equal(order.actor_id,OFFICIAL_ACCOUNT.id);assert.equal(order.mode,'system');assert.equal(order.state,'posted');
  assert.equal((await f.bank.first('SELECT balance_minor FROM pb_accounts WHERE id=?',[f.target.id])).balance_minor,15000000);
 }finally{f.close();}
});
test('treasury payout rejects unavailable funds, revoked proof, wrong service identity, recipient freeze and atomic ledger failure',async()=>{
 for(const failure of ['funds','proof','identity','recipient','ledger']){const f=await treasurySetup();try{
  if(failure==='funds')await f.bank.query('UPDATE pb_accounts SET balance_minor=15000000 WHERE id=?',[f.treasuryId]);
  if(failure==='proof')await f.db.query('UPDATE organisation_keys SET revoked_at=1 WHERE id=?',[f.quest.keyId]);
  if(failure==='identity')await f.db.query("UPDATE site_accounts SET role='player' WHERE id=?",[OFFICIAL_ACCOUNT.id]);
  if(failure==='recipient')await f.bank.query("UPDATE pb_accounts SET state='blocked' WHERE id=?",[f.target.id]);
  if(failure==='ledger')f.bank.sqlite.exec("CREATE TRIGGER fail_quest_audit BEFORE INSERT ON pb_audit BEGIN SELECT RAISE(ABORT,'injected failure'); END;");
  assert.equal((await f.worker.drain()).results[0].state,'awaiting-funding-or-review');
  assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_orders')).n,0);
  assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_entries')).n,0);
  assert.equal((await f.bank.first('SELECT balance_minor FROM pb_accounts WHERE id=?',[f.target.id])).balance_minor,0);
 }finally{f.close();}}
});
test('treasury consumer requires a private current authorizer and rejects conflicting durable payment receipts',async()=>{
 assert.throws(()=>createQuestTreasuryPayments({}),/authorizer/);
 const f=await treasurySetup();try{
  await f.worker.drain();await f.bank.query("UPDATE pb_orders SET fingerprint='tampered' WHERE id=?",[f.quest.keyId]);
  await f.db.query("UPDATE jarvis_pol_quest_reward_jobs SET state='awaiting_funding' WHERE key_id=?",[f.quest.keyId]);
  assert.equal((await f.worker.drain()).results[0].state,'awaiting-funding-or-review');assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_entries')).n,2);
 }finally{f.close();}
});
test('money cannot follow a modified key owner, key type, scope or reward beneficiary',async()=>{
 for(const column of ['account_id','key_type','scope_id']){const f=await treasurySetup();try{
  await f.db.query('UPDATE organisation_keys SET '+column+'=? WHERE id=?',[column==='account_id'?f.people.Other.id:column==='key_type'?'quest-milestone':'S01:WRONG',f.quest.keyId]);
  assert.equal((await f.worker.drain()).results[0].state,'awaiting-funding-or-review');assert.equal((await f.bank.first('SELECT COUNT(*) n FROM pb_orders')).n,0);
 }finally{f.close();}}
});
