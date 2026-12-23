import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';import {LocalD1} from './d1-adapter.mjs';
import {initializeClans,createClans} from '../control-panel/clans.mjs';import {initializeClanDeeds,appointClanDynasty,clanDeedAuthority,clanDeedOperators} from '../node/clan-deeds.mjs';import {createPublicClans} from '../node/public-clans.mjs';import {formatDuneDate} from '../control-panel/public/dune-date.mjs';
async function fixture(){
 const db=new LocalD1('CREATE TABLE site_accounts(id TEXT PRIMARY KEY,username TEXT,display_name TEXT,role TEXT);CREATE TABLE site_game_links(user_id TEXT,minecraft_uuid TEXT);CREATE TABLE account_audit(id TEXT PRIMARY KEY,actor_id TEXT,action TEXT,details TEXT,created_at BIGINT);');await initializeClans(db,{mysql:false});
 const root=randomUUID(),child=randomUUID(),other=randomUUID(),users={};for(const name of ['Ruler','Daughter','Partner','Unrelated']){const id=randomUUID();users[name]={id,username:name};db.sqlite.prepare("INSERT INTO site_accounts(id,username,role) VALUES(?,?,'player')").run(id,name);db.sqlite.prepare('INSERT INTO site_game_links VALUES(?,?)').run(id,id);}
 for(const [id,name,owner]of [[root,'ROOT','Ruler'],[child,'CHILD','Daughter'],[other,'OTHER','Unrelated']])db.sqlite.prepare('INSERT INTO site_clans(id,name,name_key,tag,description,home_world,owner_id,created_at,updated_at) VALUES(?,?,?,?,?,?,?,?,?)').run(id,name,name.toLowerCase(),name,'Public introduction','kaladam',users[owner].id,Date.parse('2026-11-17T00:00:00Z'),1);
 for(const [name,id,role]of [['Ruler',root,'owner'],['Daughter',child,'owner'],['Partner',root,'member'],['Unrelated',other,'owner']])db.sqlite.prepare('INSERT INTO site_clan_members VALUES(?,?,?,?,1)').run(users[name].id,users[name].id,id,role);
 await initializeClanDeeds(db,{mysql:false});db.sqlite.prepare('UPDATE site_clan_deeds SET parent_clan_id=? WHERE clan_id=?').run(root,child);db.sqlite.prepare("INSERT INTO site_clan_charters VALUES(?,?,?,'royal',1)").run(root,users.Ruler.id,randomUUID());
 return {db,root,child,other,users,appoint:(role,name,version=1)=>appointClanDynasty(db,users.Ruler,root,{role,candidate:name,version,confirmed:true}),close:()=>db.close()};
}
test('daughter leader can be Heir without moving clan or changing a membership rank; Consort gets no extra rights',async()=>{const f=await fixture();try{
 await f.appoint('heir','Daughter');await f.appoint('consort','Partner',2);assert.equal((await clanDeedAuthority(f.db,f.users.Daughter.id,f.root)).canManage,true);assert.equal((await clanDeedAuthority(f.db,f.users.Partner.id,f.root)).canManage,false);
 assert.equal(f.db.sqlite.prepare('SELECT clan_role FROM site_clan_members WHERE user_id=?').get(f.users.Daughter.id).clan_role,'owner');assert.equal(f.db.sqlite.prepare('SELECT clan_id FROM site_clan_members WHERE user_id=?').get(f.users.Daughter.id).clan_id,f.child);
 const operators=await clanDeedOperators(f.db);assert(operators.get(f.root).includes(f.users.Daughter.id));assert(!operators.get(f.root).includes(f.users.Partner.id));
 const api=createClans(f.db,{authenticate:async()=>f.users.Daughter,access:async()=>({nodes:['web.menu.game']})});const response=await api(new Request('https://cp.dunerealms.com/api/clans',{method:'POST',headers:{origin:'https://cp.dunerealms.com','Content-Type':'application/json'},body:JSON.stringify({action:'motd',clanId:f.root,version:1,message:'Heir message'})}));assert.equal(response.status,200);
}finally{f.close();}});
test('appointments reject unrelated members, unauthorised actors, Basic heirs and stale changes',async()=>{const f=await fixture();try{
 await assert.rejects(f.appoint('heir','Unrelated'),e=>e.status===400);await f.appoint('heir','Daughter');await assert.rejects(f.appoint('consort','Partner'),e=>e.status===409);await assert.rejects(appointClanDynasty(f.db,f.users.Partner,f.root,{role:'heir',candidate:'Daughter',version:2,confirmed:true}),e=>e.status===403);
 f.db.sqlite.prepare("UPDATE site_clan_charters SET charter_kind='basic' WHERE clan_id=?").run(f.root);assert.equal((await clanDeedAuthority(f.db,f.users.Daughter.id,f.root)).canManage,false);await assert.rejects(f.appoint('heir','Daughter',2),e=>e.status===403);
}finally{f.close();}});
test('leaving and rejoining does not revive a prior Heir grant; failed audits roll back appointment',async()=>{const f=await fixture();try{
 await f.appoint('heir','Daughter');f.db.sqlite.prepare('UPDATE site_clan_members SET joined_at=2 WHERE user_id=?').run(f.users.Daughter.id);assert.equal((await clanDeedAuthority(f.db,f.users.Daughter.id,f.root)).canManage,false);
 f.db.sqlite.exec("CREATE TRIGGER fail_deed_audit BEFORE INSERT ON account_audit BEGIN SELECT RAISE(ABORT,'audit unavailable');END;");await assert.rejects(f.appoint('consort','Partner',2),/audit unavailable/);assert.equal(f.db.sqlite.prepare('SELECT consort_account_id FROM site_clan_deeds WHERE clan_id=?').get(f.root).consort_account_id,null);
}finally{f.close();}});
test('public clan projection exposes only public deed cards and uses the agreed Dune display date',async()=>{const f=await fixture();try{
 await f.appoint('heir','Daughter');const response=await createPublicClans(f.db)(new Request('https://www.dunerealms.com/api/public/clans/ROOT'));assert.equal(response.status,200);const data=await response.json();assert.equal(data.deed.heir.username,'Daughter');assert.equal(data.titles.owner,'Duke / Duchess');assert(!JSON.stringify(data).includes(f.users.Daughter.id));assert(!JSON.stringify(data).includes('password'));assert.equal(formatDuneDate(Date.parse('2026-11-17T00:00:00Z')),'17.11.10,191 A.G.');
}finally{f.close();}});
test('a Consort from an independent clan is honorary and never becomes a deed operator',async()=>{const f=await fixture();try{
 await f.appoint('consort','Unrelated');const publicData=await (await createPublicClans(f.db)(new Request('https://www.dunerealms.com/api/public/clans/ROOT'))).json();assert.equal(publicData.deed.consort.username,'Unrelated');assert.equal((await clanDeedAuthority(f.db,f.users.Unrelated.id,f.root)).canManage,false);assert(!(await clanDeedOperators(f.db)).get(f.root).includes(f.users.Unrelated.id));
}finally{f.close();}});

