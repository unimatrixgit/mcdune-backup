import test from 'node:test';
import assert from 'node:assert/strict';
import {DatabaseSync} from 'node:sqlite';
import {scryptSync,randomUUID} from 'node:crypto';
import {writeFile} from 'node:fs/promises';
import {LOBBY_ACCOUNT_SCHEMA,createLobbyAccountService,createLobbyAccountAPI} from '../node/lobby-account.mjs';
import {NATIVE_SYNC_SCHEMA} from '../node/native-sync-schema.mjs';
const key='ab'.repeat(32),token='X'.repeat(43),uuid='5195da0c-ba50-4f82-baa7-1c99a73c810b';
function fixture(){
 const sql=new DatabaseSync(':memory:');sql.exec(`
 CREATE TABLE site_accounts(id TEXT PRIMARY KEY,username TEXT UNIQUE,display_name TEXT,password_salt TEXT,password_hash TEXT,role TEXT,created_at INTEGER);
 CREATE TABLE site_game_links(user_id TEXT PRIMARY KEY,minecraft_uuid TEXT UNIQUE,minecraft_name TEXT,linked_at INTEGER);
 CREATE TABLE site_game_identities(minecraft_uuid TEXT PRIMARY KEY,first_linked_at INTEGER,last_name TEXT);
 CREATE TABLE player_profiles(user_id TEXT PRIMARY KEY,display_name TEXT,minecraft_name TEXT,discord_name TEXT,created_at INTEGER,updated_at INTEGER);
 CREATE TABLE site_profiles(user_id TEXT PRIMARY KEY,bio TEXT,public_info TEXT,socials_json TEXT,updated_at INTEGER);
 CREATE TABLE site_contact_emails(user_id TEXT PRIMARY KEY,address TEXT,verified_at INTEGER);
 CREATE TABLE site_first_login(user_id TEXT PRIMARY KEY,password_changed INTEGER,created_at INTEGER);
 CREATE TABLE site_age_declarations(user_id TEXT PRIMARY KEY,age_band TEXT,declared_at INTEGER);
 CREATE TABLE account_audit(id TEXT PRIMARY KEY,actor_id TEXT,action TEXT,details TEXT,created_at INTEGER);
 ${LOBBY_ACCOUNT_SCHEMA.replace(' ENGINE=InnoDB DEFAULT CHARSET=utf8mb4','')};${NATIVE_SYNC_SCHEMA}`);
 const clean=s=>s.replace(/ FOR UPDATE/g,'');
 const tx={async first(s,v=[]){return sql.prepare(clean(s)).get(...v)||null;},async query(s,v=[]){return sql.prepare(clean(s)).run(...v);}};
 const db={async transaction(work){sql.exec('BEGIN');try{const r=await work(tx);sql.exec('COMMIT');return r;}catch(e){sql.exec('ROLLBACK');throw e;}}};
 let now=1000000;const service=createLobbyAccountService(db,{encryptionKey:key,clock:()=>now});
 const input={schema:1,action:'provision',requestId:randomUUID(),uuid,name:'Torch5907'};
 return {sql,db,service,input,advance:ms=>now+=ms};
}
test('new account, verified game link and encrypted replay commit together; age undeclared and placeholder unverified',async()=>{
 const f=fixture();try{
  const a=await f.service.execute(f.input),b=await f.service.execute(f.input);
  assert.equal(a.state,'created');assert.equal(a.username,'torch5907');assert.equal(a.password,b.password);assert.equal(a.password.length,32);
  const account=f.sql.prepare('SELECT * FROM site_accounts').get();assert.equal(account.role,'user');assert.equal(scryptSync(a.password,account.password_salt,64).toString('hex'),account.password_hash);
  assert.equal(f.sql.prepare('SELECT minecraft_uuid FROM site_game_links').get().minecraft_uuid,uuid);
  const email=f.sql.prepare('SELECT * FROM site_contact_emails').get();assert.equal(email.address,'no_reply@dunerealms.com');assert.equal(email.verified_at,null);
  assert.equal(f.sql.prepare('SELECT COUNT(*) n FROM site_age_declarations').get().n,0);
  assert.equal(f.sql.prepare('SELECT password_changed FROM site_first_login').get().password_changed,0);
  const sync=f.sql.prepare('SELECT * FROM native_sync_outbox').get();assert.equal(sync.job_key,'memberships');assert.equal(sync.attempts,0);assert.equal(sync.next_attempt_at,0);
  const raw=f.sql.prepare('SELECT * FROM site_lobby_account_provisions').get();assert.ok(!JSON.stringify(raw).includes(a.password));assert.ok(!f.sql.prepare('SELECT details FROM account_audit').get().details.includes(a.password));
  if(process.env.LOBBY_ACCOUNT_WIRE_OUTPUT){
   const ack=await f.service.execute({schema:1,action:'ack',uuid,requestId:f.input.requestId});
   const delivered=await f.service.execute(f.input);
   await writeFile(process.env.LOBBY_ACCOUNT_WIRE_OUTPUT,JSON.stringify({syntheticTestOnly:true,request:f.input,responses:{created:a,replayed:b,ack,delivered}},null,2));
  }
 }finally{f.sql.close();}
});
test('ack is durable, input-bound and erases password ciphertext; no credential replay after delivery',async()=>{
 const f=fixture();try{
  await f.service.execute(f.input);
  await assert.rejects(f.service.execute({...f.input,requestId:randomUUID()}),/original/);
  await assert.rejects(f.service.execute({...f.input,name:'Other'}),/original/);
  const ack={schema:1,action:'ack',uuid,requestId:f.input.requestId};assert.equal((await f.service.execute(ack)).state,'delivered');assert.equal((await f.service.execute(ack)).state,'delivered');
  assert.equal(f.sql.prepare('SELECT ciphertext FROM site_lobby_account_provisions').get().ciphertext,null);
  assert.equal((await f.service.execute(f.input)).password,undefined);
 }finally{f.sql.close();}
});
test('existing links are not reset, renamed or reassigned; historical unlinked identity requires manual linking',async()=>{
 const f=fixture();try{
  f.sql.exec("INSERT INTO site_accounts VALUES('existing','original','Original','salt','unchanged','user',1);INSERT INTO site_game_links VALUES('existing','"+uuid+"','Torch5907',1)");
  const r=await f.service.execute(f.input);assert.equal(r.state,'existing');assert.equal(r.password,undefined);assert.equal(r.username,'original');assert.equal(f.sql.prepare('SELECT password_hash FROM site_accounts').get().password_hash,'unchanged');
  f.sql.exec('DELETE FROM site_game_links');f.sql.prepare('INSERT INTO site_game_identities VALUES(?,1,?)').run(uuid,'Torch5907');
  assert.equal((await f.service.execute(f.input)).state,'manual_link_required');assert.equal(f.sql.prepare('SELECT COUNT(*) n FROM site_accounts').get().n,1);
 }finally{f.sql.close();}
});
test('username collision and Bedrock punctuation never take over an existing website account',async()=>{
 const f=fixture();try{
  f.sql.exec("INSERT INTO site_accounts VALUES('existing','torch5907','Original','salt','unchanged','user',1)");
  const r=await f.service.execute(f.input);assert.match(r.username,/^torch5907_5195da0cba504f82$/);assert.equal(f.sql.prepare("SELECT password_hash FROM site_accounts WHERE id='existing'").get().password_hash,'unchanged');
  const bedrock=await f.service.execute({...f.input,uuid:randomUUID(),requestId:randomUUID(),name:'.A'});assert.equal(bedrock.username,'mc__a');
 }finally{f.sql.close();}
});
test('password change and expiry suppress old credentials without resetting the password',async()=>{
 for(const expired of [false,true]){const f=fixture();try{
  await f.service.execute(f.input);if(expired)f.advance(7*86400000);else f.sql.exec("UPDATE site_accounts SET password_hash='changed'");
  const r=await f.service.execute(f.input);assert.equal(r.state,'recovery_required');assert.equal(r.password,undefined);assert.equal(f.sql.prepare('SELECT ciphertext FROM site_lobby_account_provisions').get().ciphertext,null);
 }finally{f.sql.close();}}
});
test('failed link insertion rolls the entire new account back',async()=>{
 const f=fixture();try{
  f.sql.exec("CREATE TRIGGER broken_link BEFORE INSERT ON site_game_links BEGIN SELECT RAISE(ABORT,'link unavailable');END");
  await assert.rejects(f.service.execute(f.input),/link unavailable/);
  for(const name of ['site_accounts','player_profiles','site_profiles','site_lobby_account_provisions','account_audit','native_sync_outbox'])assert.equal(f.sql.prepare('SELECT COUNT(*) n FROM '+name).get().n,0);
 }finally{f.sql.close();}
});
test('bank outage retains the account and original secret; retry completes readiness without another account',async()=>{
 const f=fixture();let unavailable=true,actor;
 const service=createLobbyAccountService(f.db,{encryptionKey:key,clock:()=>1000000,onProvisioned:async user=>{actor=user;if(unavailable)throw Error('Bank unavailable');}});
 try{
  await assert.rejects(service.execute(f.input),/Bank unavailable/);
  assert.equal(f.sql.prepare('SELECT COUNT(*) n FROM site_accounts').get().n,1);
  const ciphertext=f.sql.prepare('SELECT ciphertext FROM site_lobby_account_provisions').get().ciphertext;
  unavailable=false;const r=await service.execute(f.input);assert.equal(r.state,'created');assert.equal(r.username,actor.username);assert.ok(actor.id);
  assert.equal(f.sql.prepare('SELECT ciphertext FROM site_lobby_account_provisions').get().ciphertext,ciphertext);
  assert.equal(f.sql.prepare('SELECT COUNT(*) n FROM site_accounts').get().n,1);
 }finally{f.sql.close();}
});
test('dedicated bearer, schema, exact fields and body bounds protect the Lobby-only endpoint',async()=>{
 let called=0;const settings={LOBBY_ACCOUNT_ENABLED:'true',LOBBY_ACCOUNT_TOKEN:token};
 const api=createLobbyAccountAPI(null,settings,{service:{async execute(b){called++;return {ok:true,...b,state:'existing',username:'old'};}}});
 const request=(body,auth=token)=>new Request('https://cp.dunerealms.com/internal/game/lobby-account',{method:'POST',headers:{Authorization:'Bearer '+auth,'Content-Type':'application/json'},body:JSON.stringify(body)});
 assert.equal((await api(request({action:'provision'},'shared-game-token'))).status,401);
 assert.equal((await api(request({schema:1,action:'provision',uuid,requestId:randomUUID(),name:'Player',server:'arrakis'}))).status,400);
 assert.equal((await api(request({blob:'x'.repeat(1100)}))).status,413);assert.equal(called,0);
 const r=await api(request({schema:1,action:'provision',uuid,requestId:randomUUID(),name:'Player'}));assert.equal(r.status,200);assert.equal(r.headers.get('cache-control'),'no-store');assert.equal(called,1);
 assert.equal((await createLobbyAccountAPI(null,{})(request({}))).status,401);
});

