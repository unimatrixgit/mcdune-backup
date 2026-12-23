import test from 'node:test';
import assert from 'node:assert/strict';
import {DatabaseSync} from 'node:sqlite';
import {randomUUID} from 'node:crypto';
import {provisionLobbyStartingBank,lobbyBudgetId} from '../node/lobby-starting-budget.mjs';
const actor={id:'11111111-1111-4111-a111-111111111111',uuid:'22222222-2222-4222-a222-222222222222',username:'new_player'};
function fixture(){
 const sql=new DatabaseSync(':memory:');sql.exec(`
 CREATE TABLE pb_entities(id TEXT PRIMARY KEY,kind TEXT,external_key TEXT,display_name TEXT,active INTEGER,created_at INTEGER);
 CREATE TABLE pb_clients(client_number TEXT PRIMARY KEY,entity_id TEXT UNIQUE,created_at INTEGER);
 CREATE TABLE pb_packages(id TEXT PRIMARY KEY,client_number TEXT,package_key TEXT,monthly_minor INTEGER,terms_version TEXT,accepted_by TEXT,accepted_at INTEGER,state TEXT);
 CREATE TABLE pb_accounts(id INTEGER PRIMARY KEY AUTOINCREMENT,client_number TEXT,package_id TEXT,type_code TEXT,display_name TEXT,account_number TEXT,balance_minor INTEGER DEFAULT 0,reserved_minor INTEGER DEFAULT 0,state TEXT,created_at INTEGER,system_key TEXT UNIQUE);
 CREATE TABLE pb_activations(entity_id TEXT PRIMARY KEY,package_id TEXT);
 CREATE TABLE pb_orders(id TEXT PRIMARY KEY,actor_id TEXT,source_id INTEGER,target_id INTEGER,fingerprint TEXT,amount_minor INTEGER,memo TEXT,mode TEXT,state TEXT,created_at INTEGER,posted_at INTEGER);
 CREATE TABLE pb_entries(order_id TEXT,account_id INTEGER,amount_minor INTEGER,balance_after_minor INTEGER,created_at INTEGER,UNIQUE(order_id,account_id));
 CREATE TABLE pb_audit(id TEXT PRIMARY KEY,actor_id TEXT,action TEXT,entity_id TEXT,details TEXT,created_at INTEGER);
 INSERT INTO pb_accounts(id,type_code,display_name,state,system_key) VALUES(1,'979','Capital issuer','active','sys_bank_capital_issuer');`);
 const clean=s=>s.replace(/ FOR UPDATE/g,'').replace(/ON DUPLICATE KEY UPDATE id=id/,'ON CONFLICT(id) DO NOTHING').replace(/ON DUPLICATE KEY UPDATE entity_id=entity_id/,'ON CONFLICT(entity_id) DO NOTHING');
 const tx={async first(s,v=[]){return sql.prepare(clean(s)).get(...v)||null;},async query(s,v=[]){const q=sql.prepare(clean(s));if(/^SELECT/.test(s))return q.all(...v);const r=q.run(...v);return {insertId:r.lastInsertRowid};}};
 const bank={async transaction(work){sql.exec('BEGIN');try{const r=await work(tx);sql.exec('COMMIT');return r;}catch(e){sql.exec('ROLLBACK');throw e;}}};
 return {sql,bank};
}
test('new basic account receives exactly 1000 DM with two balanced entries; rejoin/retry cannot credit it twice',async()=>{
 const f=fixture();try{
  const a=await provisionLobbyStartingBank(f.bank,actor),b=await provisionLobbyStartingBank(f.bank,actor);
  assert.equal(a.replayed,false);assert.equal(b.replayed,true);assert.equal(a.paymentId,b.paymentId);
  const p=f.sql.prepare('SELECT * FROM pb_packages').get();assert.equal(p.package_key,'pb_start');assert.equal(p.monthly_minor,0);
  const current=f.sql.prepare('SELECT * FROM pb_accounts WHERE id=?').get(a.accountId);assert.equal(current.type_code,'108');assert.equal(current.balance_minor,100000);assert.equal(current.reserved_minor,0);
  assert.equal(f.sql.prepare('SELECT balance_minor FROM pb_accounts WHERE id=1').get().balance_minor,-100000);
  assert.equal(f.sql.prepare('SELECT COUNT(*) n,SUM(amount_minor) total FROM pb_entries').get().n,2);assert.equal(f.sql.prepare('SELECT SUM(amount_minor) total FROM pb_entries').get().total,0);
  assert.equal(f.sql.prepare('SELECT COUNT(*) n FROM pb_orders').get().n,1);
 }finally{f.sql.close();}
});
test('failed ledger entry rolls back account creation and grant together; exact retry posts once',async()=>{
 const f=fixture();try{
  f.sql.exec("CREATE TRIGGER broken_credit BEFORE INSERT ON pb_entries WHEN NEW.amount_minor>0 BEGIN SELECT RAISE(ABORT,'posting unavailable');END");
  await assert.rejects(provisionLobbyStartingBank(f.bank,actor),/posting unavailable/);
  assert.equal(f.sql.prepare('SELECT COUNT(*) n FROM pb_packages').get().n,0);assert.equal(f.sql.prepare('SELECT COUNT(*) n FROM pb_orders').get().n,0);assert.equal(f.sql.prepare('SELECT balance_minor FROM pb_accounts WHERE id=1').get().balance_minor,0);
  f.sql.exec('DROP TRIGGER broken_credit');assert.equal((await provisionLobbyStartingBank(f.bank,actor)).replayed,false);
  assert.equal(f.sql.prepare('SELECT COUNT(*) n FROM pb_entries').get().n,2);
 }finally{f.sql.close();}
});
test('same Minecraft UUID cannot claim another starting budget with a different website account',async()=>{
 const f=fixture();try{
  await provisionLobbyStartingBank(f.bank,actor);
  await assert.rejects(provisionLobbyStartingBank(f.bank,{...actor,id:randomUUID()}),/original starting-budget/);
  assert.equal(f.sql.prepare('SELECT COUNT(*) n FROM pb_packages').get().n,1);assert.equal(f.sql.prepare('SELECT COUNT(*) n FROM pb_orders').get().n,1);
 }finally{f.sql.close();}
});
test('blocked current account and incomplete prior receipt fail closed without replacement or another grant',async()=>{
 const f=fixture();try{
  const a=await provisionLobbyStartingBank(f.bank,actor);f.sql.prepare("UPDATE pb_accounts SET state='blocked' WHERE id=?").run(a.accountId);
  await assert.rejects(provisionLobbyStartingBank(f.bank,actor),/needs review/);
  f.sql.prepare("UPDATE pb_accounts SET state='active' WHERE id=?").run(a.accountId);f.sql.exec('DELETE FROM pb_entries WHERE amount_minor>0');
  await assert.rejects(provisionLobbyStartingBank(f.bank,actor),/ledger requires review/);
  assert.equal(f.sql.prepare('SELECT COUNT(*) n FROM pb_orders').get().n,1);
 }finally{f.sql.close();}
});
test('payment reference is bound to the Minecraft UUID and cannot be chosen by the client',()=>{
 assert.equal(lobbyBudgetId(actor.uuid),lobbyBudgetId(actor.uuid));assert.notEqual(lobbyBudgetId(actor.uuid),lobbyBudgetId(randomUUID()));assert.throws(()=>lobbyBudgetId('arbitrary'),/verified/);
});