test('specialist kit rights do not grant clan management and expire on leaving and rejoining',async()=>{
 const f=await fixture();try{
  const {clanKitAuthority,clanWarAuthority}=await import('../node/clan-deeds.mjs');await f.appoint('arms','Partner');
  assert.equal((await clanKitAuthority(f.db,f.users.Partner.id,f.root)).canGenerate,true);assert.equal((await clanWarAuthority(f.db,f.users.Partner.id,f.root)).canManageWar,true);
  assert.equal((await clanDeedAuthority(f.db,f.users.Partner.id,f.root)).canManage,false);
  const data=await (await createPublicClans(f.db)(new Request('https://www.dunerealms.com/api/public/clans/ROOT'))).json();assert.equal(data.deed.arms.username,'Partner');
  await assert.rejects(f.appoint('arms','Unrelated',2),e=>e.status===400);
  f.db.sqlite.prepare('UPDATE site_clan_members SET joined_at=2 WHERE user_id=?').run(f.users.Partner.id);
  assert.equal((await clanKitAuthority(f.db,f.users.Partner.id,f.root)).canGenerate,false);
 }finally{f.close();}
});

test('Imperial Envoy receives clan-election delegation without owner, kit or personal voting powers',async()=>{
 const f=await fixture();try{const {clanElectionAuthority,clanKitAuthority}=await import('../node/clan-deeds.mjs');await f.appoint('envoy','Partner');
 const rights=await clanElectionAuthority(f.db,f.users.Partner.id,f.root);assert.equal(rights.canManageClanElections,true);assert.equal(rights.canCastOthersPersonalVotes,false);assert.equal((await clanDeedAuthority(f.db,f.users.Partner.id,f.root)).canManage,false);assert.equal((await clanKitAuthority(f.db,f.users.Partner.id,f.root)).canGenerate,false);
 const data=await (await createPublicClans(f.db)(new Request('https://www.dunerealms.com/api/public/clans/ROOT'))).json();assert.equal(data.deed.envoy.username,'Partner');assert.equal(data.titles.envoy,'Imperial Envoy');
 await assert.rejects(f.appoint('envoy','Unrelated',2),e=>e.status===400);f.db.sqlite.prepare('UPDATE site_clan_members SET joined_at=2 WHERE user_id=?').run(f.users.Partner.id);assert.equal((await clanElectionAuthority(f.db,f.users.Partner.id,f.root)).canManageClanElections,false);
 }finally{f.close();}
});


