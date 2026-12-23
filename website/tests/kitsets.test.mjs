import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {companyFixture} from './company-deed-fixture.mjs';
import {initializeKitsets,createKitsets} from '../node/kitsets.mjs';
import {createKitsetAPI} from '../control-panel/kitset-api.mjs';
import {defaultItemDesign} from '../control-panel/public/item-design-model.mjs';
import {validateKitset} from '../control-panel/public/kitset-model.mjs';
const design=()=>({version:1,name:'Desert expedition',owner:{kind:'office',id:'emperor'},items:['dr_s1_spice_shovel_mk1','dr_s1_legendary_mk14_helmet'].map(templateId=>({id:randomUUID(),quantity:1,design:defaultItemDesign(templateId)}))});
test('a fresh public catalogue connection includes a kit published by the separate workshop connection',async()=>{
 const f=await companyFixture();try{
  await f.db.query('CREATE TABLE website_settings(setting_key TEXT PRIMARY KEY,setting_value TEXT)');await initializeKitsets(f.db);const actor=f.people.Owner,service=createKitsets(f.db,f.keys,{authorize:async()=>true}),id=randomUUID();
  await service.save(actor,{id,revision:0,design:{...design(),name:'Published from workshop'}});
  await service.publish(actor,{id,revision:1,priceMinor:100,confirmed:true});
  const reader={query:f.db.query.bind(f.db),prepare(sql){if(sql.includes('FROM (SELECT id,clan_id'))return{async all(){return{results:[]};}};return f.db.prepare(sql);}};
  assert.equal(reader.kitsetsEnabled,undefined);await initializeKitsets(reader);
  const {createKitCatalogueBridge,createPublicKitMarket}=await import('../node/kit-catalogue.mjs');
  const settings={SERVER_CONTROL_TOKEN:'x'.repeat(64),EXCHANGE_READ_TOKEN:'r'.repeat(32)};
  const catalogue=createKitCatalogueBridge(settings,{db:reader,fetcher:async()=>Response.json({currency:'dunemarks',listings:[]})});
  const api=createPublicKitMarket(settings,{catalogue}),response=await api(new Request('https://www.dunerealms.com/api/kits/catalogue'));
  assert.equal(response.status,200);const data=await response.json();assert.equal(data.listings.length,1);assert.equal(data.listings[0].listingId,id);assert.equal(data.listings[0].name,'Published from workshop');assert.equal(data.listings[0].priceCents,100);
  assert.equal(data.listings[0].purchaseAvailable,false);
 }finally{f.db.close();}
});
test('kitset saves without item keys; generates one immutable key for the saved set and preserves earlier revisions',async()=>{
 const f=await companyFixture();try{await initializeKitsets(f.db);const actor=f.people.Owner,service=createKitsets(f.db,f.keys,{authorize:async user=>user.id===actor.id}),id=randomUUID(),input=design();input.items[1].design.trim={pattern:'dune',material:'gold'};
 const first=await service.save(actor,{id,revision:0,design:input});assert.equal(first.revision,1);
 assert.equal((await f.db.query('SELECT * FROM organisation_keys')).length,0);
 const generated=await service.generate(actor,{id,revision:1});assert.equal(generated.design.items.length,2);assert.deepEqual(generated.design.items[1].design.trim,input.items[1].design.trim);
 const retry=await service.generate(actor,{id,revision:1});assert.equal(retry.keyId,generated.keyId);assert.equal(retry.replayed,true);
 assert.equal((await f.db.query("SELECT * FROM organisation_keys WHERE key_type='kit-definition'")).length,1);
 assert.equal((await f.db.query("SELECT * FROM organisation_keys WHERE key_type='item-definition'")).length,0);
 const second=await service.save(actor,{id,revision:1,design:{...input,name:'Revised expedition'}});assert.equal(second.revision,2);
 await assert.rejects(service.generate(actor,{id,revision:1}),/changed/);
 const secondKey=await service.generate(actor,{id,revision:2});assert.notEqual(secondKey.keyId,generated.keyId);
 const previous=(await f.db.query('SELECT * FROM jarvis_kitset_versions WHERE key_id=?',[generated.keyId]))[0];assert.equal(JSON.parse(previous.design_json).name,input.name);
 await assert.rejects(service.save(actor,{id,revision:1,design:input}),/changed/);
 await assert.rejects(service.generate(f.people.Other,{id,revision:2}),/management/);
 await assert.rejects(service.list(f.people.Other),/management/);
 }finally{f.db.close();}
});
test('kitsets validate all items, reject forged profiles and empty generation, and retain saved drafts when authority changes',async()=>{
 const f=await companyFixture();try{await initializeKitsets(f.db);let allowed=true;const service=createKitsets(f.db,f.keys,{authorize:async()=>allowed}),actor=f.people.Owner,id=randomUUID(),input=design();
 assert.throws(()=>validateKitset({...input,items:[input.items[0],input.items[0]]}),/unique/);
 assert.throws(()=>validateKitset({...input,items:[{...input.items[0],quantity:65}]}),/quantity/);
 assert.throws(()=>validateKitset({...input,items:[{...input.items[0],design:{...input.items[0].design,equipmentMark:14}}]}),/match/);
 assert.throws(()=>validateKitset({...input,items:Array.from({length:37},()=>({...input.items[0],id:randomUUID()}))}),/36/);
 await service.save(actor,{id,revision:0,design:{...input,items:[]}});await assert.rejects(service.generate(actor,{id,revision:1}),/at least one/);
 allowed=false;await assert.rejects(service.save(actor,{id,revision:1,design:input}),/management/);assert.equal((await f.db.query('SELECT * FROM organisation_keys')).length,0);
 }finally{f.db.close();}
});
test('kitset API rejects identity overrides, stale revisions, incomplete publication and cross-origin mutation',async()=>{
 const f=await companyFixture();try{await initializeKitsets(f.db);let actor=f.people.Owner,allowed=true;const api=createKitsetAPI(f.db,f.keys,{}, {authenticate:async()=>actor,allowed:async()=>allowed});
 const payload={action:'save',id:randomUUID(),revision:0,design:design()};
 const call=(body,origin='https://cp.dunerealms.com')=>api(new Request('https://cp.dunerealms.com/api/items/kitsets',body?{method:'POST',headers:{origin,'content-type':'application/json'},body:JSON.stringify(body)}:{}));
 assert.equal((await call(payload,'https://evil.example')).status,403);assert.equal((await call({...payload,accountId:actor.id})).status,400);assert.equal((await call({...payload,action:'publish'})).status,400);
 assert.equal((await call(payload)).status,200);assert.equal((await call(payload)).status,409);
 const generated=await call({action:'generate',id:payload.id,revision:1});assert.equal(generated.status,200);const record=await generated.json();assert(record.keyId);assert.equal(record.code,undefined);
 const published=await call({action:'publish',id:payload.id,revision:1,priceMinor:100,confirmed:true});assert.equal(published.status,200);assert.equal((await published.json()).state,'published');
 allowed=false;assert.equal((await call()).status,403);actor=null;assert.equal((await call()).status,401);
 }finally{f.db.close();}
});
test('three designs belong to each office and ten to each organisation, independently of the current manager',async()=>{
 const f=await companyFixture();try{await initializeKitsets(f.db);let manager=f.people.Owner.id;const service=createKitsets(f.db,f.keys,{authorize:async actor=>actor.id===manager});
 const owner={kind:'office',id:'emperor'},ids=[];
 for(let i=0;i<3;i++){const id=randomUUID();ids.push(id);await service.save(f.people.Owner,{id,revision:0,design:{...design(),owner}});}
 await assert.rejects(service.save(f.people.Owner,{id:randomUUID(),revision:0,design:{...design(),owner}}),/limit/);
 await service.save(f.people.Owner,{id:ids[0],revision:1,design:{...design(),owner}});
 await service.save(f.people.Owner,{id:randomUUID(),revision:0,design:{...design(),owner:{kind:'office',id:'spacing_guild'}}});
 manager=f.people.Other.id;assert.equal((await service.list(f.people.Other)).length,4);await service.save(f.people.Other,{id:ids[0],revision:2,design:{...design(),owner}});
 await assert.rejects(service.save(f.people.Owner,{id:ids[1],revision:1,design:{...design(),owner}}),/management/);
 for(const kind of ['clan','company','politics']){const organisation={kind,id:randomUUID()};const attempts=await Promise.allSettled(Array.from({length:11},()=>service.save(f.people.Other,{id:randomUUID(),revision:0,design:{...design(),owner:organisation}})));assert.equal(attempts.filter(r=>r.status==='fulfilled').length,10);assert.match(attempts.find(r=>r.status==='rejected').reason.message,/limit/);await service.save(f.people.Other,{id:randomUUID(),revision:0,design:{...design(),owner:{kind,id:randomUUID()}}});}
 assert.throws(()=>validateKitset({...design(),owner:{kind:'personal',id:f.people.Other.id}}),/Personal kits/);
 }finally{f.db.close();}
});


