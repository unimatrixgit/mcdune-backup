import test from 'node:test';
import assert from 'node:assert/strict';
import {LocalD1} from './d1-adapter.mjs';
import {createPublicOrganisations,readPublicOrganisations} from '../node/public-organisations.mjs';
const schema="CREATE TABLE site_accounts(id TEXT,username TEXT,display_name TEXT,password_hash TEXT);CREATE TABLE corrino_companies(slug TEXT,name TEXT,description TEXT,created_at INT,ceo_account_id TEXT,status TEXT);CREATE TABLE political_office_terms(kind TEXT,faction TEXT,office TEXT,starts_at INT,expires_at INT,outcome TEXT,user_id TEXT);INSERT INTO site_accounts VALUES('a','Leader','A leader','hash');INSERT INTO corrino_companies VALUES('active-company','Enterprise','Public introduction',1,'a','active'),('pending-company','Private application','Do not expose',2,'a','pending');INSERT INTO political_office_terms VALUES('house','atreides','house_leader',10,100,'winner','a');";

test('deeded company register preserves a public memorial owner without exposing other disabled accounts',async()=>{
 const db=new LocalD1(`CREATE TABLE site_accounts(id TEXT,username TEXT,display_name TEXT,password_hash TEXT);
 CREATE TABLE corrino_companies(id TEXT,slug TEXT,name TEXT,description TEXT,created_at INT,ceo_account_id TEXT,status TEXT);
 CREATE TABLE site_company_deeds(company_id TEXT,owner_account_id TEXT,charter_kind TEXT);
 CREATE TABLE site_company_institutions(company_id TEXT,institution_key TEXT);
 CREATE TABLE site_company_members(company_id TEXT,user_id TEXT);
 CREATE TABLE site_memorials(user_id TEXT,slug TEXT);
 INSERT INTO site_accounts VALUES('private-memorial-owner','PatrickStewart','Sir Patrick Stewart','!memorial'),('private-disabled-owner','Unavailable','Unavailable','!disabled');
 INSERT INTO site_memorials VALUES('private-memorial-owner','patrick-stewart');
 INSERT INTO corrino_companies VALUES('order-id','order-crysknife','Order of the Crysknife','Honorary Order',1,NULL,'active'),('hidden-id','other-company','Other company','Public company',1,NULL,'active');
 INSERT INTO site_company_deeds VALUES('order-id','private-memorial-owner','royal'),('hidden-id','private-disabled-owner','basic');
 INSERT INTO site_company_members VALUES('order-id','private-memorial-owner');`);
 db.companyDeedsEnabled=true;try{const rows=await readPublicOrganisations(db,'company'),order=rows.find(c=>c.tag==='order-crysknife'),other=rows.find(c=>c.tag==='other-company');assert.equal(order.owner_name,'Sir Patrick Stewart');assert.equal(order.owner_memorial,'patrick-stewart');assert.equal(order.charter_kind,'royal');assert.equal(order.member_count,1);assert.equal(other.owner_username,null);assert.equal(other.owner_memorial,null);assert.ok(!JSON.stringify(rows).includes('private-memorial-owner'));assert.ok(!JSON.stringify(rows).includes('private-disabled-owner'));}finally{db.close();}
});
test('company register and profile expose only active public identity, never invent roster counts',async()=>{
 const db=new LocalD1(schema);try{const api=createPublicOrganisations(db,{clock:()=>50,authenticate:async()=>({id:'reader'})}),get=path=>api(new Request('https://www.dunerealms.com/api/public/'+path));
 const listing=await(await get('companies')).json();assert.equal(listing.organisations.length,1);assert.equal(listing.organisations[0].member_count,null);assert.equal(listing.organisations[0].owner_username,'Leader');assert.ok(!JSON.stringify(listing).includes('ceo_account_id'));
 assert.equal((await get('companies/pending-company')).status,404);assert.equal((await get('companies/active-company')).status,200);assert.equal((await get('companies?account=a')).status,404);
 assert.equal((await api(new Request('https://www.dunerealms.com/api/public/companies',{method:'POST'}))).status,405);
 }finally{db.close();}
});
test('organisation registers require sign-in while direct company and political profiles remain public',async()=>{const db=new LocalD1(schema);try{const api=createPublicOrganisations(db,{clock:()=>50,authenticate:async()=>null});for(const path of ['companies','political-houses'])assert.equal((await api(new Request('https://www.dunerealms.com/api/public/'+path))).status,401);for(const path of ['companies/active-company','political-houses/atreides'])assert.equal((await api(new Request('https://www.dunerealms.com/api/public/'+path))).status,200);}finally{db.close();}});
test('political public profiles follow active unambiguous office terms, retain vacancies and expire holders',async()=>{
 const db=new LocalD1(schema);let now=50;try{const api=createPublicOrganisations(db,{clock:()=>now}),get=async()=>await(await api(new Request('https://www.dunerealms.com/api/public/political-houses/atreides'))).json();
 let data=await get();assert.equal(data.organisation.member_count,1);assert.equal(data.organisation.members[0].username,'Leader');assert.match(data.organisation.emblem,/assets\/seals\//);now=100;data=await get();assert.equal(data.organisation.member_count,0);assert.equal(data.organisation.term,null);assert.equal(data.organisation.owner_username,undefined);
 }finally{db.close();}
});
