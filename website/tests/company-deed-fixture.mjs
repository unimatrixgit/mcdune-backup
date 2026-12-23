import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {BankFixture} from './postbank-fixture.mjs';
import {companyRegistrySchema} from '../node/company-registry.mjs';
import {initializeCompanyDeeds} from '../node/company-deeds.mjs';
import {createCompanyDeedRoute} from '../node/company-deed-route.mjs';
import {createOrganisationKeys,organisationKeySchema} from '../node/organisation-keys.mjs';
export async function companyFixture(){
 const db=new BankFixture(),original=db.query.bind(db);db.query=async(sql,args=[])=>{try{return await original(sql.replace(/ ENGINE=InnoDB DEFAULT CHARSET=utf8mb4/g,'').replace(/,\s*INDEX \w+\([^)]*\)/g,'').replace(/UNIQUE KEY \w+\(/g,'UNIQUE('),args);}catch(error){if(/UNIQUE constraint/.test(error.message))error.code='ER_DUP_ENTRY';throw error;}};
 db.batch=statements=>db.transaction(async()=>{const results=[];for(const statement of statements)results.push(await statement.run());return results;});
 db.prepare=sql=>{let values=[];return{bind(...args){values=args;return this;},first:()=>db.first(sql,values),all:async()=>({results:await db.query(sql,values)}),run:async()=>({meta:{changes:(await db.query(sql,values)).affectedRows}})};};
 db.sqlite.exec("CREATE TABLE site_accounts(id TEXT PRIMARY KEY,username TEXT,display_name TEXT,role TEXT,password_hash TEXT DEFAULT 'hash');CREATE TABLE site_memorials(user_id TEXT PRIMARY KEY,slug TEXT);CREATE TABLE site_game_links(user_id TEXT PRIMARY KEY,minecraft_uuid TEXT);CREATE TABLE site_account_policies(user_id TEXT,game_link_exempt INT);CREATE TABLE site_clans(id TEXT,name TEXT,owner_id TEXT,active INT);CREATE TABLE site_clan_members(clan_id TEXT,user_id TEXT,clan_role TEXT);CREATE TABLE political_office_terms(user_id TEXT,office TEXT,faction TEXT,expires_at INT,starts_at INT,outcome TEXT);CREATE TABLE drforum_dune_political_roles(website_id TEXT,roles_json TEXT,expires_at INT);");
 for(const sql of [...companyRegistrySchema,...organisationKeySchema])await db.query(sql);
 const people=Object.fromEntries(['Owner','Ceo','Member','Other'].map(username=>[username,{id:randomUUID(),username,role:'player'}]));for(const p of Object.values(people)){await db.query('INSERT INTO site_accounts(id,username,display_name,role) VALUES(?,?,?,?)',[p.id,p.username,p.username+' Character','player']);await db.query('INSERT INTO site_game_links VALUES(?,?)',[p.id,'mc-'+p.id]);}
 await initializeCompanyDeeds(db,{mysql:false});const keys=createOrganisationKeys(db,{secret:'ab'.repeat(32)});let actor=people.Owner;
 const api=createCompanyDeedRoute(db,{keys,authenticate:async()=>actor,access:async()=>({nodes:['web.menu.game']})}),call=(id='',body,origin='https://cp.dunerealms.com')=>api(new Request('https://cp.dunerealms.com/api/companies/deeds'+(id?'/'+id:''),body?{method:'POST',headers:{origin,'Content-Type':'application/json'},body:JSON.stringify(body)}:{}));
 const registration={action:'create',requestId:randomUUID(),slug:'test-enterprise',name:'Test Enterprise',description:'Our company',confirmed:true};
 return {db,keys,people,call,registration,currentUser:()=>actor,actor:name=>actor=people[name]||null,async create(){const response=await call('',registration);assert.equal(response.status,201);return(await response.json()).companyId;}};
}
