import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {BankFixture} from './postbank-fixture.mjs';
import {NAIB_COUNCIL_SCHEMA,COUNCIL_PROPOSAL_COOLDOWN_MS,createNaibCouncil,councilOutcome} from '../node/naib-council.mjs';
import {currentNaib} from '../node/naib-membership.mjs';
import {createNaibCouncilAPI} from '../node/naib-council-api.mjs';
import {validateCandidature,voteCapacity,electionScope,electionDates} from '../control-panel/public/election-rules.mjs';
import {appointPoliticalInTransaction} from '../node/political-appointments.mjs';
import {applicationSchema,submitApplication} from '../control-panel/election-applications.mjs';
import {roundSchema,openFirstRound,finalizeRound} from '../control-panel/election-rounds.mjs';
import {ballotSchema,castBallot} from '../control-panel/election-ballots.mjs';
import {officeLedgerSchema,reconcileOfficeResult} from '../control-panel/election-office-ledger.mjs';
import {POLITICAL_SUCCESSION_SCHEMA} from '../node/political-succession.mjs';
import {reconcileNaibChairs} from '../node/naib-council.mjs';
async function fixture(){
 const db=new BankFixture();for(const sql of NAIB_COUNCIL_SCHEMA)await db.query(sql.replace(/ ENGINE=InnoDB DEFAULT CHARSET=utf8mb4/g,''));
 db.sqlite.exec(`CREATE TABLE site_accounts(id TEXT PRIMARY KEY,username TEXT,display_name TEXT,password_hash TEXT,role TEXT);
 CREATE TABLE site_game_links(user_id TEXT PRIMARY KEY,minecraft_uuid TEXT);
 CREATE TABLE site_clans(id TEXT PRIMARY KEY,name TEXT,tag TEXT,owner_id TEXT,active INT,home_world TEXT);
 CREATE TABLE site_clan_members(clan_id TEXT,user_id TEXT,clan_role TEXT,minecraft_uuid TEXT);`);
 for(const sql of [...applicationSchema,...roundSchema,...ballotSchema,...officeLedgerSchema,...POLITICAL_SUCCESSION_SCHEMA])await db.query(sql.replace(/ ENGINE=InnoDB(?: DEFAULT CHARSET=utf8mb4)?/g,'').replace(/UNIQUE KEY \w+\s*\(/g,'UNIQUE('));
 const people=Array.from({length:6},(_,i)=>({id:randomUUID(),username:'naib'+i,clan:randomUUID(),player:randomUUID()}));
 for(const [i,p]of people.entries()){await db.query("INSERT INTO site_accounts VALUES(?,?,?,'hash','player')",[p.id,p.username,p.username]);await db.query('INSERT INTO site_game_links VALUES(?,?)',[p.id,p.player]);if(i<4){await db.query('INSERT INTO site_clans VALUES(?,?,?,?,1,?)',[p.clan,'Sietch '+i,'ST'+i,p.id,i===3?'kaladam':'arrakduin']);await db.query("INSERT INTO site_clan_members VALUES(?,?,'owner',?)",[p.clan,p.id,p.player]);}}
 const central={query:db.query.bind(db),transaction:db.transaction.bind(db),batch:statements=>db.transaction(async tx=>{const results=[];for(const statement of statements)results.push(await statement.run({execute:async(sql,args)=>[await tx.query(sql.replace(/ FOR SHARE/g,''),args)]}));return results;})};let now=1000;const service=createNaibCouncil(central,{clock:()=>now});return{db,central,service,people,setTime:v=>now=v,close:()=>db.close()};
}
const proposal=()=>({requestId:randomUUID(),kind:'decision',title:'Water reserves',message:'Preserve our water reserves for the sietches.',confirmed:true});

test('proposal cooldown follows the sietch, permits independent seats and allows exact safe retries',async()=>{
 const f=await fixture();try{
  const [a,b,,,heir]=f.people,input=proposal();
  const attempts=await Promise.allSettled([f.service.propose(a,input),f.service.propose(a,proposal())]);
  assert.equal(attempts.filter(r=>r.status==='fulfilled').length,1);
  assert.equal(attempts.find(r=>r.status==='rejected').reason.status,409);
  assert.equal((await f.service.propose(a,input)).replayed,true);
  let view=await f.service.context(a);assert.equal(view.proposalKinds.find(p=>p.kind==='decision').canPropose,false);
  assert.equal(view.proposalKinds.find(p=>p.kind==='decision').cooldownUntil,1000+COUNCIL_PROPOSAL_COOLDOWN_MS);
  await f.service.propose(b,proposal());
  await f.db.query('UPDATE site_clans SET owner_id=? WHERE id=?',[heir.id,a.clan]);
  await f.db.query('UPDATE site_clan_members SET user_id=?,minecraft_uuid=? WHERE clan_id=?',[heir.id,heir.player,a.clan]);
  await assert.rejects(()=>f.service.propose(heir,proposal()),e=>e.status===409&&/cooldown/.test(e.message));
  assert.equal((await f.service.context(a)).proposalKinds.length,0);
  assert.equal((await f.service.context(heir)).proposalKinds.find(p=>p.kind==='decision').canPropose,false);
  f.setTime(1000+COUNCIL_PROPOSAL_COOLDOWN_MS);
  await f.service.propose(heir,proposal());
  assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_council_dossiers')).n,3);
 }finally{f.close();}
});

test('Imperial Peace wait is Council-wide and legacy proposals remain on cooldown',async()=>{
 const f=await fixture();try{
  const [a,b]=f.people,input={...proposal(),kind:'imperial-peace'};
  await f.service.propose(a,input);
  await assert.rejects(()=>f.service.propose(b,{...proposal(),kind:'imperial-peace'}),e=>e.status===409);
  await f.service.propose(b,proposal());
  await f.db.query('DELETE FROM jarvis_council_proposal_locks');
  assert.equal((await f.service.context(a)).proposalKinds.find(p=>p.kind==='imperial-peace').canPropose,false);
  await assert.rejects(()=>f.service.propose(b,{...proposal(),kind:'imperial-peace'}),e=>e.status===409);
  await assert.rejects(()=>f.service.propose(b,proposal()),e=>e.status===409);
  assert.equal((await f.service.propose(a,input)).replayed,true);
 }finally{f.close();}
});
test('Council uses only active Arrakduin owners; ownership transfer cannot manufacture a second sietch vote',async()=>{
 const f=await fixture();try{
  const [a,b,,outsider,replacement]=f.people;assert.equal((await f.service.context(a)).seats.length,3);assert.equal(await currentNaib(f.central,outsider.id),null);
  const input=proposal(),d=await f.service.propose(a,input);assert.equal((await f.service.propose(a,input)).replayed,true);await assert.rejects(()=>f.service.propose(a,{...input,title:'Changed'}),e=>e.status===409);
  await assert.rejects(()=>f.service.vote(outsider,{dossierId:d.id,choice:'yes',confirmed:true}),e=>e.status===403);
  await f.service.vote(a,{dossierId:d.id,choice:'yes',confirmed:true});assert.equal((await f.service.vote(a,{dossierId:d.id,choice:'yes',confirmed:true})).replayed,true);
  await f.db.query('UPDATE site_clans SET owner_id=? WHERE id=?',[replacement.id,a.clan]);await f.db.query('UPDATE site_clan_members SET user_id=?,minecraft_uuid=? WHERE clan_id=?',[replacement.id,replacement.player,a.clan]);
  await assert.rejects(()=>f.service.vote(a,{dossierId:d.id,choice:'yes',confirmed:true}),e=>e.status===403);await assert.rejects(()=>f.service.vote(replacement,{dossierId:d.id,choice:'no',confirmed:true}),e=>e.status===409);
  const open=await f.service.context(b);assert.equal(open.dossiers[0].tally,null,'individual choices and aggregate totals are withheld while open');assert.equal(open.dossiers[0].ownVote,null);
  await f.service.vote(b,{dossierId:d.id,choice:'yes',confirmed:true});f.setTime(86401000);assert.equal((await f.service.reconcile()).closed,1);assert.equal((await f.service.reconcile()).closed,0);
  const closed=await f.service.context(b);assert.equal(closed.dossiers[0].result,'yes');assert.equal(closed.dossiers[0].tally.quorum,2);assert.equal((await f.db.first("SELECT COUNT(*) n FROM jarvis_council_events WHERE event_type='decision_recorded'")).n,1);
 }finally{f.close();}
});
test('Council requires quorum and a strict majority; Imperial Peace is diplomacy, not Imperial control',async()=>{
 assert.equal(councilOutcome('decision',4,[{clan_id:'a',choice:'yes'},{clan_id:'b',choice:'yes'}]).result,'no_quorum');
 assert.equal(councilOutcome('decision',3,[{clan_id:'a',choice:'yes'},{clan_id:'b',choice:'no'}]).result,'not_adopted');
 assert.equal(councilOutcome('imperial-peace',3,[{clan_id:'a',choice:'negotiate'},{clan_id:'b',choice:'negotiate'}]).result,'negotiate');
 assert.throws(()=>councilOutcome('decision',3,[{clan_id:'a',choice:'yes'},{clan_id:'a',choice:'yes'}]));
 const f=await fixture();try{const emperor=f.people[5];await f.db.query("INSERT INTO political_office_terms(id,user_id,kind,faction,office,outcome,starts_at,expires_at,election_start,round_id,streak) VALUES(?,?,'imperial','imperium','emperor','winner',0,100000000,0,?,1)",[randomUUID(),emperor.id,randomUUID()]);await assert.rejects(()=>f.service.propose(emperor,proposal()),e=>e.status===403);const d=await f.service.propose(emperor,{...proposal(),kind:'imperial-peace'});await assert.rejects(()=>f.service.vote(emperor,{dossierId:d.id,choice:'accept',confirmed:true}),e=>e.status===403);assert.equal((await f.service.context(emperor)).powersAvailable,false);
  await assert.rejects(()=>appointPoliticalInTransaction({query:async()=>[{id:randomUUID(),user_id:emperor.id,expires_at:100000}]},emperor,{userId:f.people[0].id,requestId:randomUUID(),title:'Imperial overseer',type:'house-liaison',officeKey:'emperor',targetKind:'politics',targetId:'arrakis',expiresAt:50000},{clock:()=>1000}),e=>e.status===403&&/independent/.test(e.message));
 }finally{f.close();}
});
test('chair follows the existing candidature, ballot, result and deed flow; losing the sietch ends the office and queues succession once',async()=>{
 const f=await fixture();try{
  const [owner,other]=f.people,start='2026-12-13T15:00:00.000Z',opens=Date.parse(start),before=opens-86400000,context={linked:true,naib:true,clanId:owner.clan,playerUuid:owner.player,faction:'arrakis'};
  const app=await submitApplication(f.central,{actor:owner,context,input:{kind:'naib_chair',start,accepted:true,motivation:'A fair Council for all sietches and their water.'},now:before,clock:()=>before});
  const round=await openFirstRound(f.central,{kind:'naib_chair',faction:'arrakis',start,now:opens});
  const input={kind:'naib_chair',start,roundId:round.id,requestId:randomUUID(),confirmed:true,allocations:[{applicationId:app.id,votes:1}]};
  await castBallot(f.central,{actor:owner,context,input,now:opens+1,clock:()=>opens+1});await assert.rejects(()=>castBallot(f.central,{actor:owner,context,input:{...input,requestId:randomUUID()},now:opens+2,clock:()=>opens+2}));
  const closed=opens+10800000;await finalizeRound(f.central,{roundId:round.id,now:closed});const term=await reconcileOfficeResult(f.central,{roundId:round.id,now:closed});assert.equal(term.office,'naib_chair');assert.equal(term.userId,owner.id);assert.equal(term.faction,'arrakis');
  await f.db.query('UPDATE site_clans SET owner_id=? WHERE id=?',[other.id,owner.clan]);
  assert.equal((await reconcileNaibChairs(f.central,{clock:()=>closed+1})).ended,1);assert.equal((await reconcileNaibChairs(f.central,{clock:()=>closed+2})).ended,0);assert.equal((await f.db.first('SELECT outcome FROM political_office_terms WHERE id=?',[term.id])).outcome,'ineligible');assert.equal((await f.db.first('SELECT COUNT(*) n FROM political_succession_flows')).n,1);
 }finally{f.close();}
});

test('Church candidatures complete the shared application, ballot and Doci office deed flow',async()=>{const f=await fixture();try{
 const [candidate,voter]=f.people,start='2026-12-13T15:00:00.000Z',opens=Date.parse(start),before=opens-86400000,context={linked:true,playerUuid:candidate.player,faction:'atreides'},application=await submitApplication(f.central,{actor:candidate,context,input:{kind:'church',start,accepted:true,motivation:'Represent the faithful without changing their House or family.'},now:before,clock:()=>before});assert.match(application.publicId,/^APP-FTH-/);
 const round=await openFirstRound(f.central,{kind:'church',faction:'muad_dib',start,now:opens}),input={kind:'church',start,roundId:round.id,requestId:randomUUID(),confirmed:true,allocations:[{applicationId:application.id,votes:1}]};await castBallot(f.central,{actor:voter,context:{linked:true,playerUuid:voter.player,faction:'harkonnen'},input,now:opens+1,clock:()=>opens+1});const closed=opens+10800000;await finalizeRound(f.central,{roundId:round.id,now:closed});const term=await reconcileOfficeResult(f.central,{roundId:round.id,now:closed});assert.equal(term.office,'doci');assert.equal(term.kind,'church');assert.equal(term.faction,'muad_dib');assert.equal(term.userId,candidate.id);assert.equal((await f.db.first('SELECT COUNT(*) n FROM political_office_terms')).n,1);
 }finally{f.close();}});
test('chair candidatures and vote capacity require a current Naib context without changing Fremen leadership',()=>{
 const now=Date.parse('2026-11-18T00:00:00Z'),input={kind:'naib_chair',start:electionDates('naib_chair',now,1)[0],motivation:'Represent every sietch fairly in the Council.',accepted:true};
 assert.throws(()=>validateCandidature(input,{linked:true,clanId:randomUUID()},now),/ownership/);
 assert.equal(validateCandidature(input,{linked:true,naib:true,clanId:randomUUID()},now).faction,'arrakis');assert.equal(voteCapacity('naib_chair',{linked:true}),0);assert.equal(voteCapacity('naib_chair',{naib:true,clanId:randomUUID()}),1);assert.equal(electionScope('house',{faction:'fremen'}),'fremen');
});
test('Council API rejects forged origins, identity overrides and unconfirmed writes',async()=>{
 const f=await fixture();try{const actor=f.people[0],api=createNaibCouncilAPI(f.central,{}, {service:f.service,authenticate:async()=>actor,access:async()=>({nodes:['web.menu.game']})});const request=(path,origin='https://cp.dunerealms.com',body=proposal())=>new Request('https://cp.dunerealms.com'+path,{method:'POST',headers:{origin,'content-type':'application/json'},body:JSON.stringify(body)});
 assert.equal((await api(request('/api/politics/naibs/propose','https://evil.invalid'))).status,403);assert.equal((await api(request('/api/politics/naibs/propose?user=someone'))).status,400);assert.equal((await api(request('/api/politics/naibs/propose',undefined,{...proposal(),confirmed:false}))).status,400);assert.equal((await api(request('/api/politics/naibs/propose'))).status,201);
 }finally{f.close();}
});
