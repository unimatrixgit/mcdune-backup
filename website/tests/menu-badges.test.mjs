import test from 'node:test';
import assert from 'node:assert/strict';
import {Script} from 'node:vm';
import {readFileSync} from 'node:fs';
import {MAIN_MENU_GROUPS} from '../scripts/main-menu.mjs';
import {RELEASE,RELEASE_SCRIPT,updateReleaseBadge} from '../scripts/release-branding.mjs';
import {sharedHomepageHeaderScript} from '../scripts/homepage-header.mjs';
import {LocalD1} from './d1-adapter.mjs';
import {createMenuBadges,readMenuBadges,validateMenuBadges,validReleaseVersion} from '../node/menu-badges.mjs';
import {visibleCPItem} from '../control-panel/public/cp-v2/cp-v2-access.mjs';
const origin='https://cp.dunerealms.com';
const fixture=()=>new LocalD1('CREATE TABLE website_settings(setting_key TEXT PRIMARY KEY,setting_value TEXT,updated_at INTEGER);CREATE TABLE account_audit(id TEXT,actor_id TEXT,action TEXT,details TEXT,created_at INTEGER);');
test('menu publication requires existing editorial publishing rights',async()=>{const db=fixture();try{const app=createMenuBadges(db,{}, {authenticate:async()=>({id:'editor'}),allowed:async()=>false});assert.equal((await app(new Request(origin+'/api/staff/menu-badges'))).status,403);assert.equal(visibleCPItem({permissions:['web.menu.administration']},'bureau',{id:'menu-badges'}),false);assert.equal(visibleCPItem({permissions:['web.posts.publish']},'bureau',{id:'menu-badges'}),true);}finally{db.close();}});
test('publish exact header choices, audit the change, serve publicly and reject stale/foreign writes',async()=>{const db=fixture();try{const app=createMenuBadges(db,{}, {authenticate:async()=>({id:'editor'}),allowed:async()=>true});const initial=await readMenuBadges(db);assert.deepEqual(initial.items.filter(x=>x.badge).map(x=>[x.label,x.badge]),[['Community','NEW'],['Trade','UPDATE'],['The realm','NEW'],['My Account','UPDATE']]);const items=initial.items.map(x=>({...x,badge:x.label==='Trade'?'NEW':''}));const put=(revision=0,requestOrigin=origin)=>app(new Request(origin+'/api/staff/menu-badges',{method:'PUT',headers:{origin:requestOrigin,'Content-Type':'application/json'},body:JSON.stringify({items,revision})}));assert.equal((await put(0,'https://example.com')).status,403);assert.equal((await put()).status,200);assert.equal((await put()).status,409);const publicResponse=await app(new Request('https://www.dunerealms.com/api/menu-badges'));assert.equal(publicResponse.headers.get('access-control-allow-origin'),'*');assert.deepEqual((await publicResponse.json()).items.filter(x=>x.badge).map(x=>x.label),['Trade']);assert.equal(db.sqlite.prepare('SELECT count(*) n FROM account_audit').get().n,1);assert.throws(()=>validateMenuBadges([...items.slice(1),items[1]]));assert.throws(()=>validateMenuBadges(items.map(x=>({...x,badge:'<script>'}))));}finally{db.close();}});

test('News publishers can change header only; Big Four can publish independent CP and Clan highlights',async()=>{const db=fixture();try{let bigFour=false;const api=createMenuBadges(db,{}, {authenticate:async()=>({id:'editor'}),allowed:async()=>true,canManageWorkspaces:async()=>bigFour});const initial=await(await api(new Request(origin+'/api/staff/menu-badges'))).json();assert.deepEqual(initial.editableScopes,['header']);const choices=initial.scopes.clan.map(x=>({...x,badge:x.label==='My Clan'?'NEW':''}));const put=()=>api(new Request(origin+'/api/staff/menu-badges',{method:'PUT',headers:{origin,'Content-Type':'application/json'},body:JSON.stringify({scope:'clan',revision:0,items:choices})}));assert.equal((await put()).status,403);bigFour=true;assert.equal((await put()).status,200);const published=await(await api(new Request(origin+'/api/menu-badges'))).json();assert.equal(published.items.find(x=>x.href==='https://clans.dunerealms.com/#clan').badge,'NEW');assert.equal(published.items.find(x=>x.href==='https://forums.dunerealms.com/').badge,'NEW');assert.equal((await readMenuBadges(db)).scopes.cp.every(x=>x.badge===''),true);}finally{db.close();}});

test('new Company/Political scopes retain the existing workspace authority boundary',async()=>{const db=fixture();try{let elevated=false;const api=createMenuBadges(db,{}, {authenticate:async()=>({id:'editor'}),allowed:async()=>true,canManageWorkspaces:async()=>elevated});for(const scope of ['corp','pol']){const state=await readMenuBadges(db);const items=state.scopes[scope].map(x=>({...x,badge:'NEW'}));const put=()=>api(new Request(origin+'/api/staff/menu-badges',{method:'PUT',headers:{origin,'Content-Type':'application/json'},body:JSON.stringify({scope,revision:state.revision,items})}));assert.equal((await put()).status,403);elevated=true;assert.equal((await put()).status,200);elevated=false;}}finally{db.close();}});
test('adding menu items preserves previously published choices',async()=>{const db=fixture();try{const state=await readMenuBadges(db),old=state.items.filter(x=>x.label!=='The realm').map(x=>({...x,badge:x.label==='Community'?'':''}));await db.prepare('INSERT INTO website_settings VALUES(?,?,?)').bind('main_menu_badges',JSON.stringify({header:old}),42).run();const result=await readMenuBadges(db);assert.equal(result.items.find(x=>x.label==='Community').badge,'');assert.equal(result.items.find(x=>x.label==='The realm').badge,'NEW');assert.equal(result.revision,42);}finally{db.close();}});

