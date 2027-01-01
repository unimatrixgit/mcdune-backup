import test from 'node:test';import assert from 'node:assert/strict';
import {BankFixture} from './postbank-fixture.mjs';
import {createOrganisationSettingsRoute} from '../node/organisation-settings-route.mjs';
const id='11111111-1111-4111-8111-111111111111',origin='https://cp.dunerealms.com';
function setup(){const db=new BankFixture();db.sqlite.exec(`CREATE TABLE corrino_companies(id TEXT,name TEXT,description TEXT,updated_at INT,founded_by TEXT,ceo_account_id TEXT,status TEXT);CREATE TABLE political_office_terms(user_id TEXT,kind TEXT,faction TEXT,office TEXT,outcome TEXT,starts_at INT,expires_at INT);CREATE TABLE organisation_motd(organisation_kind TEXT,organisation_id TEXT,message TEXT,updated_by TEXT,updated_at INT,PRIMARY KEY(organisation_kind,organisation_id));CREATE TABLE account_audit(id TEXT,actor_id TEXT,action TEXT,details TEXT,created_at INT);INSERT INTO corrino_companies VALUES('${id}','Enterprise','Description',1,'owner','ceo','active');INSERT INTO political_office_terms VALUES('officeholder','house','atreides','house_leader','winner',10,100);`);let actor='owner',now=50;
 const api=createOrganisationSettingsRoute(db,{authenticate:async()=>actor?{id:actor}:null,access:async()=>({nodes:['web.menu.game']}),clock:()=>now});
 const call=(kind='company',body,headers={})=>api(new Request(origin+'/api/organisations/'+kind+'/'+(kind==='company'?id:'atreides')+'/settings',body?{method:'POST',headers:{origin,'Content-Type':'application/json',...headers},body:JSON.stringify(body)}:{}));return {db,call,setActor:v=>actor=v,setTime:v=>now=v};}
test('Company identity and MOTD reuse organisation storage with independent revision checks and audit',async()=>{const f=setup();try{
 let response=await f.call();assert.equal(response.status,200);let data=await response.json();assert.equal(data.identityRevision,1);assert.equal(data.motdRevision,0);
 response=await f.call('company',{action:'identity',revision:1,name:'New Enterprise',description:'New introduction'});assert.equal(response.status,200);assert.equal((await response.json()).name,'New Enterprise');
 assert.equal((await f.call('company',{action:'identity',revision:1,name:'Stale',description:''})).status,409);
 response=await f.call('company',{action:'motd',revision:0,message:'Welcome aboard'});assert.equal(response.status,200);data=await response.json();assert.equal(data.motd,'Welcome aboard');assert.equal((await f.call('company',{action:'motd',revision:0,message:'Lost update'})).status,409);
 f.setActor('ceo');assert.equal((await f.call()).status,200);f.setActor('stranger');assert.equal((await f.call()).status,403);assert.equal(f.db.sqlite.prepare('SELECT COUNT(*) n FROM account_audit').get().n,2);
 }finally{f.db.close();}});
test('protected political settings grant only the current sole officeholder, never identity edits',async()=>{const f=setup();try{
 assert.equal((await f.call('politics')).status,403);f.setActor('officeholder');assert.equal((await f.call('politics')).status,200);
 assert.equal((await f.call('politics',{action:'identity',revision:0,name:'Impersonated institution'})).status,403);
 assert.equal((await f.call('politics',{action:'motd',revision:0,message:'Office welcome'})).status,200);
 f.db.sqlite.exec("INSERT INTO political_office_terms VALUES('other','house','atreides','house_leader','winner',20,100)");assert.equal((await f.call('politics')).status,403);f.db.sqlite.exec("DELETE FROM political_office_terms WHERE user_id='other'");f.setTime(100);assert.equal((await f.call('politics')).status,403);
 }finally{f.db.close();}});
test('settings reject forged origin, anonymous access and oversized or invalid messages',async()=>{const f=setup();try{
 assert.equal((await f.call('company',{action:'motd',revision:0,message:'Forgery'},{origin:'https://other.example'})).status,403);
 assert.equal((await f.call('company',{action:'motd',revision:0,message:'x'.repeat(1001)})).status,400);assert.equal((await f.call('company',{action:'motd',revision:0,message:'x\u0000'})).status,400);f.setActor(null);assert.equal((await f.call()).status,401);
 }finally{f.db.close();}});
