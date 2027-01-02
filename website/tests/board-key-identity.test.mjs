import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {boardFixture} from './board-runtime-fixture.mjs';
import {openBoardKeyRuntime} from '../node/board-key-runtime.mjs';
import {keyedSystemBoardAccess,loadSystemBoardAccess} from '../node/system-board-access.mjs';
import {PUBLIC_OFFICES} from '../node/public-government.mjs';
import {politicalOfficeId} from '../node/political-office-charters.mjs';
const start=f=>openBoardKeyRuntime(f.db,f.keys,{SYSTEM_BOARDS_ENABLED:'1'},{native:f.native,clock:f.now,logger:{warn(){}},authorizeStaff:async()=>true});
test('fresh board identity follows actual membership and scoped overwrite even while native publication is offline',async()=>{
 const f=await boardFixture();try{
  await f.db.query('CREATE TABLE IF NOT EXISTS cp_account_ranks(user_id TEXT,rank_key TEXT)');await f.db.query('CREATE TABLE IF NOT EXISTS site_memorials(user_id TEXT,slug TEXT)');
  const runtime=await start(f);await runtime.drain();
  const read=()=>loadSystemBoardAccess(f.db,f.winner,{clock:f.now});
  const statements=[],query=f.db.query.bind(f.db);f.db.query=async(sql,args)=>{statements.push(sql);return query(sql,args);};
  let actual=await read();assert.equal(statements.some(sql=>sql.includes('d.heir_account_id')),false,'Ordinary page reads must not resolve the global clan/member registry');assert.equal(actual.boardKeyVersion,1);assert.equal(actual.organisations.find(o=>o.id===f.attacker).manage,true);
  const outsider=f.people.Member;await f.db.query("INSERT INTO site_clan_members(clan_id,user_id,clan_role,minecraft_uuid,joined_at) VALUES(?,?,'member',?,?)",[f.attacker,outsider.id,(await f.db.first('SELECT minecraft_uuid FROM site_game_links WHERE user_id=?',[outsider.id])).minecraft_uuid,f.now()]);
  await runtime.delegations.issue(f.winner,{kind:'clan',id:f.attacker,memberId:outsider.id,requestId:randomUUID(),expiresAt:Date.now()+60000,reason:'Leader absence',ticketId:'DEV-411'});
  assert.equal((await read()).organisations.find(o=>o.id===f.attacker).manage,false,'Fresh overwrite must apply before the next publication');
  await f.db.query('DELETE FROM site_clan_members WHERE user_id=? AND clan_id=?',[outsider.id,f.attacker]);
  assert.equal((await read()).organisations.find(o=>o.id===f.attacker).manage,true,'Departure restores the current deed owner');
  await f.db.query('DELETE FROM site_clan_members WHERE user_id=? AND clan_id=?',[f.winner.id,f.attacker]);
  assert.equal((await read()).organisations.some(o=>o.id===f.attacker),false,'An old published roster cannot retain private access');
 }finally{f.db.close();}
});
test('Council board retains current Naib membership without inventing a vacant chair owner',async()=>{
 const f=await boardFixture();try{
  await f.db.query("UPDATE site_clans SET home_world='arrakduin' WHERE id=?",[f.attacker]);
  const runtime=await start(f),result=await runtime.drain();assert.equal(result.sourceFailures,0);
  const office=PUBLIC_OFFICES.find(o=>o.kind==='naib_chair'),id=politicalOfficeId(office.key),board=await runtime.boards.read('politics',id);
  assert.equal(board.desired.source.ownerId,null);assert.equal(board.desired.source.refs.termId,null);assert.deepEqual(board.desired.policy.managers,[]);
  const actual=await keyedSystemBoardAccess(f.db,f.winner,{version:1,inspectAll:false,moderateAll:false,organisations:[]},{clock:f.now});
  const grant=actual.organisations.find(o=>o.kind==='politics'&&o.id===id);assert.equal(grant.read,true);assert.equal(grant.manage,false);
 }finally{f.db.close();}
});
