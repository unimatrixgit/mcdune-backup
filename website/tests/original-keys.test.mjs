import test from 'node:test';
import assert from 'node:assert/strict';
import {DatabaseSync} from 'node:sqlite';
import {mkdtemp,rm} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {createOrganisationKeys} from '../node/organisation-keys.mjs';
import {ensureOriginalKeys,grantCurrentAccountKeys,persistentOrganisationSecret} from '../node/organisation-key-service.mjs';
import {upgradeOriginalClan} from '../node/clan-key-upgrade.mjs';
import {createClanKeyReceipts} from '../control-panel/clan-key-receipts.mjs';
const owner='11111111-1111-4111-8111-111111111111',other='22222222-2222-4222-8222-222222222222',clan='33333333-3333-4333-8333-333333333333',requestId='44444444-4444-4444-8444-444444444444';
function fixture(){
 const sql=new DatabaseSync(':memory:');
 sql.exec(`CREATE TABLE site_accounts(id TEXT PRIMARY KEY,password_hash TEXT NOT NULL DEFAULT 'hash');INSERT INTO site_accounts(id) VALUES('${owner}'),('${other}');
 CREATE TABLE organisation_keys(id TEXT PRIMARY KEY,account_id TEXT,key_type TEXT,scope_id TEXT,code_hash TEXT UNIQUE,code_sealed TEXT,created_at INT,expires_at INT,revoked_at INT,used_at INT,target_id TEXT,request_id TEXT,UNIQUE(account_id,key_type,scope_id));
 CREATE TABLE organisation_key_events(id TEXT,key_id TEXT,account_id TEXT,event_type TEXT,target_id TEXT,created_at INT);
 CREATE TABLE site_clans(id TEXT PRIMARY KEY,owner_id TEXT,version INT,active INT,updated_at INT,name TEXT,tag TEXT);INSERT INTO site_clans VALUES('${clan}','${owner}',1,1,1,'Test clan','TEST');
 CREATE TABLE site_clan_members(clan_id TEXT,user_id TEXT,minecraft_uuid TEXT,clan_role TEXT);INSERT INTO site_clan_members VALUES('${clan}','${owner}','mc','owner');
 CREATE TABLE site_game_links(user_id TEXT,minecraft_uuid TEXT);INSERT INTO site_game_links VALUES('${owner}','mc');
 CREATE TABLE site_clan_institutions(clan_id TEXT);CREATE TABLE site_clan_charters(clan_id TEXT PRIMARY KEY,original_account_id TEXT,key_id TEXT,charter_kind TEXT,created_at INT);
 CREATE TABLE account_audit(id TEXT,actor_id TEXT,action TEXT,details TEXT,created_at INT);`);
 const db={async query(statement,values=[]){try{const q=sql.prepare(statement.replace(/ FOR UPDATE/g,''));if(/^SELECT/i.test(statement))return q.all(...values);const r=q.run(...values);return {affectedRows:Number(r.changes)};}catch(error){if(/UNIQUE constraint failed/.test(error.message))error.code='ER_DUP_ENTRY';throw error;}},async first(statement,values=[]){return (await db.query(statement,values))[0]||null;},async transaction(work){sql.exec('BEGIN');try{const result=await work(db);sql.exec('COMMIT');return result;}catch(error){sql.exec('ROLLBACK');throw error;}}};
 const keys=createOrganisationKeys(db,{secret:'ab'.repeat(32)});
 db.prepare=statement=>{let values=[];return {bind(...v){values=v;return this;},async all(){return {results:await db.query(statement,values)};},async first(){return db.first(statement,values);}};};
 return {sql,db,keys,close:()=>sql.close()};
}
test('system office receipts never expose a player redemption secret',async()=>{
 const f=fixture();try{
 f.sql.exec('CREATE TABLE political_office_terms(id TEXT,user_id TEXT,faction TEXT,office TEXT,outcome TEXT,starts_at INT,expires_at INT)');
 const now=Date.now(),expiry=now+60000;await f.db.query("INSERT INTO political_office_terms VALUES(?,?, 'atreides','house_leader','winner',?,?)",[requestId,owner,now-1000,expiry]);
 const instrument=await f.keys.issue({accountId:owner,keyType:'political-clan',scopeId:requestId,expiresAt:expiry});assert(instrument.code);
 const route=createClanKeyReceipts(f.db,{keys:f.keys,authenticate:async()=>({id:owner})});
 const data=await (await route(new Request('https://cp.dunerealms.com/api/organisation-keys'))).json();
 const receipt=data.keys.find(r=>r.id===instrument.id);assert.equal(receipt.family,'system');assert.equal(receipt.playerRedeemable,false);assert.equal(receipt.code,null);
 assert(data.keys.some(r=>r.type==='clan'&&r.family==='player'&&r.code));
 }finally{f.close();}
});

