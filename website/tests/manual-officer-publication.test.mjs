import test from 'node:test';import assert from 'node:assert/strict';
import {BankFixture} from './postbank-fixture.mjs';
import {readPublicStaffAssignments,projectPublicOrganisation} from '../node/organisation-public-roster.mjs';
test('manual officers without an import publication appear; explicit hides, imports and service identities stay private',async()=>{
 const db=new BankFixture();try{
 db.sqlite.exec(`CREATE TABLE site_accounts(id TEXT PRIMARY KEY,username TEXT,display_name TEXT,role TEXT,password_hash TEXT);CREATE TABLE org_assignments(user_id TEXT,scope_type TEXT,scope_key TEXT,role_key TEXT,source_kind TEXT,status TEXT,starts_at INT,ends_at INT);CREATE TABLE staff_roster_publications(account_id TEXT PRIMARY KEY,visible INT);CREATE TABLE site_profiles(user_id TEXT,bio TEXT);CREATE TABLE site_game_links(user_id TEXT,minecraft_uuid TEXT);CREATE TABLE staff_source_members(user_id TEXT,source_uuid TEXT,source_name TEXT);CREATE TABLE site_account_policies(user_id TEXT,game_link_exempt INT);`);
 for(const [name,source,visible,role,hash,end] of [['gsmaccount','manual',null,'user','hash',null],['hidden','manual',0,'user','hash',null],['imported','import',null,'user','hash',null],['published','import',1,'user','hash',null],['expired','manual',null,'user','hash',99],['system','manual',null,'system_account','hash',null],['disabled','manual',null,'user','!system',null]]){
 await db.query('INSERT INTO site_accounts VALUES(?,?,?,?,?)',[name,name,name,role,hash]);await db.query("INSERT INTO org_assignments VALUES(?,'branch','it_operations','officer',?,'active',0,?)",[name,source,end]);if(visible!==null)await db.query('INSERT INTO staff_roster_publications VALUES(?,?)',[name,visible]);
 }
 const rows=await readPublicStaffAssignments(db,{now:100});assert.deepEqual(rows.map(r=>r.username),['gsmaccount','published']);
 const projected=projectPublicOrganisation(rows);const branch=projected.organisation.flatMap(d=>d.branches).find(b=>b.key==='it_operations');assert.ok(branch.members.some(p=>p.username==='gsmaccount'));
 }finally{db.close();}
});
