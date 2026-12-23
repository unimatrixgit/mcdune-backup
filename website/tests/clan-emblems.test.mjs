import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {LocalD1} from './d1-adapter.mjs';import {createClanEmblems} from '../control-panel/clan-emblems.mjs';import {initializeClans,CLAN_HOMEWORLDS} from '../control-panel/clans.mjs';
async function fixture(){
 const db=new LocalD1('CREATE TABLE site_accounts(id TEXT PRIMARY KEY,username TEXT,display_name TEXT);CREATE TABLE site_game_links(user_id TEXT,minecraft_uuid TEXT);CREATE TABLE account_audit(id TEXT,actor_id TEXT,action TEXT,details TEXT,created_at INTEGER);');
 await initializeClans(db,{mysql:false});const owner={id:randomUUID()},other={id:randomUUID()},clan=randomUUID(),uuid=randomUUID();
 db.sqlite.prepare('INSERT INTO site_accounts(id) VALUES(?)').run(owner.id);db.sqlite.prepare('INSERT INTO site_accounts(id) VALUES(?)').run(other.id);db.sqlite.prepare('INSERT INTO site_game_links VALUES(?,?)').run(owner.id,uuid);
 db.sqlite.prepare("INSERT INTO site_clans(id,name,name_key,tag,description,owner_id,created_at,updated_at) VALUES(?,'Fixture Clan','fixture','FX','',?,1,1)").run(clan,owner.id);
 db.sqlite.prepare("INSERT INTO site_clan_members VALUES(?,?,?,'owner',1)").run(owner.id,uuid,clan);
 db.transaction=async work=>{db.sqlite.exec('BEGIN');try{const query=async(sql,args=[])=>{sql=sql.replace(/ FOR (UPDATE|SHARE)/g,'').replace(/ON DUPLICATE KEY UPDATE ([\s\S]+)$/,(all,u)=>'ON CONFLICT DO UPDATE SET '+u.replace(/VALUES\((\w+)\)/g,'excluded.$1'));const s=db.sqlite.prepare(sql);return /^SELECT/i.test(sql)?s.all(...args):s.run(...args);};const result=await work({query,first:async(s,a)=>(await query(s,a))[0]||null});db.sqlite.exec('COMMIT');return result;}catch(e){db.sqlite.exec('ROLLBACK');throw e;}};
 const request=(version=0,method='POST',origin='https://cp.dunerealms.com')=>new Request('https://cp.dunerealms.com/api/clan-emblems/'+clan,{method,headers:{Origin:origin,'If-Match':'"'+version+'"','Content-Type':'image/png'},...(method==='POST'?{body:new Uint8Array([1,2,3])}:{})});
 const api=(user=owner,extra={})=>createClanEmblems(db,{authenticate:async()=>user,normalize:async()=>Buffer.from('normalized-raster'),...extra});return {db,owner,other,clan,request,api};
}
test('clan emblems require the linked owner, same origin and current image version',async()=>{const f=await fixture();try{
 assert.equal((await f.api(f.other)(f.request())).status,403);assert.equal((await f.api()(f.request(0,'POST','https://wrong.invalid'))).status,403);
 const saved=await f.api()(f.request());assert.equal(saved.status,200);assert.equal((await saved.json()).version,1);
 assert.equal((await f.api()(f.request())).status,409);assert.equal(f.db.sqlite.prepare('SELECT COUNT(*) n FROM account_audit').get().n,1);
 const read=await f.api()(new Request('https://cp.dunerealms.com/api/clan-emblems/'+f.clan));assert.equal(read.headers.get('Content-Type'),'image/webp');assert.equal(await read.text(),'normalized-raster');
 assert.equal((await f.api()(f.request(1,'DELETE'))).status,200);assert.equal((await f.api()(new Request('https://cp.dunerealms.com/api/clan-emblems/'+f.clan))).status,302);
}finally{f.db.close();}});
test('invalid images and changed sessions cannot leave an emblem or audit entry',async()=>{const f=await fixture();try{
 assert.equal((await f.api(f.owner,{normalize:async()=>{throw Error('Invalid raster');}})(f.request())).status,400);
 let n=0;const api=f.api(f.owner,{authenticate:async()=>++n===1?f.owner:f.other});assert.equal((await api(f.request())).status,403);assert.equal(f.db.sqlite.prepare('SELECT COUNT(*) n FROM site_clan_emblems').get().n,0);
}finally{f.db.close();}});
test('homeworld affiliation has exactly five Realms, independent from staff ranks and Court branches',()=>{assert.equal(CLAN_HOMEWORLDS.length,5);assert.equal(CLAN_HOMEWORLDS.find(w=>w.key==='arrakduin').realm,'Vrijduin');assert.ok(!CLAN_HOMEWORLDS.some(w=>/guild|concord/.test(w.key)));});

test('protected institution emblems cannot be replaced or removed through ordinary owner controls',async()=>{
 const f=await fixture();try{
  f.db.sqlite.prepare('INSERT INTO site_clan_institutions(clan_id,institution_key,member_limit,franchise_terms,recruitment_open,custodian_user_id) VALUES(?, ?,5,5,0,?)').run(f.clan,'bene',f.owner.id);
  let normalized=false;const api=f.api(f.owner,{normalize:async()=>{normalized=true;return Buffer.from('replacement');}});
  for(const method of ['POST','DELETE'])assert.equal((await api(f.request(0,method))).status,403);
  assert.equal(normalized,false);assert.equal(f.db.sqlite.prepare('SELECT COUNT(*) n FROM site_clan_emblems').get().n,0);assert.equal(f.db.sqlite.prepare('SELECT COUNT(*) n FROM account_audit').get().n,0);
 }finally{f.db.close();}
});
test('an institution charter added during emblem normalization prevents the write at commit time',async()=>{
 const f=await fixture();try{
  const api=f.api(f.owner,{normalize:async()=>{f.db.sqlite.prepare('INSERT INTO site_clan_institutions(clan_id,institution_key,member_limit,franchise_terms,recruitment_open,custodian_user_id) VALUES(?, ?,5,5,0,?)').run(f.clan,'guild',f.owner.id);return Buffer.from('replacement');}});
  assert.equal((await api(f.request())).status,403);assert.equal(f.db.sqlite.prepare('SELECT COUNT(*) n FROM site_clan_emblems').get().n,0);assert.equal(f.db.sqlite.prepare('SELECT COUNT(*) n FROM account_audit').get().n,0);
 }finally{f.db.close();}
});
