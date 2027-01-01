import test from 'node:test';
import assert from 'node:assert/strict';
import {BankFixture} from './postbank-fixture.mjs';
import {provisionRihlaBacking,rihlaEnvironment,RIHLA_BACKING_KEY} from '../node/rihla-configuration.mjs';

async function fixture(){const db=new BankFixture();await db.query("INSERT INTO pb_accounts(system_key,type_code,display_name,balance_minor,state,created_at) VALUES('sys_tax_treasury','979','Tax',12345,'active',0)");return db;}
test('plan has no writes; setup creates only zero-balance custody and replay preserves subsequent funds',async()=>{
 const db=await fixture();try{
  const before=await db.query('SELECT * FROM pb_accounts');
  assert.equal((await provisionRihlaBacking(db)).wouldCreate,true);
  assert.deepEqual(await db.query('SELECT * FROM pb_accounts'),before);
  const first=await provisionRihlaBacking(db,{apply:true});assert.equal(first.created,true);
  const row=await db.first('SELECT * FROM pb_accounts WHERE system_key=?',[RIHLA_BACKING_KEY]);
  assert.equal(row.type_code,'999');assert.equal(row.balance_minor,0);assert.equal(row.reserved_minor,0);assert.equal(row.client_number,null);assert.equal(row.package_id,null);
  // Simulate later real custody; rerunning setup must never reset its funds.
  await db.query('UPDATE pb_accounts SET balance_minor=2000,reserved_minor=500 WHERE id=?',[row.id]);
  assert.equal((await provisionRihlaBacking(db,{apply:true})).created,false);
  assert.equal((await db.first('SELECT balance_minor FROM pb_accounts WHERE id=?',[row.id])).balance_minor,2000);
  assert.equal((await db.first('SELECT COUNT(*) n FROM pb_audit')).n,1);
  assert.equal((await db.first('SELECT COUNT(*) n FROM pb_orders')).n,0);
  assert.equal((await db.first('SELECT COUNT(*) n FROM pb_entries')).n,0);
  assert.deepEqual((await db.query("SELECT * FROM pb_accounts WHERE system_key='sys_tax_treasury'")),before);
 }finally{db.close()}
});
test('configuration refuses incompatible custody and missing treasury without repairing balances or status',async()=>{
 const db=await fixture();try{
  await provisionRihlaBacking(db,{apply:true});
  await db.query("UPDATE pb_accounts SET type_code='979' WHERE system_key=?",[RIHLA_BACKING_KEY]);
  await assert.rejects(provisionRihlaBacking(db,{apply:true}),/reconciliation/);
  await db.query("DELETE FROM pb_accounts WHERE system_key='sys_tax_treasury'");
  await assert.rejects(provisionRihlaBacking(db,{apply:true}),/treasury/);
 }finally{db.close()}
});
test('audit failure rolls back custody creation',async()=>{
 const db=await fixture();try{
  const original=db.transaction.bind(db);db.transaction=work=>original(tx=>work({...tx,query(sql,args){if(sql.startsWith('INSERT INTO pb_audit'))throw Error('audit unavailable');return tx.query(sql,args)}}));
  await assert.rejects(provisionRihlaBacking(db,{apply:true}),/audit unavailable/);
  assert.equal(await db.first('SELECT * FROM pb_accounts WHERE system_key=?',[RIHLA_BACKING_KEY]),null);
 }finally{db.close()}
});
test('environment update changes only three activation settings and is idempotent',()=>{
 const input='# Private configuration\nGAME_LINK_SECRET=preserve-this-exact-value\nRIHLA_CASH_ENABLED=false\nPOSTBANK_ENABLED=true\n';
 const result=rihlaEnvironment(input);
 assert.ok(result.includes('GAME_LINK_SECRET=preserve-this-exact-value\n'));
 assert.ok(result.includes('POSTBANK_ENABLED=true\n'));
 assert.ok(result.includes('RIHLA_POSTBANK_ENABLED=true\n'));
 assert.ok(result.includes('RIHLA_CASH_ENABLED=true\n'));
 assert.ok(result.includes('RIHLA_POSTBANK_BACKING_SYSTEM_KEY=sys_rihla_cash\n'));
 assert.equal(rihlaEnvironment(result),result);
 assert.throws(()=>rihlaEnvironment('RIHLA_CASH_ENABLED=false\nRIHLA_CASH_ENABLED=true\n'),/Duplicate/);
});
