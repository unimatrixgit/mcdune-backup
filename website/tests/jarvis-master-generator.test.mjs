import {createOrganisationKeys} from '../node/organisation-keys.mjs';
import {CLAN_DEED_SCHEMA} from '../node/clan-deeds.mjs';
import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {companyFixture} from './company-deed-fixture.mjs';
import {initializeJarvisGenerator,createMasterKeyGenerator,PROTECTED_RESET_TARGETS} from '../node/jarvis-master-generator.mjs';
import {createMasterKeyGeneratorAPI} from '../node/jarvis-master-generator-api.mjs';
async function fixture(){const f=await companyFixture();f.db.sqlite.exec("CREATE UNIQUE INDEX clan_identity ON site_clans(id);ALTER TABLE site_clans ADD COLUMN version INTEGER DEFAULT 1;ALTER TABLE site_clans ADD COLUMN updated_at INTEGER DEFAULT 1;CREATE TABLE site_clan_institutions(clan_id TEXT PRIMARY KEY,institution_key TEXT);CREATE TABLE site_clan_requests(clan_id TEXT,user_id TEXT,status TEXT,updated_at INTEGER);CREATE TABLE account_audit(id TEXT PRIMARY KEY,actor_id TEXT,action TEXT,details TEXT,created_at INTEGER);CREATE TABLE website_settings(setting_key TEXT PRIMARY KEY,setting_value TEXT,updated_at INTEGER);");await f.db.query(CLAN_DEED_SCHEMA);await initializeJarvisGenerator(f.db,{mysql:false});for(const [i,id]of PROTECTED_RESET_TARGETS.entries()){await f.db.query('INSERT INTO site_clans(id,name,owner_id,active) VALUES(?,?,?,1)',[id,i?'Veiled Concord':'Spacing Guild',f.people.Owner.id]);await f.db.query('INSERT INTO site_clan_institutions VALUES(?,?)',[id,i?'bene':'guild']);await f.db.query("INSERT INTO site_clan_members VALUES(?,?,'owner')",[id,f.people.Owner.id]);await f.db.query('INSERT INTO site_clan_deeds(clan_id,updated_at) VALUES(?,1)',[id]);}
 const central={prepare:f.db.prepare.bind(f.db),query:f.db.query.bind(f.db),transaction:f.db.transaction.bind(f.db)};let allowed=true;const authorize=async user=>allowed&&user.id===f.people.Owner.id,service=createMasterKeyGenerator(central,f.keys,{authorize});return {...f,central,service,authorize,revoke:()=>{allowed=false;},input:{actionId:'clan.clear-protected-rosters',templateVersion:1,values:{ticketId:'402',reference:'Owner-approved protected clan reset'},requestId:randomUUID()}};}
test('mastertemplate generates one bound key without changing clans; redemption clears only fixed rosters and owners',async()=>{const f=await fixture();try{
 const user=f.people.Owner,key=await f.service.issue(user,f.input);assert.ok(key.code.startsWith('CLAN-ADM-'));assert.equal((await createOrganisationKeys(f.central,{secret:'ab'.repeat(32)}).inspect(key.code,{accountId:user.id})).valid,true);assert.equal(JSON.parse((await f.db.first('SELECT fields_json FROM jarvis_generated_instructions WHERE key_id=?',[key.keyId])).fields_json).ticketId,'402');assert.equal((await f.db.first('SELECT COUNT(*) n FROM site_clan_members')).n,2);assert.equal((await f.service.issue(user,f.input)).keyId,key.keyId);
 const claims=JSON.stringify(await f.db.query('SELECT * FROM site_claim_registry'));const instruction={code:key.code,requestId:randomUUID()};await f.service.redeem(user,instruction);assert.equal((await f.db.first('SELECT COUNT(*) n FROM site_clan_members')).n,0);assert.equal((await f.db.first('SELECT COUNT(*) n FROM site_clans WHERE owner_id IS NULL AND active=1')).n,2);assert.equal(JSON.stringify(await f.db.query('SELECT * FROM site_claim_registry')),claims);assert.equal((await f.service.redeem(user,instruction)).replayed,true);assert.equal((await f.db.first("SELECT COUNT(*) n FROM account_audit WHERE action='jarvis-protected-rosters-cleared'")).n,1);
 }finally{f.db.close();}});