test('client switcher follows current deeds while preserving local private membership',async()=>{
 const f=await fixture();try{
  const {createClanWorkspace}=await import('../node/clan-workspace.mjs');
  const {ownClanMailbox}=await import('../node/internal-mail-clans.mjs');
  let actor=f.users.Ruler;
  const api=createClanWorkspace(f.db,{authenticate:async()=>actor,access:async()=>({nodes:['web.menu.game']})});
  const call=id=>api(new Request('https://cp.dunerealms.com/api/clans/workspace'+(id?'?clan='+id:'')));
  let response=await call(f.child);assert.equal(response.status,200);
  let data=await response.json(),child=data.clans.find(c=>c.id===f.child);
  assert.equal(data.selected,f.child);assert.equal(child.controlMode,'parent');assert.deepEqual(child.capabilities,{manage:true,boards:false,mail:false,politics:false});
  assert.equal(await ownClanMailbox(f.db,actor,f.child),null);
  actor=f.users.Daughter;data=await(await call(f.child)).json();child=data.clans.find(c=>c.id===f.child);
  assert.equal(child.capabilities.boards,true);assert.equal(child.capabilities.mail,true);assert.equal(child.capabilities.politics,false);
  assert.equal((await ownClanMailbox(f.db,actor,f.child)).id,f.child);
  f.db.sqlite.prepare('UPDATE site_clan_deeds SET parent_clan_id=NULL WHERE clan_id=?').run(f.child);
  data=await(await call(f.child)).json();assert.equal(data.clans.find(c=>c.id===f.child).capabilities.politics,true);
  actor=f.users.Ruler;assert.equal((await call(f.child)).status,404);
 }finally{f.close();}
});