test('all accounts receive exactly two lifetime grants and retries preserve the original secrets',async()=>{
 const f=fixture();try{
  assert.deepEqual(await grantCurrentAccountKeys(f.db,f.keys),{accounts:2,created:4,existing:0});
  const before=await f.keys.list(owner);assert.equal(before.length,2);assert(before.some(k=>/^CLAN-[A-F0-9]{48}$/.test(k.code)));assert(before.some(k=>/^COM-[A-F0-9]{48}$/.test(k.code)));
  assert.deepEqual(await grantCurrentAccountKeys(f.db,f.keys),{accounts:2,created:0,existing:4});assert.deepEqual(await f.keys.list(owner),before);
  assert(!f.sql.prepare('SELECT code_sealed FROM organisation_keys LIMIT 1').get().code_sealed.includes('CLAN-'));
 }finally{f.close();}
});
test('clan upgrade is atomic, account bound, audited and replay safe without granting Royal status',async()=>{
 const f=fixture();try{
  await ensureOriginalKeys(f.keys,owner);const code=(await f.keys.list(owner)).find(k=>k.keyType==='clan-founding').code;
  const body={code,clanId:clan,version:1,requestId,confirmed:true};
  await assert.rejects(upgradeOriginalClan(f.db,f.keys,{id:other},body),/unavailable/);
  assert.equal((await upgradeOriginalClan(f.db,f.keys,{id:owner},body)).replayed,false);
  assert.equal((await upgradeOriginalClan(f.db,f.keys,{id:owner},body)).replayed,true);
  assert.equal(f.sql.prepare('SELECT charter_kind FROM site_clan_charters').get().charter_kind,'original');assert.equal(f.sql.prepare('SELECT COUNT(*) n FROM account_audit').get().n,1);
  await ensureOriginalKeys(f.keys,owner);const used=(await f.keys.list(owner)).find(k=>k.keyType==='clan-founding');assert.equal(used.status,'used');assert.equal(used.code,null);
 }finally{f.close();}
});
test('failed charter audit rolls back both the upgrade and the used-key state',async()=>{
 const f=fixture();try{
  await ensureOriginalKeys(f.keys,owner);const code=(await f.keys.list(owner)).find(k=>k.keyType==='clan-founding').code;
  f.sql.exec("CREATE TRIGGER fail_audit BEFORE INSERT ON account_audit BEGIN SELECT RAISE(ABORT,'audit unavailable');END;");
  await assert.rejects(upgradeOriginalClan(f.db,f.keys,{id:owner},{code,clanId:clan,version:1,requestId,confirmed:true}),/audit unavailable/);
  assert.equal(f.sql.prepare('SELECT COUNT(*) n FROM site_clan_charters').get().n,0);assert.equal((await f.keys.list(owner)).find(k=>k.keyType==='clan-founding').status,'available');
 }finally{f.close();}
});
test('private register exposes only the signed-in account codes and POST rejects account overrides and foreign origins',async()=>{
 const f=fixture();try{
  await grantCurrentAccountKeys(f.db,f.keys);
  const api=createClanKeyReceipts(f.db,{keys:f.keys,authenticate:async()=>({id:owner}),access:async()=>({nodes:['web.menu.game']})});
  const response=await api(new Request('https://cp.dunerealms.com/api/organisation-keys'));const data=await response.json();
  assert.equal(data.keys.length,2);assert(data.keys.every(k=>k.status==='Available'));assert(data.keys.some(k=>k.type==='company'&&k.code.startsWith('COM-')));assert.match(response.headers.get('Cache-Control'),/no-store/);
  const post=body=>api(new Request('https://cp.dunerealms.com/api/organisation-keys',{method:'POST',headers:{Origin:'https://cp.dunerealms.com','Content-Type':'application/json'},body:JSON.stringify(body)}));
  assert.equal((await post({accountId:other})).status,400);assert.equal((await api(new Request('https://cp.dunerealms.com/api/organisation-keys',{method:'POST',headers:{Origin:'https://evil.invalid'}}))).status,403);
  const code=data.keys.find(k=>k.type==='clan').code;
  assert.equal((await post({code,clanId:clan,version:1,requestId,confirmed:true})).status,200);
  const used=(await (await api(new Request('https://cp.dunerealms.com/api/organisation-keys'))).json()).keys.find(k=>k.type==='clan');assert.equal(used.status,'Applied');assert.equal(used.code,null);
 }finally{f.close();}
});
test('concurrent service starts share one private persistent encryption key',{skip:process.platform==='win32'},async()=>{
 const dir=await mkdtemp(join(tmpdir(),'dune-keys-'));try{const path=join(dir,'keys');const secrets=await Promise.all(Array.from({length:8},()=>persistentOrganisationSecret({path})));assert.equal(new Set(secrets).size,1);assert.equal(await persistentOrganisationSecret({path}),secrets[0]);}finally{await rm(dir,{recursive:true,force:true});}
});

