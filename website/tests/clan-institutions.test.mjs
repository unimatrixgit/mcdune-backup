import test from 'node:test';import assert from 'node:assert/strict';
import {institutionalClanDenial} from '../control-panel/clan-institutions.mjs';
import {chooseClanRosters} from '../scripts/create-alpha1009-clans.mjs';
import {LocalD1} from './d1-adapter.mjs';
import {initializeClans,createClans} from '../control-panel/clans.mjs';
test('protected institutions reject ordinary ownership and roster mutations without restricting normal clans',()=>{
 const charter={institution_key:'bene',member_limit:5};
 for(const action of ['archive','transfer','edit','request','role','remove']){assert.ok(institutionalClanDenial(charter,action));assert.equal(institutionalClanDenial(null,action),null);}
 assert.ok(institutionalClanDenial(charter,'review',{decision:'accept'}));assert.equal(institutionalClanDenial(charter,'review',{decision:'decline'}),null);assert.equal(institutionalClanDenial(charter,'withdraw'),null);
});
test('bootstrap reserves named House Veyr members, never duplicates a player and respects institution caps',()=>{
 const players=['halobeau143','racoonvibz','yooshi',...Array.from({length:8},(_,i)=>'player'+i)].map((username,i)=>({id:String(i),username,minecraft_uuid:String(i)}));
 const result=chooseClanRosters(players);assert.equal(result.house.length,4);assert.equal(result.house[0].username,'halobeau143');assert.equal(new Set([...result.house,...result.institutions.flat()].map(p=>p.id)).size,11);assert.deepEqual(result.institutions.map(r=>r.length),[4,3]);assert.throws(()=>chooseClanRosters(players.slice(1)),/requested player/);
});
test('actual clan API keeps protected identities and franchise rosters unchanged',async()=>{
 const db=new LocalD1('CREATE TABLE site_accounts(id TEXT PRIMARY KEY,username TEXT,display_name TEXT,role TEXT);CREATE TABLE site_game_links(user_id TEXT,minecraft_uuid TEXT);CREATE TABLE account_audit(id TEXT,actor_id TEXT,action TEXT,details TEXT,created_at INTEGER);');
 try{
  await initializeClans(db,{mysql:false});db.sqlite.exec("INSERT INTO site_accounts(id,username,role) VALUES('owner','Leader','player'),('other','Other','player'),('steward','Steward','player');INSERT INTO site_game_links VALUES('owner','owner-mc'),('other','other-mc');");
  const id='11111111-1111-4111-8111-111111111111';db.sqlite.prepare("INSERT INTO site_clans(id,name,name_key,tag,description,owner_id,created_at,updated_at) VALUES(?,'Veiled Concord','veiled concord','VEIL','','owner',1,1)").run(id);db.sqlite.prepare("INSERT INTO site_clan_members VALUES('owner','owner-mc',?,'owner',1)").run(id);db.sqlite.prepare("INSERT INTO site_clan_institutions VALUES(?,'bene',5,5,0,'steward')").run(id);
  const app=actor=>createClans(db,{authenticate:async()=>({id:actor,username:actor}),access:async()=>({nodes:['web.menu.game']})});
  const post=(actor,action)=>app(actor)(new Request('https://cp.dunerealms.com/api/clans',{method:'POST',headers:{origin:'https://cp.dunerealms.com','Content-Type':'application/json'},body:JSON.stringify({action,clanId:id,version:1,target:'Other',decision:'accept',confirmTag:'VEIL'})}));
  for(const action of ['edit','archive','transfer','role','remove','review'])assert.equal((await post('owner',action)).status,403,action);
  assert.equal((await post('other','request')).status,403);const detail=await(await app('owner')(new Request('https://cp.dunerealms.com/api/clans/'+id))).json();assert.equal(detail.canManage,false);assert.equal(detail.canReview,false);assert.equal(detail.clan.institution.memberLimit,5);assert.equal(detail.members.length,1);assert.equal(db.sqlite.prepare('SELECT COUNT(*) n FROM account_audit').get().n,0);
 }finally{db.close();}
});