test('mother casts each clan entitlement once; client cannot cast and deed changes revoke access',async()=>{
 const f=await fixture();try{
  const {ballotSchema,castBallot}=await import('../control-panel/election-ballots.mjs');
  const {clanDelegateChoices}=await import('../node/clan-voting-authority.mjs');
  for(const sql of ballotSchema)f.db.sqlite.exec(sql.replace(/ ENGINE=InnoDB/g,'').replace(/UNIQUE KEY \w+\(/g,'UNIQUE('));
  f.db.sqlite.exec('CREATE TABLE political_election_rounds(id TEXT,kind TEXT,faction TEXT,election_start INTEGER,status TEXT,opens_at INTEGER,closes_at INTEGER);CREATE TABLE political_round_candidates(round_id TEXT,application_id TEXT);CREATE TABLE political_applications(id TEXT,kind TEXT,faction TEXT,election_start INTEGER,status TEXT,user_id TEXT);');
  const start='2026-11-15T15:00:00.000Z',now=Date.parse(start)+1000,round=randomUUID(),candidate=randomUUID();
  f.db.sqlite.prepare('INSERT INTO political_election_rounds VALUES(?,?,?,?,?,?,?)').run(round,'clan_delegate','clans',Date.parse(start),'open',Date.parse(start),Date.parse(start)+10800000);
  f.db.sqlite.prepare('INSERT INTO political_round_candidates VALUES(?,?)').run(round,candidate);
  f.db.sqlite.prepare('INSERT INTO political_applications VALUES(?,?,?,?,?,?)').run(candidate,'clan_delegate','clans',Date.parse(start),'submitted',f.users.Ruler.id);
  const execute=async(sql,args=[])=>{sql=sql.replace(/ FOR (UPDATE|SHARE)/g,'').replace('ON DUPLICATE KEY UPDATE player_uuid=VALUES(player_uuid)','ON CONFLICT(player_uuid,round_id) DO NOTHING');const q=f.db.sqlite.prepare(sql);return[q.columns().length?q.all(...args):q.run(...args)];};
  f.db.batch=async statements=>{f.db.sqlite.exec('BEGIN');try{const results=[];for(const s of statements)results.push(await s.run({execute}));f.db.sqlite.exec('COMMIT');return results;}catch(error){f.db.sqlite.exec('ROLLBACK');throw error;}};
  const args=(actor,clanId,requestId=randomUUID())=>({actor,context:{clanId,clanLeader:true,linked:true,playerUuid:actor.id,faction:'atreides'},input:{kind:'clan_delegate',start,roundId:round,requestId,confirmed:true,allocations:[{applicationId:candidate,votes:1}]},now,clock:()=>now});
  assert.deepEqual((await clanDelegateChoices(f.db,f.users.Ruler.id)).map(c=>c.id).sort(),[f.root,f.child].sort());
  assert.equal((await clanDelegateChoices(f.db,f.users.Daughter.id)).length,0);
  await assert.rejects(castBallot(f.db,args(f.users.Daughter,f.child)),/political authority/);
  const child=args(f.users.Ruler,f.child);assert.equal((await castBallot(f.db,child)).remaining,0);assert.equal((await castBallot(f.db,child)).created,false);
  await assert.rejects(castBallot(f.db,args(f.users.Ruler,f.child)));
  assert.equal((await castBallot(f.db,args(f.users.Ruler,f.root))).created,true);
  assert.equal(f.db.sqlite.prepare('SELECT COUNT(*) n FROM political_clan_votes').get().n,2);
  // The same request cannot be reused to cast another clan entitlement.
  await assert.rejects(castBallot(f.db,args(f.users.Ruler,f.root,child.input.requestId)),/Submission identifier/);
  f.db.sqlite.prepare('UPDATE site_clan_deeds SET parent_clan_id=NULL WHERE clan_id=?').run(f.child);
  await assert.rejects(castBallot(f.db,child),/political authority/);
  assert.equal((await clanDelegateChoices(f.db,f.users.Daughter.id))[0].id,f.child);
  await assert.rejects(castBallot(f.db,args(f.users.Daughter,f.child)));
  assert.equal(f.db.sqlite.prepare('SELECT COUNT(*) n FROM political_ballots').get().n,2);
 }finally{f.close();}
});