test('create and publish exposes an immutable kitset through the existing catalogue without minting item keys',async()=>{
 const f=await companyFixture();try{
  const {kitsetCatalogue}=await import('../node/kitset-catalogue.mjs');
  const {publicKitCatalogue}=await import('../node/kit-catalogue.mjs');
  await initializeKitsets(f.db);let permitted=true;const actor=f.people.Owner,service=createKitsets(f.db,f.keys,{authorize:async()=>permitted});
  const id=randomUUID(),original={...design(),owner:{kind:'office',id:'emperor'}};
  await service.save(actor,{id,revision:0,design:original});
  const publish={id,revision:1,priceMinor:4200,confirmed:true};
  await assert.rejects(service.publish(actor,{...publish,confirmed:false}),/Confirm/);
  const first=await service.publish(actor,publish);assert.equal(first.state,'published');assert.equal(first.purchaseAvailable,false);
  assert.equal((await service.publish(actor,publish)).replayed,true);
  assert.equal((await f.db.query('SELECT * FROM jarvis_kitset_listings')).length,1);
  assert.equal((await f.db.query("SELECT * FROM organisation_keys WHERE key_type='kit-definition'")).length,1);
  assert.equal((await f.db.query("SELECT * FROM organisation_keys WHERE key_type='item-definition'")).length,0);
  let catalogue=publicKitCatalogue({currency:'dunemarks',listings:await kitsetCatalogue(f.db)});
  assert.equal(catalogue.listings[0].name,original.name);assert.equal(catalogue.listings[0].priceCents,4200);assert.deepEqual(catalogue.listings[0].kitset.items,original.items);
  const updated={...original,name:'New draft name'};await service.save(actor,{id,revision:1,design:updated});
  assert.equal((await kitsetCatalogue(f.db))[0].name,original.name);
  await assert.rejects(service.publish(actor,publish),/changed/);
  const next=await service.publish(actor,{...publish,revision:2,priceMinor:4500});assert.equal(next.listingId,first.listingId);assert.equal(next.listingRevision,2);
  assert.equal((await kitsetCatalogue(f.db))[0].name,updated.name);
  permitted=false;await assert.rejects(service.publish(actor,{...publish,revision:2}),/management/);
  await f.db.query('UPDATE organisation_keys SET revoked_at=? WHERE id=?',[Date.now(),next.keyId]);assert.deepEqual(await kitsetCatalogue(f.db),[]);
 }finally{f.db.close();}
});
