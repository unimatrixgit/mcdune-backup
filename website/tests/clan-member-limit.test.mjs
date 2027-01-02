import test from 'node:test';
import assert from 'node:assert/strict';
import {LocalD1} from './d1-adapter.mjs';
import {initializeClans,createClans} from '../control-panel/clans.mjs';
import {clanMemberLimit} from '../node/clan-membership-policy.mjs';

for(const [kind,limit]of [['basic',5],['original',25],['royal',50]])test(`${kind} admits its final member and rolls back an excess acceptance`,async()=>{
 const db=new LocalD1('CREATE TABLE site_accounts(id TEXT PRIMARY KEY,username TEXT,display_name TEXT,role TEXT);CREATE TABLE site_game_links(user_id TEXT,minecraft_uuid TEXT);CREATE TABLE account_audit(id TEXT,actor_id TEXT,action TEXT,details TEXT,created_at INT);');
 await initializeClans(db,{mysql:false});
 try{
  const id='11111111-1111-4111-8111-111111111111';
  for(let n=0;n<=limit;n++){db.sqlite.prepare("INSERT INTO site_accounts VALUES(?,?,NULL,'player')").run('u'+n,'Player'+n);db.sqlite.prepare('INSERT INTO site_game_links VALUES(?,?)').run('u'+n,'mc'+n);}
  db.sqlite.prepare("INSERT INTO site_clans(id,name,name_key,tag,description,owner_id,created_at,updated_at) VALUES(?,'Test Clan','test clan','TEST','','u0',1,1)").run(id);
  if(kind!=='basic')db.sqlite.prepare('INSERT INTO site_clan_charters VALUES(?,?,?,?,1)').run(id,'u0','key-'+kind,kind);
  for(let n=0;n<limit-1;n++)db.sqlite.prepare('INSERT INTO site_clan_members VALUES(?,?,?,?,1)').run('u'+n,'mc'+n,id,n===0?'owner':'member');
  for(let n=limit-1;n<=limit;n++)db.sqlite.prepare("INSERT INTO site_clan_requests VALUES(?,?,'pending',1,1,NULL)").run(id,'u'+n);
  await initializeClans(db,{mysql:false});
  const app=createClans(db,{authenticate:async()=>({id:'u0'}),access:async()=>({nodes:['web.menu.game']})});
  const detail=await(await app(new Request('https://cp.dunerealms.com/api/clans/'+id))).json();assert.equal(detail.clan.memberLimit,limit);
  const directory=await(await app(new Request('https://cp.dunerealms.com/api/clans'))).json();assert.equal(directory.clans[0].memberLimit,limit);
  const review=(target,version)=>app(new Request('https://cp.dunerealms.com/api/clans',{method:'POST',headers:{origin:'https://cp.dunerealms.com','Content-Type':'application/json'},body:JSON.stringify({action:'review',clanId:id,target,version,decision:'accept',memberLimit:999,charterKind:'royal'})}));
  assert.equal((await review('Player'+(limit-1),1)).status,200);
  assert.equal((await review('Player'+limit,2)).status,409);
  assert.equal(db.sqlite.prepare('SELECT COUNT(*) n FROM site_clan_members WHERE clan_id=?').get(id).n,limit);
  assert.equal(db.sqlite.prepare('SELECT status FROM site_clan_requests WHERE user_id=?').get('u'+limit).status,'pending');
  assert.equal(db.sqlite.prepare('SELECT version FROM site_clans WHERE id=?').get(id).version,2);
  assert.equal(db.sqlite.prepare("SELECT COUNT(*) n FROM account_audit WHERE action='clan-review'").get().n,1);
 }finally{db.close();}
});
test('protected limits are independent and unknown charters cannot grant extra places',()=>{
 assert.equal(clanMemberLimit('royal',7),7);assert.equal(clanMemberLimit('forged'),5);
 for(const invalid of [0,-1,'bad',1.5])assert.throws(()=>clanMemberLimit('royal',invalid));
});
