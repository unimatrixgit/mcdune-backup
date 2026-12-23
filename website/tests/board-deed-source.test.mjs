import test from 'node:test';import assert from 'node:assert/strict';
import {companyFixture} from './company-deed-fixture.mjs';
import {createBoardDeedResolver} from '../node/board-deed-source.mjs';
import {politicalOfficeId} from '../node/political-office-charters.mjs';
import {initializeBoardStates,createBoardStateKeys} from '../node/board-state-keys.mjs';
import {initializeBoardDelegations,createBoardDelegations} from '../node/board-control-delegation.mjs';

test('political native snapshot reads never request write locks; board-key writes retain their lock',async()=>{
 const queries=[],term={id:crypto.randomUUID(),user_id:crypto.randomUUID(),expires_at:9999999999999},key=crypto.randomUUID();let allowLocks=false;
 const store={query:async(sql)=>{queries.push(sql);if(!allowLocks&&/FOR UPDATE/.test(sql))throw Error('Read-only transaction');if(sql.includes('FROM political_office_charters'))return [{staff_key_id:key}];if(sql.startsWith('SELECT id FROM political_office_terms'))return [{id:term.id}];if(sql.startsWith('SELECT * FROM political_office_terms'))return [term];if(sql.includes('FROM political_appointment_deeds'))return [];throw Error('Unexpected query');}};
 const view=await createBoardDeedResolver(store,{readOnly:true})(store,'politics',politicalOfficeId('emperor'));assert.equal(view.source.refs.termId,term.id);assert.equal(view.policy.members[0].id,term.user_id);assert.equal(queries.some(q=>q.includes('FOR UPDATE')),false);
 allowLocks=true;queries.length=0;await createBoardDeedResolver(store)(store,'politics',politicalOfficeId('emperor'));assert.equal(queries.some(q=>q.includes('FOR UPDATE')),true);
});
test('the full company deed resolver supplies board ownership, exact roster and joined membership bindings inside the existing key transaction',async()=>{
 const f=await companyFixture();try{
  const id=await f.create();await initializeBoardStates(f.db);await initializeBoardDelegations(f.db);f.db.sqlite.exec('CREATE TABLE account_audit(id TEXT PRIMARY KEY,actor_id TEXT,action TEXT,details TEXT,created_at INT)');
  const resolve=createBoardDeedResolver(f.db),boards=createBoardStateKeys(f.db,f.keys,{resolveSource:resolve,authorizePublisher:async()=>false});
  const first=await boards.refresh('company',id);assert.equal(first.desired.source.ownerId,f.people.Owner.id);assert.equal(first.desired.policy.members.length,1);assert.match(first.desired.policy.members[0].binding,/^joined:/);
  await f.db.query('INSERT INTO site_company_members(company_id,user_id,joined_at) VALUES(?,?,100)',[id,f.people.Member.id]);
  const roster=await boards.refresh('company',id);assert.equal(roster.revision,2);assert.equal(roster.desired.source.version,first.desired.source.version);assert.deepEqual(roster.desired.policy.managers,[f.people.Owner.id]);
  const delegation=createBoardDelegations(f.db,f.keys,{resolveSource:resolve,authorizeStaff:async actor=>actor.id===f.people.Owner.id});
  await delegation.issue(f.people.Owner,{kind:'company',id,memberId:f.people.Member.id,requestId:crypto.randomUUID(),expiresAt:Date.now()+86400000,reason:'Leader absence',ticketId:'411'});
  assert.deepEqual((await delegation.effective('company',id,await resolve(f.db,'company',id))).policy.managers,[f.people.Member.id]);
  await f.db.query('DELETE FROM site_company_members WHERE company_id=? AND user_id=?',[id,f.people.Member.id]);await f.db.query('INSERT INTO site_company_members(company_id,user_id,joined_at) VALUES(?,?,200)',[id,f.people.Member.id]);
  assert.deepEqual((await delegation.effective('company',id,await resolve(f.db,'company',id))).policy.managers,[f.people.Owner.id]);
  await f.db.query("UPDATE corrino_companies SET name='New company name' WHERE id=?",[id]);const renamed=await boards.refresh('company',id);assert.equal(renamed.revision,3);assert.equal(renamed.desired.organisation.name,'New company name');assert.equal(renamed.keyId,first.keyId);
 }finally{f.db.close();}
});