test('wrong account, revoked permission and changed roster cannot execute a generated key',async()=>{const f=await fixture();try{const key=await f.service.issue(f.people.Owner,f.input);await assert.rejects(f.service.redeem(f.people.Other,{code:key.code,requestId:randomUUID()}),/authority/);await f.db.query("INSERT INTO site_clan_members VALUES(?,?,'member')",[PROTECTED_RESET_TARGETS[0],f.people.Member.id]);await assert.rejects(f.service.redeem(f.people.Owner,{code:key.code,requestId:randomUUID()}),/inventory changed/);assert.equal((await f.keys.list(f.people.Owner.id)).find(k=>k.id===key.keyId).status,'available');f.revoke();await assert.rejects(f.service.redeem(f.people.Owner,{code:key.code,requestId:randomUUID()}),/authority/);}finally{f.db.close();}});
test('generator rejects target overrides and does not execute arbitrary template data',async()=>{const f=await fixture();try{await assert.rejects(f.service.issue(f.people.Owner,{...f.input,values:{reference:'No ticket'}}),/ticket ID is required/);await assert.rejects(f.service.issue(f.people.Owner,{...f.input,values:{...f.input.values,clanId:randomUUID()}}),/Unknown/);await assert.rejects(f.service.issue(f.people.Owner,{...f.input,actionId:'dev.issue'}),/Devkeys/);const api=createMasterKeyGeneratorAPI(f.central,f.keys,{authenticate:async()=>f.people.Owner,authorize:f.authorize});const post=(body,origin='https://cp.dunerealms.com')=>api(new Request('https://cp.dunerealms.com/api/jarvis/generator',{method:'POST',headers:{origin,'Content-Type':'application/json'},body:JSON.stringify(body)}));assert.equal((await post({...f.input,confirmed:true,sql:'DELETE FROM site_accounts'})).status,400);assert.equal((await post({...f.input,confirmed:true},'https://example.invalid')).status,403);const response=await post({...f.input,confirmed:true});assert.equal(response.status,200);assert.ok((await response.json()).code);}finally{f.db.close();}});

async function populated(f){
 const id=randomUUID();
 await f.db.query('INSERT INTO site_clans(id,name,owner_id,active,version,updated_at) VALUES(?,?,?,1,7,99)',[id,'Unrelated',f.people.Other.id]);
 await f.db.query("INSERT INTO site_clan_members VALUES(?,?,'owner')",[id,f.people.Other.id]);
 for(const clanId of [id,...PROTECTED_RESET_TARGETS]){
  if(clanId===id)await f.db.query('INSERT INTO site_clan_deeds(clan_id,updated_at) VALUES(?,1)',[id]);
  await f.db.query('UPDATE site_clan_deeds SET heir_account_id=?,consort_account_id=?,envoy_account_id=?,arms_account_id=?,heir_joined_at=11,consort_joined_at=12,envoy_joined_at=13,arms_joined_at=14,primary_color=?,version=9 WHERE clan_id=?',[f.people.Member.id,f.people.Ceo.id,f.people.Member.id,f.people.Ceo.id,'#123456',clanId]);
  await f.db.query('INSERT INTO site_claim_registry VALUES(?,?,?,?,?)',['clan',clanId,JSON.stringify({chunks:[{x:2,z:3,world:'Arrakis'}]}),4,99]);
  await f.db.query("INSERT INTO site_clan_requests VALUES(?,?,'pending',1)",[clanId,f.people.Member.id]);
 }
 const preserved=async()=>({clan:await f.db.first('SELECT * FROM site_clans WHERE id=?',[id]),members:await f.db.query('SELECT * FROM site_clan_members WHERE clan_id=?',[id]),deed:await f.db.first('SELECT * FROM site_clan_deeds WHERE clan_id=?',[id]),requests:await f.db.query('SELECT * FROM site_clan_requests WHERE clan_id=?',[id]),claims:await f.db.query('SELECT * FROM site_claim_registry ORDER BY organisation_id'),owner:await f.db.first('SELECT * FROM site_accounts WHERE id=?',[f.people.Other.id])});
 return {id,preserved,before:await preserved()};
}
test('populated unrelated clan, owner, roster, deed, requests and every claim survive reset',async()=>{
 const f=await fixture();try{const p=await populated(f),key=await f.service.issue(f.people.Owner,f.input);await f.service.redeem(f.people.Owner,{code:key.code,requestId:randomUUID()});assert.deepEqual(await p.preserved(),p.before);for(const id of PROTECTED_RESET_TARGETS){const deed=await f.db.first('SELECT * FROM site_clan_deeds WHERE clan_id=?',[id]);for(const field of ['heir_account_id','consort_account_id','envoy_account_id','arms_account_id','heir_joined_at','consort_joined_at','envoy_joined_at','arms_joined_at'])assert.equal(deed[field],null);assert.equal(deed.version,10);assert.equal(deed.primary_color,'#123456');assert.equal((await f.db.first('SELECT status FROM site_clan_requests WHERE clan_id=?',[id])).status,'closed');}}finally{f.db.close();}
});
for(const change of [
 ["UPDATE site_clan_deeds SET envoy_account_id=?,version=version+1 WHERE clan_id=?",f=>[f.people.Ceo.id,PROTECTED_RESET_TARGETS[0]]],
 ["UPDATE site_clan_deeds SET version=version+1 WHERE clan_id=?",()=>[PROTECTED_RESET_TARGETS[0]]],
 ["UPDATE site_clan_requests SET updated_at=42 WHERE clan_id=?",()=>[PROTECTED_RESET_TARGETS[0]]]
])test('changed execution scope rejects before destructive writes: '+change[0],async()=>{
 const f=await fixture();try{await populated(f);const key=await f.service.issue(f.people.Owner,f.input);await f.db.query(change[0],change[1](f));const before=JSON.stringify(await f.db.query('SELECT * FROM site_clan_deeds ORDER BY clan_id')),members=await f.db.query('SELECT * FROM site_clan_members ORDER BY clan_id');await assert.rejects(f.service.redeem(f.people.Owner,{code:key.code,requestId:randomUUID()}),/inventory changed/);assert.equal(JSON.stringify(await f.db.query('SELECT * FROM site_clan_deeds ORDER BY clan_id')),before);assert.deepEqual(await f.db.query('SELECT * FROM site_clan_members ORDER BY clan_id'),members);assert.equal((await f.keys.list(f.people.Owner.id)).find(k=>k.id===key.keyId).status,'available');}finally{f.db.close();}
});
test('same issue is safely repeatable; changed instruction cannot reuse its reference',async()=>{
 const f=await fixture();try{const key=await f.service.issue(f.people.Owner,f.input);assert.equal((await f.service.issue(f.people.Owner,f.input)).keyId,key.keyId);await assert.rejects(f.service.issue(f.people.Owner,{...f.input,values:{...f.input.values,reference:'Different'}}),/reference conflict/);assert.notEqual((await f.service.issue(f.people.Owner,{...f.input,requestId:randomUUID(),values:{...f.input.values,reference:'Different'}})).keyId,key.keyId);}finally{f.db.close();}
});

