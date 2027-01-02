import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {companyFixture} from './company-deed-fixture.mjs';
import {createGameOrganisations,createGameOrganisationsAPI,GAME_ORGANISATION_SCHEMA} from '../node/game-organisations.mjs';
import {worldGuardHomeRegion} from '../node/claim-worldguard.mjs';
test('company Home Block authority and receipt are atomic, idempotent and tied to actual game coordinates',async()=>{
 const f=await companyFixture();try{
  const id=await f.create(),uuid=randomUUID();await f.db.query('UPDATE site_game_links SET minecraft_uuid=? WHERE user_id=?',[uuid,f.people.Owner.id]);
  await f.db.query(GAME_ORGANISATION_SCHEMA);f.db.sqlite.exec('CREATE TABLE account_audit(id TEXT PRIMARY KEY,actor_id TEXT,action TEXT,details TEXT,created_at INT);CREATE TABLE jarvis_generated_instructions(key_id TEXT,action_id TEXT,created_at INT);');
  // Production exposes first() on transactions, not on the root MySQL adapter.
  const runtime={query:f.db.query.bind(f.db),prepare:f.db.prepare.bind(f.db),transaction:f.db.transaction.bind(f.db)};
  const service=createGameOrganisations(runtime,f.keys),input={action:'set-home',kind:'company',id,uuid,requestId:randomUUID(),authorityVersion:1,expectedRevision:0,confirmed:true,location:{server:'caladan',worldName:'caladan',worldUuid:randomUUID(),position:{x:8,y:64,z:8}}};
  const saved=await service.execute(input);assert.equal(saved.homeBlock.source,'minecraft');assert.equal(saved.homeBlock.revision,1);assert.equal((await service.execute(input)).replayed,true);
  assert.equal((await f.db.query("SELECT * FROM organisation_keys WHERE key_type='organisation-action'")).length,1);
  const held=createGameOrganisations(runtime,f.keys,{extraHomeReservations:async tx=>{assert.equal(typeof tx.query,'function');return [{attackerId:randomUUID(),defenderId:id}];}});
  await assert.rejects(held.execute({...input,requestId:randomUUID(),expectedRevision:1}),/paid Imperial raid/);
  assert.equal((await f.db.first('SELECT revision FROM site_claim_registry WHERE organisation_id=?',[id])).revision,1);
  await assert.rejects(service.execute({...input,requestId:randomUUID()}),/changed/);
  await assert.rejects(service.execute({...input,location:{...input.location,position:{x:24,y:64,z:8}}}),/already used/);
  f.db.sqlite.exec("CREATE TRIGGER fail_game_audit BEFORE INSERT ON account_audit BEGIN SELECT RAISE(ABORT,'audit down');END;");
  await assert.rejects(service.execute({...input,requestId:randomUUID(),expectedRevision:1}),/audit down/);
  assert.equal((await f.db.first('SELECT revision FROM site_claim_registry WHERE organisation_id=?',[id])).revision,1);
  f.db.sqlite.exec('DROP TRIGGER fail_game_audit');
  const snapshot=JSON.parse((await f.db.first('SELECT snapshot_json FROM site_claim_registry WHERE organisation_id=?',[id])).snapshot_json),home={...snapshot.homeBlock,revision:1,source:'minecraft'};
  let now=Date.UTC(2026,10,21,20,0);const state={clans:[],companies:[{id,lifecycle:'active',homeBlock:home}],offices:[],wars:[]};
  const travel=createGameOrganisations(runtime,f.keys,{clock:()=>now,readState:async()=>state}),journey={action:'travel-home',kind:'company',id,uuid,requestId:randomUUID(),authorityVersion:1};
  now+=5*60000;
  const wartime=createGameOrganisations(runtime,f.keys,{clock:()=>now,readState:async()=>state,extraWars:async()=>[{active:true}]});
  await assert.rejects(wartime.execute(journey),/Boarding/);
  const ticket=await travel.execute(journey);assert.equal(ticket.destination.server,'caladan');
  assert.equal((await travel.arrival({action:'arrive',uuid,server:'arrakis'})).pending,false);
  assert.equal((await travel.arrival({action:'arrive',uuid,server:'caladan'})).requestId,journey.requestId);
  await f.db.query('UPDATE site_company_deeds SET version=version+1 WHERE company_id=?',[id]);
  assert.equal((await travel.arrival({action:'arrive',uuid,server:'caladan'})).pending,false);
 }finally{f.db.close();}
});
test('private GUI endpoint denies browser authority and extra command fields before touching storage',async()=>{
 const api=createGameOrganisationsAPI({}, {},{GAME_LINK_SECRET:'x'.repeat(40)}),call=(body,token='x'.repeat(40))=>api(new Request('https://cp.dunerealms.com/internal/game/organisations',{method:'POST',headers:{authorization:'Bearer '+token,'content-type':'application/json'},body:JSON.stringify(body)}));
 assert.equal((await call({action:'list',uuid:randomUUID()},'browser')).status,401);
 assert.equal((await call({action:'list',uuid:randomUUID(),command:'op player'})).status,400);
 assert.equal((await call({action:'delivered',uuid:randomUUID(),server:'caladan',requestId:'invalid'})).status,400);
});
test('estate expansion uses the paid company entitlement, current deed, revision and idempotent organisation action',async()=>{
 const f=await companyFixture();try{
  const id=await f.create(),uuid=randomUUID();await f.db.query('UPDATE site_game_links SET minecraft_uuid=? WHERE user_id=?',[uuid,f.people.Owner.id]);await f.db.query(GAME_ORGANISATION_SCHEMA);f.db.sqlite.exec('CREATE TABLE account_audit(id TEXT PRIMARY KEY,actor_id TEXT,action TEXT,details TEXT,created_at INT);CREATE TABLE jarvis_generated_instructions(key_id TEXT,action_id TEXT,created_at INT);');
  const bank={first:async()=>({tier:'RCO_T3'})},service=createGameOrganisations(f.db,f.keys,{bank}),location={server:'caladan',worldName:'caladan',worldUuid:randomUUID(),position:{x:8,y:64,z:8}},home={action:'set-home',kind:'company',id,uuid,requestId:randomUUID(),authorityVersion:1,expectedRevision:0,confirmed:true,location};await service.execute(home);
  const input={...home,action:'expand-claim',requestId:randomUUID(),expectedRevision:1,direction:'north'},result=await service.execute(input);assert.equal(result.usedChunks,2);assert.equal(result.capacity,54);assert.equal((await service.execute(input)).replayed,true);
  const held=createGameOrganisations(f.db,f.keys,{bank,extraHomeReservations:async()=>[{attackerId:id,defenderId:randomUUID()}]});
  await assert.rejects(held.execute({...input,requestId:randomUUID(),expectedRevision:2}),/paid Imperial raid/);
  assert.equal((await f.db.first('SELECT revision FROM site_claim_registry WHERE organisation_id=?',[id])).revision,2);
  assert.equal(JSON.parse((await f.db.first('SELECT snapshot_json FROM site_claim_registry WHERE organisation_id=?',[id])).snapshot_json).tier,'RCO_T3');
  await assert.rejects(service.execute({...input,requestId:randomUUID()}),/changed/);await assert.rejects(service.execute({...input,direction:'west'}),/already used/);
  await assert.rejects(service.execute({...input,requestId:randomUUID(),expectedRevision:2,location:{...location,worldUuid:randomUUID()}}),/home planet/);
  const other=randomUUID(),position={x:24,y:64,z:8};await f.db.query("INSERT INTO site_claim_registry VALUES('company',?,?,1,2000)",[other,JSON.stringify({organisationId:other,source:'minecraft',usedChunks:1,homeBlock:{...location,worldUuid:location.worldUuid,position},estates:[{worldguard:worldGuardHomeRegion(other,position)}]})]);
  await assert.rejects(service.execute({...input,requestId:randomUUID(),expectedRevision:2,direction:'east'}),/overlaps/);
  f.db.sqlite.exec("CREATE TRIGGER fail_expansion_audit BEFORE INSERT ON account_audit BEGIN SELECT RAISE(ABORT,'audit down');END;");await assert.rejects(service.execute({...input,requestId:randomUUID(),expectedRevision:2,direction:'west'}),/audit down/);assert.equal((await f.db.first('SELECT revision FROM site_claim_registry WHERE organisation_id=?',[id])).revision,2);
 }finally{f.db.close();}
});

test('organisation branding returns the saved company logo only to an authorised member',async()=>{
 const f=await companyFixture();
 try{
  const id=await f.create(),owner=randomUUID(),outsider=randomUUID();
  await f.db.query('UPDATE site_game_links SET minecraft_uuid=? WHERE user_id=?',[owner,f.people.Owner.id]);
  const logo=Buffer.from('saved logo');
  await f.db.query('INSERT INTO site_company_emblems(company_id,image_blob,version,updated_by,updated_at) VALUES(?,?,?,?,?)',[id,logo,1,f.people.Owner.id,1]);
  const service=createGameOrganisations(f.db,f.keys,{normalizeLogo:async(bytes,options)=>{
   assert.deepEqual(Buffer.from(bytes),logo);
   assert.equal(options.png,true);
   return Buffer.from('converted logo');
  }});
  assert.deepEqual(await service.branding({kind:'company',id,uuid:owner}),{ok:true,logoPng:Buffer.from('converted logo').toString('base64'),mentat:null});
  await assert.rejects(service.branding({kind:'company',id,uuid:outsider}),/Link an active/);
 }finally{f.db.close();}
});
