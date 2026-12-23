import {REGISTRATION_PROFILE_SCHEMA} from './registration-profile-fixture.mjs';
import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {LocalD1} from './d1-adapter.mjs';
import {createApplication} from '../node/server.mjs';
import {mysqlSql} from '../node/mysql.mjs';
import {scryptSync} from 'node:crypto';
import {createAuth} from '../node/auth.mjs';
const schema=REGISTRATION_PROFILE_SCHEMA+['0000_forums','0001_profiles_tickets'].map(n=>readFileSync(new URL('../drizzle/'+n+'.sql',import.meta.url),'utf8')).join('\n')+`
CREATE TABLE IF NOT EXISTS site_age_declarations(user_id TEXT PRIMARY KEY,age_band TEXT,declared_at INTEGER);CREATE TABLE site_accounts(id TEXT PRIMARY KEY,username TEXT UNIQUE,display_name TEXT,password_salt TEXT,password_hash TEXT,role TEXT,created_at INTEGER);
CREATE TABLE site_sessions(token_hash TEXT PRIMARY KEY,user_id TEXT,expires_at INTEGER);`;
const oldSchema=schema;
const origin='https://dunerealms.com';
function request(path,method='GET',body,headers={}){return new Request(origin+path,{method,headers:{Origin:origin,'Content-Type':'application/json',...headers},...(body?{body:JSON.stringify(body)}:{})});}
test('External hosting rejects forged identity, protects sessions and keeps private data private',async()=>{
 const db=new LocalD1(schema+`CREATE TABLE cp_ranks(rank_key TEXT PRIMARY KEY,label TEXT,rank_level INTEGER,kind TEXT,permissions_json TEXT,version INTEGER);`),app=createApplication(db);
 try{
  assert.equal((await app(request('/api/profile','GET',null,{'oai-authenticated-user-id':'admin','oai-authenticated-user-email':'verified-staff@dunerealms.internal'}))).status,401);
  const account={username:'desert_test',password:'A long test password 123',ageBand:'18plus',bio:'A traveller of the desert realms.',role:'staff'};
  assert.equal((await app(request('/api/auth/register','POST',account,{Origin:'https://evil.test'}))).status,403);
  const created=await app(request('/api/auth/register','POST',account));assert.equal(created.status,200);
  const cookie=created.headers.get('set-cookie');assert.match(cookie,/HttpOnly; Secure; SameSite=Lax/);
  const row=await db.prepare('SELECT * FROM site_accounts').first();assert.equal(row.role,'user');assert.notEqual(row.password_hash,account.password);
  const session=await db.prepare('SELECT * FROM site_sessions').first();assert.ok(!cookie.includes(session.token_hash));
  const authenticated={Cookie:cookie.split(';')[0]};
  assert.equal((await app(request('/api/profile','GET',null,authenticated))).status,200);
  assert.equal((await app(request('/api/tickets?view=staff','GET',null,{...authenticated,'oai-authenticated-user-email':'verified-staff@dunerealms.internal'}))).status,403);
  assert.equal((await app(request('/api/auth/login','POST',{...account,password:'The wrong password here',ageBand:'18plus'}))).status,401);
  assert.equal((await app(request('/api/auth/login','POST',account))).status,200);
  assert.equal((await app(request('/api/auth/register','POST',account))).status,409);
  await app(request('/api/auth/logout','POST',{},authenticated));
  assert.equal((await app(request('/api/profile','GET',null,authenticated))).status,401);
  const redirect=await app(request('/signin-with-chatgpt?return_to=https://evil.test'));assert.equal(new URL(redirect.headers.get('location')).origin,origin);
 }finally{db.close();}
});
test('MySQL profile upserts retain bound values',()=>{
 assert.equal(mysqlSql('INSERT INTO player_profiles(user_id) VALUES(?) ON CONFLICT(user_id) DO UPDATE SET display_name=excluded.display_name'),'INSERT INTO player_profiles(user_id) VALUES(?) ON DUPLICATE KEY UPDATE display_name=VALUES(display_name)');
});

test('existing nine-character passwords authenticate on both hosts without changing stored credentials',async()=>{
 const db=new LocalD1(schema+`CREATE TABLE cp_ranks(rank_key TEXT PRIMARY KEY,label TEXT,rank_level INTEGER,kind TEXT,permissions_json TEXT,version INTEGER);`);
 try{
  const app=createApplication(db),account={username:'legacy_test',password:'A long registration password',ageBand:'18plus',bio:'An existing traveller of the desert.'};
  assert.equal((await app(request('/api/auth/register','POST',account))).status,200);
  const row=await db.prepare('SELECT * FROM site_accounts WHERE username=?').bind(account.username).first();
  const existing='oldpass12';assert.equal(existing.length,9);
  const hash=scryptSync(existing,row.password_salt,64).toString('hex');
  await db.prepare('UPDATE site_accounts SET password_hash=? WHERE id=?').bind(hash,row.id).run();
  for(const host of ['https://www.dunerealms.com','https://cp.dunerealms.com']){
   const auth=createAuth(db,host),post=(path,data,cookie)=>auth(new Request(host+path,{method:'POST',headers:{Origin:host,'Content-Type':'application/json',...(cookie?{Cookie:cookie}:{})},body:JSON.stringify(data)}));
   const signedIn=await post('/api/auth/login',{username:account.username,password:existing});assert.equal(signedIn.status,200);
   const cookie=signedIn.headers.get('set-cookie').split(';')[0];assert.match(cookie,/^__Host-dune_session=/);
   const session=await auth(new Request(host+'/api/auth/session',{headers:{Cookie:cookie}}));assert.equal((await session.json()).authenticated,true);
   assert.equal((await post('/api/auth/login',{username:account.username,password:'wrongpass'})).status,401);
   assert.equal((await post('/api/auth/login',{username:account.username,password:''})).status,400);
   assert.equal((await post('/api/auth/login',{username:account.username,password:'x'.repeat(257)})).status,401);
  }
  const unchanged=await db.prepare('SELECT * FROM site_accounts WHERE id=?').bind(row.id).first();
  assert.equal(unchanged.password_hash,hash);assert.equal(unchanged.password_salt,row.password_salt);assert.equal(unchanged.role,row.role);
  assert.equal((await db.prepare('SELECT COUNT(*) AS n FROM site_accounts').first()).n,1);
 }finally{db.close();}
});


test('owner policy accepts short and long passwords for registration, login and changes',async()=>{
 const db=new LocalD1(schema+`CREATE TABLE cp_ranks(rank_key TEXT PRIMARY KEY,label TEXT,rank_level INTEGER,kind TEXT,permissions_json TEXT,version INTEGER);`);try{
  const auth=createAuth(db,origin),post=(path,data,cookie)=>auth(request(path,'POST',data,cookie?{Cookie:cookie}:{}));
  for(const [i,password] of ['a','x'.repeat(300)].entries()){
   const username='policy_test_'+i;
   const created=await post('/api/auth/register',{username,password,ageBand:'18plus',bio:'A test traveller in the desert.'});assert.equal(created.status,200);
   const cookie=created.headers.get('set-cookie').split(';')[0];
   const changed=await post('/api/auth/password',{currentPassword:password,newPassword:password+'!'},cookie);assert.equal(changed.status,200);
   assert.equal((await post('/api/auth/login',{username,password:password+'!'})).status,200);
   assert.equal((await post('/api/auth/login',{username,password})).status,401);
  }
 }finally{db.close();}
});