import mysql from 'mysql2/promise';
import {openDatabase} from '../node/mysql.mjs';
import {readFile} from 'node:fs/promises';
async function mutatedService(f,from,to){
 const url=new URL('../node/jarvis-master-generator.mjs',import.meta.url),source=await readFile(url,'utf8');assert.ok(source.includes(from));
 const modified=source.replace(from,to).replace(/from '([^']+)'/g,(_,p)=>"from '"+new URL(p,url).href+"'");
 const {createMasterKeyGenerator:factory}=await import('data:text/javascript;base64,'+Buffer.from(modified).toString('base64'));
 return factory(f.central,f.keys,{authorize:f.authorize});
}
for(const [name,from,to] of [
 ['unscoped roster delete','DELETE FROM site_clan_members WHERE clan_id=?','DELETE FROM site_clan_members WHERE ? IS NOT NULL'],
 ['unscoped deed update',"WHERE clan_id=?',[clock(),clan.id]","WHERE ? IS NOT NULL',[clock(),clan.id]"],
 ['unscoped owner update',"WHERE id=?',[clock(),clan.id]","WHERE ? IS NOT NULL',[clock(),clan.id]"]
])test('preservation oracle catches mutation: '+name,async()=>{
 const f=await fixture();try{const p=await populated(f),service=await mutatedService(f,from,to),key=await service.issue(f.people.Owner,f.input);await service.redeem(f.people.Owner,{code:key.code,requestId:randomUUID()});const after=await p.preserved();assert.throws(()=>assert.deepEqual(after,p.before),{name:'AssertionError'});}finally{f.db.close();}
});
test('real production adapter exposes no fixture-only root first method',async t=>{
 const f=await fixture();let boot=true;const queries=[];
 const connection={async query(){return [[],[]];},async execute(sql,args){queries.push(sql);if(boot)return [{affectedRows:0},[]];if(sql.includes('information_schema.COLUMNS'))return [[{IS_NULLABLE:'YES'}],[]];return [await f.db.query(sql,args),[]];},async beginTransaction(){f.db.sqlite.exec('BEGIN');},async commit(){f.db.sqlite.exec('COMMIT');},async rollback(){f.db.sqlite.exec('ROLLBACK');},release(){}};
 t.mock.method(mysql,'createPool',()=>({async getConnection(){return connection;},async end(){}}));
 try{const db=await openDatabase({});boot=false;assert.equal(db.first,undefined);await initializeJarvisGenerator(db);const keys=createOrganisationKeys(db,{secret:'ab'.repeat(32)}),service=createMasterKeyGenerator(db,keys,{authorize:f.authorize}),key=await service.issue(f.people.Owner,f.input);assert.equal((await keys.inspect(key.code,{accountId:f.people.Owner.id})).valid,true);await service.redeem(f.people.Owner,{code:key.code,requestId:randomUUID()});assert.ok(queries.some(q=>q.includes('information_schema.COLUMNS')));assert.equal((await f.db.first('SELECT COUNT(*) n FROM site_clan_members')).n,0);}finally{f.db.close();}
});
