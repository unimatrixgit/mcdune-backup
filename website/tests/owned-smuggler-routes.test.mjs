import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {companyFixture} from './company-deed-fixture.mjs';
import {initializeClans} from '../control-panel/clans.mjs';
import {createOwnedSmugglerRoutes} from '../node/owned-smuggler-routes.mjs';
import {organisationRuntimeAccess} from '../node/organisation-runtime.mjs';
import {DEFAULT_RANKS,NODES} from '../node/permissions.mjs';
async function fixture(){
 const f=await companyFixture(),owner=f.people.Owner,uuid=randomUUID(),origin=await f.create();let now=1200000;
 await f.db.query('UPDATE site_game_links SET minecraft_uuid=? WHERE user_id=?',[uuid,owner.id]);
 const key=await f.keys.issue({accountId:owner.id,keyType:'character-allegiance',scopeId:'house:'+owner.id+':v1',authorize:async()=>{}});
 f.db.sqlite.exec('CREATE TABLE site_character_choices(user_id TEXT,version INT);CREATE TABLE jarvis_house_selections(account_id TEXT,key_id TEXT);');await f.db.query('INSERT INTO site_character_choices VALUES(?,1)',[owner.id]);await f.db.query('INSERT INTO jarvis_house_selections VALUES(?,?)',[owner.id,key.id]);
 async function company(name){const id=randomUUID();await f.db.query("INSERT INTO corrino_companies(id,slug,name,description,status,founded_by,created_at,updated_at) VALUES(?,?,?,'','active',?,1,1)",[id,name.toLowerCase(),name,owner.id]);await f.db.query("INSERT INTO site_company_deeds(company_id,owner_account_id,created_at,updated_at) VALUES(?,?,1,1)",[id,owner.id]);await f.db.query('INSERT INTO site_company_members VALUES(?,?,1)',[id,owner.id]);return id;}
 async function claim(kind,id,world){const h={id:randomUUID(),worldUuid:randomUUID(),worldName:world,position:{x:8,y:64,z:8}};await f.db.query('INSERT INTO site_claim_registry VALUES(?,?,?,1,1)',[kind,id,JSON.stringify({organisationId:id,source:'minecraft',homeBlock:h,usedChunks:1})]);return h;}
 const target=await company('Target'),unregistered=await company('Unregistered'),oh=await claim('company',origin,'caladan'),th=await claim('company',target,'arrakis'),user={...owner,keyId:key.id,version:1,faction:'atreides'};
 const resolve=async(id,store=f.db)=>{const row=await store.first("SELECT a.id FROM site_accounts a JOIN site_game_links l ON l.user_id=a.id WHERE l.minecraft_uuid=? AND a.password_hash NOT LIKE '!%'",[id]);const k=await store.first('SELECT revoked_at FROM organisation_keys WHERE id=?',[key.id]);return row?.id===owner.id&&k&&k.revoked_at==null?user:null;};
 const routes=createOwnedSmugglerRoutes(f.db,{resolve,clock:()=>now}),input={uuid,sourceWorld:'caladan',origin:{kind:'company',id:origin},target:{kind:'company',id:target},sourceLocation:{worldUuid:oh.worldUuid,position:{x:8.5,y:64,z:8.5},observedAt:now},originHomeBlockId:oh.id,originRevision:1,targetHomeBlockId:th.id,targetRevision:1};
 return {...f,owner,uuid,key,user,origin,target,unregistered,oh,th,routes,input,claim,setTime:v=>now=v};
}
test('actual company owner catalog retains same-world and unregistered rows and current Home Block pins',async()=>{
 const f=await fixture();try{const result=await f.routes.list(f.user,f.input);assert.equal(result.destinations.length,3);assert.equal(result.destinations.find(r=>r.id===f.origin).available,false);assert.equal(result.destinations.find(r=>r.id===f.unregistered).available,false);assert.equal(result.destinations.find(r=>r.id===f.target).available,true);assert.equal((await f.routes.quote(f.user,f.input)).target.homeBlockId,f.th.id);}finally{f.db.close();}
});
test('company management alone does not grant owned-home travel, and stale target revision cannot enter the bank callback',async()=>{
 const f=await fixture();try{await f.db.query('INSERT INTO site_company_members VALUES(?,?,1)',[f.target,f.people.Other.id]);await f.db.query('UPDATE site_company_deeds SET owner_account_id=? WHERE company_id=?',[f.people.Other.id,f.target]);await f.db.query('UPDATE corrino_companies SET ceo_account_id=? WHERE id=?',[f.owner.id,f.target]);let called=false;await assert.rejects(f.routes.withLock(f.user,f.input,'board',async()=>called=true),/own active company/);assert.equal(called,false);await f.db.query('UPDATE site_company_deeds SET owner_account_id=? WHERE company_id=?',[f.owner.id,f.target]);await f.db.query("UPDATE site_claim_registry SET revision=2 WHERE organisation_kind='company' AND organisation_id=?",[f.target]);await assert.rejects(f.routes.withLock(f.user,f.input,'board',async()=>called=true),/Home Block changed/);assert.equal(called,false);}finally{f.db.close();}
});
test('NPC contact is world-, position- and time-bound, and linked character revocation is rechecked under locks',async()=>{
 const f=await fixture();try{for(const sourceLocation of [{...f.input.sourceLocation,worldUuid:randomUUID()},{...f.input.sourceLocation,position:{x:1000,y:64,z:1000}},{...f.input.sourceLocation,observedAt:1}])await assert.rejects(f.routes.quote(f.user,{...f.input,sourceLocation}),/Reopen the Navigator/);await f.db.query('UPDATE organisation_keys SET revoked_at=1 WHERE id=?',[f.key.id]);await assert.rejects(f.routes.withLock(f.user,f.input,'board',async()=>assert.fail('No bank callback allowed')),/character changed/);}finally{f.db.close();}
});
test('original clan deed ownership participates in the same catalog without adding a clan or changing membership',async()=>{
 const f=await fixture();try{f.db.sqlite.exec('DROP TABLE site_clan_members;DROP TABLE site_clans;');await initializeClans(f.db,{mysql:false});const id=randomUUID();await f.db.query("INSERT INTO site_clans(id,name,name_key,tag,description,owner_id,home_world,created_at,updated_at) VALUES(?,'Clan','clan','CLAN','',?,'arrakduin',1,1)",[id,f.owner.id]);await f.db.query("INSERT INTO site_clan_members(user_id,minecraft_uuid,clan_id,clan_role,joined_at) VALUES(?,?,?,'owner',1)",[f.owner.id,f.uuid,id]);await f.db.query('INSERT INTO site_clan_deeds(clan_id,updated_at) VALUES(?,1)',[id]);await f.claim('clan',id,'arrakis');const result=await f.routes.list(f.user,f.input);assert.equal(result.destinations.length,4);assert.equal(result.destinations.find(r=>r.kind==='clan'&&r.id===id).available,true);let entered=false;await f.routes.withLock(f.user,{...f.input,target:{kind:'clan',id},targetHomeBlockId:result.destinations.find(r=>r.id===id).homeBlockId},'board',async()=>{entered=true;});assert.equal(entered,true);assert.equal((await f.db.first('SELECT COUNT(*) n FROM site_clan_members')).n,1);}finally{f.db.close();}
});

