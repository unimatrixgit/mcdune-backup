import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {clanFaithFixture} from './clan-faith-fixture.mjs';
import {initializeHouseFaith,createHouseFaithLaws,missionaryFaithOutlawed,faithBallotOutcome,createHouseFaithAPI} from '../node/house-faith-laws.mjs';
import {createClanFaith,currentClanFaith} from '../node/clan-faith.mjs';
import {PUBLIC_OFFICES} from '../node/public-government.mjs';
import {STAFF_OFFICE_ACCOUNT_ID} from '../node/organisation-keys.mjs';
import {FAITH_BALLOT_MS,FAITH_LAW_MS} from '../control-panel/public/house-faith-policy.mjs';
async function fixture(){
 const f=await clanFaithFixture();await initializeHouseFaith(f.db);f.db.sqlite.exec('CREATE TABLE site_character_choices(minecraft_uuid TEXT PRIMARY KEY,faction TEXT)');
 const players={};for(const [name,p]of Object.entries(f.people)){const link=await f.db.first('SELECT minecraft_uuid FROM site_game_links WHERE user_id=?',[p.id]);players[name]=randomUUID();await f.db.query('UPDATE site_game_links SET minecraft_uuid=? WHERE user_id=?',[players[name],p.id]);await f.db.query('UPDATE site_clan_members SET minecraft_uuid=? WHERE user_id=?',[players[name],p.id]);await f.db.query("INSERT INTO site_character_choices VALUES(?,'atreides')",[players[name]]);}
 const key=await f.keys.issue({accountId:STAFF_OFFICE_ACCOUNT_ID,keyType:'staff-office-royal',scopeId:'office:atreides',authorize:async()=>true});
 await f.keys.consume({accountId:STAFF_OFFICE_ACCOUNT_ID,keyType:'staff-office-royal',code:key.code,targetId:randomUUID(),requestId:randomUUID(),apply:(tx,{keyId})=>tx.query("INSERT INTO political_office_charters VALUES('atreides','royal',?)",[keyId])});
 const o=PUBLIC_OFFICES.find(o=>o.key==='atreides'),term=randomUUID();await f.db.query("INSERT INTO political_office_terms(id,user_id,kind,faction,office,outcome,starts_at,expires_at) VALUES(?,?,?,?,?,'winner',0,9999999999)",[term,f.people.Ceo.id,o.kind,o.faction,o.office]);
 return{...f,players,term,laws:createHouseFaithLaws(f.db,f.keys,{clock:f.clock}),faith:createClanFaith(f.db,f.keys,{clock:f.clock,isOutlawed:missionaryFaithOutlawed}),proposal:()=>({decisionId:'ATR-FAITH',requestId:randomUUID(),faith:'muad_dib',prohibited:true,confirmed:true}),vote:(ballotId,choice='yes')=>({ballotId,requestId:randomUUID(),choice,confirmed:true})};
}
async function adopt(f,p=f.proposal()){
 await f.laws.propose(f.people.Ceo,p);for(const name of ['Owner','Member','Other'])await f.laws.vote(f.people[name],f.vote(p.requestId));f.setTime(f.clock()+FAITH_BALLOT_MS);await f.laws.reconcile();return p;
}
test('a real personal House ballot gates only future conversions; existing owner consent and election votes are preserved',async()=>{
 const f=await fixture();try{
  const offer=f.offer();await f.faith.offer(f.people.Owner,offer);await f.faith.reply(f.people.Other,f.reply(offer.requestId));
  const p=f.proposal();await f.laws.propose(f.people.Ceo,p);assert.equal((await f.laws.propose(f.people.Ceo,p)).replayed,true);
  assert.equal(await missionaryFaithOutlawed(f.db,f.clan,'muad_dib',f.clock()),false);
  for(const name of ['Owner','Member','Other'])await f.laws.vote(f.people[name],f.vote(p.requestId));
  const open=await f.laws.read(f.people.Owner,'ATR-FAITH');assert.equal(open.ballots[0].tally,null);assert.equal(open.ballots[0].ownVote,'yes');
  f.setTime(1000+FAITH_BALLOT_MS);assert.equal((await f.laws.reconcile()).closed,1);assert.equal((await f.laws.reconcile()).closed,0);
  assert.equal(await missionaryFaithOutlawed(f.db,f.clan,'muad_dib',f.clock()),true);
  assert.equal(await missionaryFaithOutlawed(f.db,f.clan,'veiled_concord',f.clock()),false);
  assert.equal((await currentClanFaith(f.db,f.clan)).faith,'muad_dib');
  await f.db.query("UPDATE site_clans SET home_world='kaiterhof' WHERE id=?",[f.clan]);assert.equal(await missionaryFaithOutlawed(f.db,f.clan,'muad_dib',f.clock()),false);
  const closed=await f.laws.read(f.people.Owner,'ATR-FAITH');assert.equal(closed.ballots[0].tally.yes,3);assert.equal(closed.ballots[0].tally.quorum,3);
  assert.equal((await f.db.first("SELECT COUNT(*) n FROM sqlite_master WHERE type='table' AND name='political_ballots'")).n,0,'referendum does not create candidate votes');
 }finally{f.db.close();}
});
test('outlawed invitations and acceptance issue no conversion, while law expiry and changed mandate restore freedom',async()=>{
 const f=await fixture();try{
  const offer=f.offer();await f.faith.offer(f.people.Owner,offer);await adopt(f);
  const before=(await f.db.first('SELECT COUNT(*) n FROM organisation_keys')).n;
  await assert.rejects(f.faith.reply(f.people.Other,f.reply(offer.requestId)),/outlawed/);
  await assert.rejects(f.faith.offer(f.people.Owner,f.offer()),/outlawed/);
  assert.equal((await f.db.first('SELECT COUNT(*) n FROM organisation_keys')).n,before);
  await f.db.query("UPDATE political_office_terms SET outcome='resigned' WHERE id=?",[f.term]);assert.equal(await missionaryFaithOutlawed(f.db,f.clan,'muad_dib',f.clock()),false);
  await f.db.query("UPDATE political_office_terms SET outcome='winner' WHERE id=?",[f.term]);f.setTime(1000+FAITH_BALLOT_MS+FAITH_LAW_MS);assert.equal(await missionaryFaithOutlawed(f.db,f.clan,'muad_dib',f.clock()),false);
 }finally{f.db.close();}
});
test('eligibility, one linked identity, frozen electorate, strict input and safe vote retries are enforced',async()=>{
 const f=await fixture();try{
  const p=f.proposal();await assert.rejects(f.laws.propose({...f.people.Other,role:'owner'},p),/House holder/);await assert.rejects(f.laws.propose(f.people.Ceo,{...p,world:'arrakis'}),/Review/);
  await f.laws.propose(f.people.Ceo,p);const v=f.vote(p.requestId);await f.laws.vote(f.people.Owner,v);assert.equal((await f.laws.vote(f.people.Owner,v)).replayed,true);
  await assert.rejects(f.laws.vote(f.people.Owner,f.vote(p.requestId)),/already voted/);await assert.rejects(f.laws.vote(f.people.Owner,{...v,choice:'no'}),/reference/);
  await f.db.query("UPDATE site_character_choices SET faction='corrino' WHERE minecraft_uuid=?",[f.players.Member]);await assert.rejects(f.laws.vote(f.people.Member,f.vote(p.requestId)),/current recorded/);
  await f.db.query('UPDATE site_game_links SET minecraft_uuid=? WHERE user_id=?',[f.players.Other,f.people.Member.id]);await assert.rejects(f.laws.vote(f.people.Other,f.vote(p.requestId)),/current recorded/);
  f.setTime(1000+FAITH_BALLOT_MS);await f.laws.reconcile();assert.equal((await f.laws.read(f.people.Owner,'ATR-FAITH')).ballots[0].result,'no_quorum');assert.equal(await missionaryFaithOutlawed(f.db,f.clan,'muad_dib',f.clock()),false);
 }finally{f.db.close();}
});
test('office cooldown survives succession, new law revocation never revives an old prohibition and writes roll back atomically',async()=>{
 const f=await fixture();try{
  await adopt(f);await f.db.query('UPDATE political_office_terms SET user_id=? WHERE id=?',[f.people.Owner.id,f.term]);await assert.rejects(f.laws.propose(f.people.Owner,f.proposal()),/cooldown/);await f.db.query('UPDATE political_office_terms SET user_id=? WHERE id=?',[f.people.Ceo.id,f.term]);
  f.setTime(1000+FAITH_LAW_MS);const p={...f.proposal(),prohibited:false};await adopt(f,p);
  const latest=await f.db.first('SELECT key_id FROM jarvis_house_faith_ballots WHERE request_id=?',[p.requestId]);await f.db.query('UPDATE organisation_keys SET revoked_at=1 WHERE id=?',[latest.key_id]);assert.equal(await missionaryFaithOutlawed(f.db,f.clan,'muad_dib',f.clock()),false);
  f.setTime(1000+2*FAITH_LAW_MS);const count=(await f.db.first('SELECT COUNT(*) n FROM organisation_keys')).n;f.db.sqlite.exec("CREATE TRIGGER reject_faith_ballot BEFORE INSERT ON jarvis_house_faith_ballots BEGIN SELECT RAISE(ABORT,'ballot journal failed');END");await assert.rejects(f.laws.propose(f.people.Ceo,f.proposal()),/journal failed/);assert.equal((await f.db.first('SELECT COUNT(*) n FROM organisation_keys')).n,count);
 }finally{f.db.close();}
});
test('a departed mandate cannot enact a law and the existing strict-majority rule rejects ties',async()=>{
 assert.equal(faithBallotOutcome(4,[{minecraft_uuid:'a',choice:'yes'},{minecraft_uuid:'b',choice:'no'},{minecraft_uuid:'c',choice:'no'}]).result,'not_adopted');assert.equal(faithBallotOutcome(3,[{minecraft_uuid:'a',choice:'yes'},{minecraft_uuid:'b',choice:'no'}]).result,'not_adopted');
 const f=await fixture();try{const p=f.proposal();await f.laws.propose(f.people.Ceo,p);for(const name of ['Owner','Member','Other'])await f.laws.vote(f.people[name],f.vote(p.requestId));await f.db.query("UPDATE political_office_terms SET outcome='resigned' WHERE id=?",[f.term]);f.setTime(1000+FAITH_BALLOT_MS);await f.laws.reconcile();assert.equal((await f.laws.read(f.people.Owner,'ATR-FAITH')).ballots[0].result,'mandate_ended');assert.equal(await missionaryFaithOutlawed(f.db,f.clan,'muad_dib',f.clock()),false);}finally{f.db.close();}
});
test('private API rejects identity and cross-origin overrides without performing a decision',async()=>{
 const f=await fixture();try{const api=createHouseFaithAPI(f.db,f.keys,{service:f.laws,authenticate:async()=>f.people.Ceo,access:async()=>({nodes:['web.menu.game']})}),req=(body,origin='https://cp.dunerealms.com')=>new Request('https://cp.dunerealms.com/api/politics/house-faith',{method:'POST',headers:{origin,'Content-Type':'application/json'},body:JSON.stringify(body)});
 assert.equal((await api(req({action:'propose',...f.proposal()},'https://evil.invalid'))).status,403);assert.equal((await api(req({action:'propose',...f.proposal(),actorId:f.people.Owner.id}))).status,400);assert.equal((await api(req({action:'propose',...f.proposal(),confirmed:false}))).status,400);
 }finally{f.db.close();}
});