test('staff completion only replaces original onboarding credentials once and never exposes a chosen password',async()=>{
 for(const changed of [0,1]){
  const f=fixture();
  try{
   await f.service.execute(f.input);
   await f.service.execute({...f.input,action:'ack'});
   f.sql.exec("CREATE TABLE site_character_choices(user_id TEXT,minecraft_uuid TEXT,faction TEXT);CREATE TABLE jarvis_staff_prologue(account_id TEXT,minecraft_uuid TEXT,linked_at INTEGER,staff_id TEXT,completed_at INTEGER)");
   const cmd={action:'complete',uuid,staff:randomUUID(),requestId:randomUUID(),schema:1};
   await assert.rejects(f.service.execute(cmd));
   f.sql.exec("INSERT INTO site_character_choices SELECT user_id,minecraft_uuid,'atreides' FROM site_game_links;UPDATE site_first_login SET password_changed="+changed);
   const getHash=()=>f.sql.prepare('SELECT password_hash FROM site_accounts').get().password_hash;
   const before=getHash();
   const result=await f.service.execute(cmd);
   assert.equal(!!result.password,!changed);
   assert.equal(before===getHash(),!!changed);
   const after=getHash();
   assert.equal((await f.service.execute({...cmd,requestId:randomUUID()})).password,undefined);
   assert.equal(getHash(),after);
   assert.equal(f.sql.prepare('SELECT COUNT(*) n FROM jarvis_staff_prologue').get().n,1);
   if(result.password)assert.ok(!JSON.stringify(f.sql.prepare('SELECT * FROM account_audit').all()).includes(result.password));
  }finally{f.sql.close()}
 }
});