test('all identity, key, deed and claim locking reads precede the first consistent read',async()=>{
 const f=await fixture();try{
  const reads=[],base=f.db,tracked={...base,transaction:work=>base.transaction(tx=>work({...tx,query:async(sql,args)=>{reads.push(sql);return tx.query(sql,args);},first:async(sql,args)=>{reads.push(sql);return tx.first(sql,args);}}))};
  const routes=createOwnedSmugglerRoutes(tracked,{clock:()=>1200000,resolve:async()=>{
   assert.ok(reads.some(s=>s.includes('FROM organisation_keys')&&s.endsWith('FOR SHARE')));
   assert.equal(reads.filter(s=>s.includes('FROM site_claim_registry')&&s.endsWith('FOR SHARE')).length,2);
   assert.equal(reads.filter(s=>s.includes('FROM site_company_deeds')&&s.endsWith('FOR SHARE')).length,2);
   assert.ok(reads.every(s=>s.endsWith('FOR SHARE')),'No earlier consistent read may freeze a stale snapshot');
   return f.user;
  }});
  let entered=false;await routes.withLock(f.user,f.input,'board',async()=>{entered=true;});assert.equal(entered,true);
 }finally{f.db.close();}
});

test('activated organisation permissions resolve on the held route snapshot without another pooled reader',async()=>{
 const f=await fixture();try{
  f.db.organisationAccessEnabled=true;f.db.readSnapshot=async()=>assert.fail('Must not open a second pooled snapshot');
  f.db.sqlite.exec('CREATE TABLE org_control_principals(user_id TEXT,principal_kind TEXT);CREATE TABLE org_assignments(id TEXT,user_id TEXT,scope_type TEXT,scope_key TEXT,role_key TEXT,status TEXT,starts_at INT,ends_at INT);CREATE TABLE org_role_policies(scope_type TEXT,scope_key TEXT,role_key TEXT,permissions_json TEXT,version INT);');
  await f.routes.withLock(f.user,f.input,'board',async(ctx,user,reader)=>{
   assert.equal(reader.organisationAccessEnabled,true);
   assert.equal(await reader.readSnapshot(snapshot=>snapshot),reader);
   const access=await organisationRuntimeAccess(reader,user,{registry:NODES,basicRank:DEFAULT_RANKS[0],legacyRanks:[],clock:()=>1200000});
   assert.ok(access.nodes.includes('web.bank.personal.view'));assert.ok(!access.nodes.includes('web.bank.staff.manage'));
  });
 }finally{f.db.close();}
});
