import test from 'node:test';import assert from 'node:assert/strict';
import {LocalD1} from './d1-adapter.mjs';
import {readMemberAffiliations,readMemberAffiliationNetwork} from '../node/member-affiliations.mjs';
import {projectOwnershipNetwork} from '../node/organisation-network.mjs';
test('public affiliations include ordinary company memberships and appointments, without changing ownership holdings',async()=>{
 const db=new LocalD1(`CREATE TABLE corrino_companies(id TEXT,name TEXT,slug TEXT,ceo_account_id TEXT,status TEXT);
 CREATE TABLE site_company_deeds(company_id TEXT,owner_account_id TEXT);CREATE TABLE site_company_members(company_id TEXT,user_id TEXT);
 INSERT INTO corrino_companies VALUES('order','Order of the Crysknife','order-crysknife','someone','active'),('own','Own company','own',NULL,'active'),('ceo','Managed company','ceo','member','active'),('inactive','Former company','former',NULL,'inactive'),('unrelated','Unrelated company','unrelated',NULL,'active');
 INSERT INTO site_company_deeds VALUES('order','memorial'),('own','member'),('ceo','someone'),('inactive','someone'),('unrelated','someone');INSERT INTO site_company_members VALUES('order','member'),('inactive','member'),('own','member');`);
 db.companyDeedsEnabled=true;try{const data=await readMemberAffiliations(db,{id:'member'},{clan:{id:'clan',tag:'CLN',name:'Home clan'},politicalOffices:[{key:'emperor'}],politicalAppointments:[{office_key:'emperor'},{office_key:'spacing_guild'}]});assert.equal(data.records.length,6);assert.deepEqual(data.records.filter(r=>r.type==='Company').map(r=>r.id).sort(),['ceo','order','own']);assert.equal(data.records.filter(r=>r.id==='emperor').length,1);assert.ok(!JSON.stringify(data).includes('memorial'));assert.equal(db.sqlite.prepare("SELECT owner_account_id FROM site_company_deeds WHERE company_id='order'").get().owner_account_id,'memorial');}finally{db.close();}
});
test('a non-owner sees the full affiliated network, deduplicated and read-only; unrelated groups are excluded',async()=>{
 const member={id:'member',username:'BlueRay'},owner={id:'owner',username:'Owner'},clans=[{id:'clan',name:'House',tag:'HSE',owner_id:owner.id,parent_id:null}],companies=[{id:'parent',name:'Parent company',slug:'parent',owner_id:owner.id,parent_id:null},{id:'order',name:'Order',slug:'order',owner_id:'memorial',parent_id:'parent'},{id:'unrelated',name:'Other',slug:'other',owner_id:'someone',parent_id:null}];
 const own=projectOwnershipNetwork({owner:member,clans,companies}),linked=projectOwnershipNetwork({owner,clans,companies}),calls=[];
 const readNetwork=async(db,input)=>{calls.push(input);return input.ownerId?{ownerId:member.id,network:own}:{ownerId:owner.id,network:linked};};
 const result=await readMemberAffiliationNetwork({},member,{records:[{id:'clan',entityKind:'clan'},{id:'order',entityKind:'company'}]},{readNetwork});assert.equal(result.readOnly,true);assert.equal(result.source,undefined);assert.equal(result.nodes.filter(n=>n.id==='company:order').length,1);assert.ok(result.nodes.some(n=>n.id==='company:parent'));assert.ok(result.edges.some(e=>e.from==='person:BlueRay'&&e.to==='company:order'&&e.kind==='membership'));assert.ok(!result.nodes.some(n=>n.id==='company:unrelated'));assert.equal(calls.length,2);assert.deepEqual(result.positions,{});
});
