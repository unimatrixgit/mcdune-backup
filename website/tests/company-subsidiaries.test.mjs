import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';import {companyFixture} from './company-deed-fixture.mjs';import {readCompanyDeed,companyDeedView,companyDeedOperators} from '../node/company-deeds.mjs';import {companyMailboxClan} from '../node/internal-mail-companies.mjs';
test('subsidiary founding consumes one scoped key, preserves COM rights, and parent control follows live deeds',async()=>{const f=await companyFixture();try{
 const parent=await f.create(),body={action:'create-subsidiary',name:'Child',slug:'child',description:'Child enterprise',version:1,requestId:randomUUID(),confirmed:true};assert.equal((await f.call(parent,body)).status,403);
 const key=await f.keys.issue({accountId:f.people.Owner.id,keyType:'company-founding',scopeId:'original'});assert.equal((await f.call(parent,{action:'upgrade',code:key.code,version:1,requestId:randomUUID(),confirmed:true})).status,200);body.version=2;
 let r=await f.call(parent,body);assert.equal(r.status,201,await r.clone().text());const child=(await r.json()).companyId;assert.equal(child,body.requestId);assert.equal((await f.call(parent,body)).status,200);assert.equal((await f.call(parent,{...body,name:'Other'})).status,409);
 const keys=await f.keys.list(f.people.Owner.id);assert.equal(keys.filter(k=>k.keyType==='company-subsidiary'&&k.status==='used'&&k.targetId===child).length,1);assert.equal(keys.filter(k=>k.keyType==='company-founding').length,1);assert.equal((await readCompanyDeed(f.db,child)).company.charter_kind,'basic');assert.equal(await companyMailboxClan(f.db,child),await companyMailboxClan(f.db,parent));
 // Different local owner retains their title; the current keyed parent owner inherits management only.
 await f.db.query('UPDATE site_company_deeds SET owner_account_id=? WHERE company_id=?',[f.people.Other.id,child]);await f.db.query('INSERT INTO site_company_members(company_id,user_id,joined_at) VALUES(?,?,1)',[child,f.people.Other.id]);await f.db.query('DELETE FROM site_company_members WHERE company_id=? AND user_id=?',[child,f.people.Owner.id]);let deed=await readCompanyDeed(f.db,child);assert.equal(companyDeedView(deed,f.people.Owner.id).canManage,true);assert.equal(companyDeedView(deed,f.people.Other.id).role,'owner');assert((await companyDeedOperators(f.db)).get(child).includes(f.people.Owner.id));
 await f.db.query('UPDATE site_company_deeds SET owner_account_id=? WHERE company_id=?',[f.people.Member.id,parent]);await f.db.query('INSERT INTO site_company_members(company_id,user_id,joined_at) VALUES(?,?,1)',[parent,f.people.Member.id]);deed=await readCompanyDeed(f.db,child);assert.throws(()=>companyDeedView(deed,f.people.Owner.id),e=>e.status===403);assert.equal(companyDeedView(deed,f.people.Member.id).canManage,true);
 await f.db.query("UPDATE site_company_deeds SET charter_kind='basic' WHERE company_id=?",[parent]);const detached=await readCompanyDeed(f.db,child);assert.throws(()=>companyDeedView(detached,f.people.Member.id),e=>e.status===403);assert.equal(detached.controllers.length,0);
}finally{f.db.close();}});


test('parent management never grants child mail, mailbox settings or private boards',async()=>{
 const f=await companyFixture();try{
  const {ownCompanyMailbox}=await import('../node/internal-mail-companies.mjs');
  const {createCompanyMailboxSettings}=await import('../node/company-mailbox-settings.mjs');
  const parent=await f.create(),key=await f.keys.issue({accountId:f.people.Owner.id,keyType:'company-founding',scopeId:'original'});
  assert.equal((await f.call(parent,{action:'upgrade',code:key.code,version:1,requestId:randomUUID(),confirmed:true})).status,200);
  const child=randomUUID();assert.equal((await f.call(parent,{action:'create-subsidiary',name:'Private child',slug:'private-child',description:'Private child',version:2,requestId:child,confirmed:true})).status,201);
  await f.db.query('UPDATE site_company_deeds SET owner_account_id=? WHERE company_id=?',[f.people.Other.id,child]);
  await f.db.query('INSERT INTO site_company_members(company_id,user_id,joined_at) VALUES(?,?,1)',[child,f.people.Other.id]);
  await f.db.query('DELETE FROM site_company_members WHERE company_id=? AND user_id=?',[child,f.people.Owner.id]);
  const rights=companyDeedView(await readCompanyDeed(f.db,child),f.people.Owner.id);
  assert.equal(rights.canManage,true);assert.equal(rights.controlMode,'parent');assert.equal(rights.capabilities.boards,false);assert.equal(rights.capabilities.mail,false);
  assert.equal(await ownCompanyMailbox(f.db,f.people.Owner,child),null);
  const api=createCompanyMailboxSettings(f.db,{authenticate:async()=>f.currentUser(),access:async()=>({nodes:['web.menu.game']})});
  const url='https://cp.dunerealms.com/api/companies/'+child+'/mailbox';
  assert.equal((await api(new Request(url))).status,403);
  assert.equal((await api(new Request(url,{method:'POST',headers:{origin:'https://cp.dunerealms.com','content-type':'application/json'},body:JSON.stringify({mode:'shared',version:0,requestId:randomUUID(),confirmed:true})}))).status,403);
  f.actor('Other');assert.equal((await api(new Request(url))).status,200);
  await f.db.query('UPDATE corrino_companies SET ceo_account_id=? WHERE id=?',[f.people.Ceo.id,child]);
  f.actor('Ceo');assert.equal((await api(new Request(url))).status,200);
 }finally{f.db.close();}
});
