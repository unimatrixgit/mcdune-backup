import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {companyFixture} from './company-deed-fixture.mjs';
import {createPostbankAuthority,entityId} from '../node/postbank-authority.mjs';
import {PostbankService} from '../node/postbank-service.mjs';
import {BANK_VERSION} from '../node/postbank-catalogue.mjs';
import {PUBLIC_OFFICES} from '../node/public-government.mjs';
import {STAFF_OFFICE_ACCOUNT_ID} from '../node/organisation-keys.mjs';
import {POLITICAL_DECISION_SCHEMA,createPoliticalDecisions} from '../node/political-decisions.mjs';
import {initializePOLProgression,polProgressionStore} from '../node/progression-pol.mjs';
async function fixture(office='spacing_guild',kind=null){
 const f=await companyFixture(),original=f.db.query.bind(f.db);f.db.query=(sql,args=[])=>original(sql.replace(/,\s*KEY \w+\([^)]*\)/g,''),args);f.db.sqlite.function('CONCAT',{varargs:true},(...args)=>args.join(''));
 f.db.sqlite.exec('ALTER TABLE political_office_terms ADD COLUMN id TEXT;ALTER TABLE political_office_terms ADD COLUMN kind TEXT;CREATE TABLE political_office_charters(office_key TEXT PRIMARY KEY,charter_kind TEXT,staff_key_id TEXT);CREATE TABLE political_proclamations(id TEXT PRIMARY KEY,request_id TEXT,scope TEXT,title TEXT,body TEXT,author_id TEXT,created_at INT,version INT)');
 await f.db.query(POLITICAL_DECISION_SCHEMA);await initializePOLProgression(f.db);const pol=polProgressionStore(f.db);await pol.query("INSERT INTO jarvis_progression_seasons VALUES('S01',0,9999999999,0,25,'active',1)");await pol.query('INSERT INTO jarvis_progression_accounts VALUES(?,50000,50000,63,1,0)',[f.people.Owner.id]);
 let now=1000;const o=PUBLIC_OFFICES.find(o=>o.key===office),termId=randomUUID();await f.db.query("INSERT INTO political_office_terms(id,user_id,kind,faction,office,outcome,starts_at,expires_at) VALUES(?,?,?,?,?,'winner',0,9999999999)",[termId,f.people.Owner.id,kind||o.kind,o.faction,o.office]);
 const charter=await f.keys.issue({accountId:STAFF_OFFICE_ACCOUNT_ID,keyType:'staff-office-royal',scopeId:'office:'+office,authorize:async()=>true});await f.keys.consume({accountId:STAFF_OFFICE_ACCOUNT_ID,keyType:'staff-office-royal',code:charter.code,targetId:randomUUID(),requestId:randomUUID(),apply:(tx,{keyId})=>tx.query('INSERT INTO political_office_charters VALUES(?,?,?)',[office,'royal',keyId])});
 const authority=createPostbankAuthority(f.db,{clock:()=>now,bank:f.db,rightsFor:async()=>({nodes:['web.menu.game'],ranks:[]})}),officeId=entityId('office','leader:'+office);return{...f,pol,authority,officeId,termId,o,clock:()=>now,setTime:n=>now=n};
}
test('canonical Guild and supported court mandates activate and fund real political decisions through the default bank authority',async()=>{
 for(const kind of ['guild','court']){const f=await fixture('spacing_guild',kind);try{
  const authority=await f.authority(f.people.Owner),source=authority.entities.find(e=>e.id===f.officeId);assert.equal(source.canPay,true);assert.equal(source.canActivate,true);assert.equal(source.expiresAt,9999999999);
  await new PostbankService(f.db,f.authority,{clock:f.clock}).activate(f.people.Owner,{entityId:f.officeId,packageKey:'pb_civic',termsVersion:BANK_VERSION,accepted:true,requestId:randomUUID()});const account=await f.db.first("SELECT * FROM pb_accounts WHERE type_code='107'");await f.db.query('UPDATE pb_accounts SET balance_minor=2000000 WHERE id=?',[account.id]);await f.db.query("INSERT INTO pb_accounts(system_key,type_code,display_name,balance_minor,state,created_at) VALUES('sys_tax_treasury','979','Tax',0,'active',1)");
  const service=createPoliticalDecisions(f.db,f.db,f.keys,{clock:f.clock,authority:f.authority,verifyStorage:async()=>null}),view=await service.read(f.people.Owner,'SG-PROCLAIM');assert.equal(view.canExecute,true);assert(view.accounts.some(a=>a.id===String(account.id)));
  const input={decisionId:'SG-PROCLAIM',requestId:randomUUID(),sourceAccount:String(account.id),title:'Verified Guild bulletin',body:'A funded Guild bulletin from its actual elected mandate.',confirmed:true};await service.execute(f.people.Owner,input);assert.equal((await f.db.first('SELECT balance_minor FROM pb_accounts WHERE id=?',[account.id])).balance_minor,1950000);assert.equal((await f.db.first('SELECT COUNT(*) n FROM pb_orders')).n,1);
 }finally{f.db.close();}}
});
test('legacy Guild house roles, ambiguous mandates and expired holders do not acquire Guild bank powers',async()=>{
 const f=await fixture();try{
  const old=randomUUID();await f.db.query("INSERT INTO political_office_terms(id,user_id,kind,faction,office,outcome,starts_at,expires_at) VALUES(?,?,'house','spacing_guild','house_leader','winner',0,9999999999)",[old,f.people.Other.id]);assert.equal((await f.authority(f.people.Owner)).entities.find(e=>e.id===f.officeId).canPay,true);assert.equal((await f.authority(f.people.Other)).entities.find(e=>e.id===f.officeId).canPay,false);
  const duplicate=randomUUID();await f.db.query("INSERT INTO political_office_terms(id,user_id,kind,faction,office,outcome,starts_at,expires_at) VALUES(?,?,'guild','spacing_guild','guild_leader','winner',0,9999999999)",[duplicate,f.people.Other.id]);for(const actor of [f.people.Owner,f.people.Other])assert.equal((await f.authority(actor)).entities.find(e=>e.id===f.officeId).canPay,false);
  await f.db.query('DELETE FROM political_office_terms WHERE id=?',[duplicate]);f.setTime(9999999999);assert.equal((await f.authority(f.people.Owner)).entities.find(e=>e.id===f.officeId).canPay,false);
 }finally{f.db.close();}
});
test('Guild succession changes operators on the same office identity without resetting its account or balance',async()=>{
 const f=await fixture();try{
  await new PostbankService(f.db,f.authority,{clock:f.clock}).activate(f.people.Owner,{entityId:f.officeId,packageKey:'pb_civic',termsVersion:BANK_VERSION,accepted:true,requestId:randomUUID()});const before=await f.db.first("SELECT * FROM pb_accounts WHERE type_code='107'");await f.db.query('UPDATE pb_accounts SET balance_minor=123456 WHERE id=?',[before.id]);await f.db.query('UPDATE political_office_terms SET user_id=? WHERE id=?',[f.people.Other.id,f.termId]);assert.equal((await f.authority(f.people.Owner)).entities.find(e=>e.id===f.officeId).canPay,false);assert.equal((await f.authority(f.people.Other)).entities.find(e=>e.id===f.officeId).canPay,true);const after=await f.db.first('SELECT * FROM pb_accounts WHERE id=?',[before.id]);assert.equal(after.account_number,before.account_number);assert.equal(after.balance_minor,123456);assert.equal((await f.db.first('SELECT COUNT(*) n FROM pb_clients')).n,1);
 }finally{f.db.close();}
});
test('the elected Clan Delegate gets its own office scope without a House, staff override or another holder’s rights',async()=>{
 const f=await fixture('clan_delegate');try{
  const mine=await f.authority(f.people.Owner),other=await f.authority(f.people.Other);assert.equal(mine.entities.find(e=>e.id===f.officeId).canPay,true);assert.equal(mine.entities.some(e=>e.kind==='house'&&e.key==='clans'),false);assert.equal(other.entities.find(e=>e.id===f.officeId).canPay,false);
  await new PostbankService(f.db,f.authority,{clock:f.clock}).activate(f.people.Owner,{entityId:f.officeId,packageKey:'pb_civic',termsVersion:BANK_VERSION,accepted:true,requestId:randomUUID()});assert.equal((await f.db.first("SELECT balance_minor FROM pb_accounts WHERE type_code='107'")).balance_minor,0);
  f.setTime(9999999999);assert.equal((await f.authority(f.people.Owner)).entities.find(e=>e.id===f.officeId).canActivate,false);
 }finally{f.db.close();}
});
