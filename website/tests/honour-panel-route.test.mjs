import test from 'node:test';
import assert from 'node:assert/strict';
import {createHash} from 'node:crypto';
import {readFileSync} from 'node:fs';
import {LocalD1} from './d1-adapter.mjs';
import {FIRST_LOGIN_SCHEMA} from '../node/first-login.mjs';
import {createPanel} from '../control-panel/server.mjs';
const origin='https://cp.dunerealms.com';
const schema=FIRST_LOGIN_SCHEMA+';CREATE TABLE site_age_declarations(user_id TEXT PRIMARY KEY,age_band TEXT,declared_at INTEGER);'+
 'CREATE TABLE site_accounts(id TEXT PRIMARY KEY,username TEXT,display_name TEXT,password_salt TEXT,password_hash TEXT,role TEXT,created_at INTEGER);CREATE TABLE site_sessions(token_hash TEXT PRIMARY KEY,user_id TEXT,expires_at INTEGER);'+
 'CREATE TABLE player_profiles(user_id TEXT PRIMARY KEY,display_name TEXT,minecraft_name TEXT,discord_name TEXT,created_at INTEGER,updated_at INTEGER);'+
 readFileSync(new URL('../node/schema.sql',import.meta.url),'utf8').split('CREATE TABLE IF NOT EXISTS site_game_links')[1].replace(/^/,'CREATE TABLE IF NOT EXISTS site_game_links').replace(/ ENGINE=InnoDB DEFAULT CHARSET=utf8mb4/g,'')+
 ';CREATE TABLE cp_account_ranks(user_id TEXT,rank_key TEXT);CREATE TABLE site_memorials(user_id TEXT,slug TEXT);';
const actor='11111111-1111-4111-8111-111111111111',token='a'.repeat(43);
function fixture(){const db=new LocalD1(schema);for(const [id,username,role,password]of [[actor,'recipient_issuer','user','hash'],['22222222-2222-4222-8222-222222222222','mr_blueray','crysknife','hash'],['33333333-3333-4333-8333-333333333333','patrick_stewart_memorial','memorial','!memorial'],['44444444-4444-4444-8444-444444444444','candidate','user','hash']])db.sqlite.prepare('INSERT INTO site_accounts VALUES(?,?,?,?,?,?,?)').run(id,username,username,'salt',password,role,1);
 db.sqlite.prepare('INSERT INTO cp_account_ranks VALUES(?,?)').run(actor,'crysknife');db.sqlite.prepare('INSERT INTO cp_account_ranks VALUES(?,?)').run('33333333-3333-4333-8333-333333333333','crysknife');db.sqlite.prepare('INSERT INTO site_memorials VALUES(?,?)').run('33333333-3333-4333-8333-333333333333','patrick-stewart');
 db.sqlite.prepare('INSERT INTO site_sessions VALUES(?,?,?)').run(createHash('sha256').update(token).digest('hex'),actor,Date.now()+60000);
 const app=createPanel(db),get=query=>app(new Request(origin+'/api/ranks/honour'+query,{headers:{Cookie:'__Host-dune_session='+token}}));return{db,app,get};}

test('actual CP router dispatches honour queries before generic rank admin, including additional-rank members',async()=>{
 const {db,get}=fixture();try{
  let response=await get('?access=1');assert.equal(response.status,200);assert.equal((await response.json()).canAward,true);
  response=await get('?candidates=1');assert.equal(response.status,200);const candidates=(await response.json()).candidates;assert.deepEqual(candidates.map(row=>row.username),['candidate']);
  response=await get('?recipients=1&page=1');assert.equal(response.status,200);const data=await response.json();assert.ok(data.recipients.some(row=>row.username==='mr_blueray'));assert.ok(data.recipients.some(row=>row.profile==='https://www.dunerealms.com/memorial/patrick-stewart'));assert.match(response.headers.get('cache-control'),/no-store/);
 }finally{db.close();}
});
test('honour router preserves authentication and current membership authority',async()=>{
 const {db,app,get}=fixture();try{
  assert.equal((await app(new Request(origin+'/api/ranks/honour?candidates=1'))).status,401);
  db.sqlite.prepare('DELETE FROM cp_account_ranks WHERE user_id=?').run(actor);assert.equal((await get('?access=1')).status,403);assert.equal((await get('?recipients=1&page=1')).status,403);
 }finally{db.close();}
});
