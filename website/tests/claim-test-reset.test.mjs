import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {BankFixture} from './postbank-fixture.mjs';import {LocalD1} from './d1-adapter.mjs';
import {CLAIM_PRODUCT_SCHEMA} from '../node/postbank-claim-products.mjs';import {CLAIM_RESET_SCHEMA,resetOwnerTestClaims} from '../node/claim-test-reset.mjs';import {entityId} from '../node/postbank-authority.mjs';
test('owner-authorised claim reset credits original clan account once and leaves Tax unchanged',async()=>{
 const central=new LocalD1('CREATE TABLE site_accounts(id TEXT,username TEXT);CREATE TABLE site_clans(id TEXT,owner_id TEXT,tag TEXT,active INTEGER);'),bank=new BankFixture(),clanId=randomUUID(),owner=randomUUID(),entity=entityId('clan',clanId),purchase=randomUUID();
 try{
  for(const sql of [...CLAIM_PRODUCT_SCHEMA,CLAIM_RESET_SCHEMA])await bank.query(sql);
  central.sqlite.prepare('INSERT INTO site_accounts VALUES(?,?)').run(owner,'unimatrix999');central.sqlite.prepare("INSERT INTO site_clans VALUES(?,?,'UART',1)").run(clanId,owner);
  await bank.query("INSERT INTO pb_entities(id,kind,external_key,display_name,active,created_at) VALUES(?,'clan',?,'House',1,1)",[entity,clanId]);
  await bank.query("INSERT INTO pb_clients(client_number,entity_id,created_at) VALUES('200000000001',?,1)",[entity]);
  const target=await bank.query("INSERT INTO pb_accounts(client_number,type_code,display_name,balance_minor,state,created_at) VALUES('200000000001','105','Clan',6000,'active',1)");
  const tax=await bank.query("INSERT INTO pb_accounts(system_key,type_code,display_name,balance_minor,state,created_at) VALUES('sys_tax_treasury','979','Tax',4000,'active',1)");
  await bank.query("INSERT INTO pb_accounts(system_key,type_code,display_name,balance_minor,state,created_at) VALUES('sys_bank_capital_issuer','979','Reserve',0,'active',1)");
  await bank.query("INSERT INTO pb_orders(id,actor_id,source_id,target_id,fingerprint,amount_minor,memo,mode,state,created_at) VALUES(?,?,?,?,'test',4000,'Unlock','claims','posted',1)",[purchase,owner,target.insertId,tax.insertId]);
  await bank.query("INSERT INTO pb_claim_purchases VALUES(?,?,?,'test','BC_T1',2,4000,1)",[purchase,owner,entity]);await bank.query("INSERT INTO pb_claim_entitlements VALUES(?,'BC_T1',2,1)",[entity]);
  assert.equal((await resetOwnerTestClaims(central,bank)).applied,true);assert.equal((await resetOwnerTestClaims(central,bank)).applied,false);
  assert.equal((await bank.first('SELECT balance_minor FROM pb_accounts WHERE id=?',[target.insertId])).balance_minor,10000);assert.equal((await bank.first('SELECT balance_minor FROM pb_accounts WHERE id=?',[tax.insertId])).balance_minor,4000);
  assert.equal((await bank.first('SELECT tier FROM pb_claim_entitlements WHERE entity_id=?',[entity])).tier,'BC_T0');assert.equal((await bank.first('SELECT SUM(amount_minor) total FROM pb_entries')).total,0);assert.equal((await bank.first('SELECT COUNT(*) total FROM pb_claim_purchases')).total,1);
 }finally{central.close();bank.close();}
});