test('disabled service identities receive no player founding keys',async()=>{const f=fixture();try{f.sql.prepare("UPDATE site_accounts SET password_hash='!service' WHERE id=?").run(other);assert.deepEqual(await grantCurrentAccountKeys(f.db,f.keys),{accounts:1,created:2,existing:0});assert.equal((await f.keys.list(other)).length,0);}finally{f.close();}});

test('Beta founding generation revokes only unspent Alpha keys and grants one fresh pair idempotently',async()=>{const f=fixture();try{await ensureOriginalKeys(f.keys,owner);const old=await f.keys.list(owner);const beta=createOrganisationKeys(f.db,{secret:'ab'.repeat(32),foundingScope:'beta-1'});assert.deepEqual(await ensureOriginalKeys(beta,owner),{created:2,existing:0});assert.deepEqual(await ensureOriginalKeys(beta,owner),{created:0,existing:2});const all=await beta.list(owner);assert.equal(all.filter(k=>k.scopeId==='original'&&k.status==='revoked').length,2);assert.equal(all.filter(k=>k.scopeId==='beta-1'&&k.status==='available').length,2);assert.equal(all.filter(k=>k.code).length,2);for(const key of old){assert.equal(all.find(k=>k.id===key.id).code,null);}await assert.rejects(beta.issue({accountId:owner,keyType:'clan-founding',scopeId:'original'}));}finally{f.close();}});
test('Beta reissue preserves consumed Alpha receipt and rejects disabled identities',async()=>{const f=fixture();try{await ensureOriginalKeys(f.keys,owner);const used=(await f.keys.list(owner)).find(k=>k.keyType==='clan-founding');f.sql.prepare('UPDATE organisation_keys SET used_at=?,target_id=? WHERE id=?').run(42,clan,used.id);const beta=createOrganisationKeys(f.db,{secret:'ab'.repeat(32),foundingScope:'beta-1'});await ensureOriginalKeys(beta,owner);const all=await beta.list(owner);const historical=all.find(k=>k.id===used.id);assert.equal(historical.status,'used');assert.equal(historical.targetId,clan);assert.equal(historical.code,null);assert.equal(all.filter(k=>k.status==='available').length,2);f.sql.prepare("UPDATE site_accounts SET password_hash='!service' WHERE id=?").run(other);await assert.rejects(ensureOriginalKeys(beta,other));assert.equal((await beta.list(other)).length,0);}finally{f.close();}});