test('release version is 4.1-only, shared publicly, audited and preserved by badge edits',async()=>{
 const db=fixture();try{
  let elevated=false;const api=createMenuBadges(db,{}, {authenticate:async()=>({id:'editor'}),allowed:async()=>true,canManageWorkspaces:async()=>elevated});
  const put=body=>api(new Request(origin+'/api/staff/menu-badges',{method:'PUT',headers:{origin,'Content-Type':'application/json'},body:JSON.stringify(body)}));
  assert.equal((await put({scope:'release',releaseVersion:'1.0.1.1',revision:0})).status,403);
  elevated=true;const initial=await readMenuBadges(db);const saved=await(await put({scope:'release',releaseVersion:'1.0.1.1',revision:0})).json();
  assert.equal(saved.releaseVersion,'1.0.1.1');assert.deepEqual(saved.scopes,initial.scopes);
  assert.equal((await put({scope:'release',releaseVersion:'1.0.1.2',revision:0})).status,409);
  const badgeSave=await(await put({scope:'header',revision:saved.revision,items:saved.items})).json();assert.equal(badgeSave.releaseVersion,'1.0.1.1');
  const publicData=await(await api(new Request(origin+'/api/menu-badges'))).json();assert.equal(publicData.releaseVersion,'1.0.1.1');assert.equal(publicData.stage,'beta');
  assert.equal(db.sqlite.prepare("SELECT count(*) n FROM account_audit WHERE action='menu-release-update'").get().n,1);
  for(const version of ['<script>','1.0.1','01.0.1.0','2.0.0.0','1.10.0.0','1.9.9.10'])assert.equal(validReleaseVersion(version),false,version);
  assert.equal(validReleaseVersion('1.9.9.9'),true);
 }finally{db.close();}
});

test('Beta defaults to the current release and does not inherit an unstaged Alpha override',async()=>{const db=fixture();try{await db.prepare('INSERT INTO website_settings(setting_key,setting_value,updated_at) VALUES(?,?,?)').bind('main_menu_badges',JSON.stringify({releaseVersion:'1.0.1.3'}),1).run();const data=await readMenuBadges(db);assert.equal(data.stage,'beta');assert.equal(data.releaseVersion,RELEASE.version);}finally{db.close();}});

test('both header scripts use a validated stage and four-part release version',async()=>{
 const api='/api/menu-badges',badge={};
 assert.doesNotThrow(()=>new Script(RELEASE_SCRIPT));
 assert.doesNotThrow(()=>new Script(sharedHomepageHeaderScript()));
 await updateReleaseBadge(badge,api,RELEASE,async()=>Response.json({stage:'beta',releaseVersion:'1.0.1.0'}));
 assert.equal(badge.textContent,'Open Beta 1.0.1.0');
 const paths=[];
 await updateReleaseBadge(badge,api,RELEASE,async path=>{
  paths.push(path);
  return Response.json(path===api?{stage:'other',releaseVersion:'1.0.1.0'}:{stage:'alpha',version:'1.0.1.2'});
 });
 assert.deepEqual(paths,[api,'/release.json']);
 assert.equal(badge.textContent,'Alpha 1.0.1.2');
 await updateReleaseBadge(badge,api,RELEASE,async()=>Response.json({stage:'alpha',releaseVersion:'1.0.1',version:'1.0.1'}));
 assert.equal(badge.textContent,'Open Beta '+RELEASE.version);
});

test('homepage Trade fallback and shared menu point Equipment and kits to the same route',()=>{
 const homepage=readFileSync(new URL('../web/index.html',import.meta.url),'utf8');
 const kitLinks=[...homepage.matchAll(/<a href="([^"]+)">Equipment & kits<\/a>/g)];
 const entry=MAIN_MENU_GROUPS.Trade.find(([label])=>label==='Equipment & kits');
 assert.equal(kitLinks.length,1);
 assert.equal(kitLinks[0][1],entry[1]);
});
test('a new release supersedes older same-stage badge settings without resetting menu choices',async()=>{
 const db=fixture();
 try{
  const header=(await readMenuBadges(db)).items.map(item=>({...item,badge:'NEW'}));
  await db.prepare('INSERT INTO website_settings(setting_key,setting_value,updated_at) VALUES(?,?,?)').bind('main_menu_badges',JSON.stringify({header,releaseStage:'beta',releaseVersion:'1.0.5.0'}),Date.parse(RELEASE.updatedAt)-1).run();
  const data=await (await createMenuBadges(db)(new Request(origin+'/api/menu-badges'))).json();
  assert.equal(data.releaseVersion,RELEASE.version);
  assert.equal((await readMenuBadges(db)).items[0].badge,'NEW');
 }finally{db.close();}
});
