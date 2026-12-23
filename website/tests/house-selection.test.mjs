import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {companyFixture} from './company-deed-fixture.mjs';
import {CHARACTER_SCHEMA,createCharacterChoice} from '../control-panel/character-choice.mjs';
import {HOUSE_SELECTION_SCHEMA,createHouseSelection,createHouseSelectionAPI} from '../node/house-selection.mjs';
import {createPanel} from '../control-panel/server.mjs';
import {LocalD1} from './d1-adapter.mjs';
test('actual panel router exposes only the authenticated game House endpoint',async()=>{const db=new LocalD1();try{
 const app=createPanel(db);const response=await app(new Request('https://cp.dunerealms.com/internal/game/house',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({action:'read',uuid:randomUUID()})}));assert.equal(response.status,401);
 }finally{db.close();}});
async function fixture(){const f=await companyFixture();await f.db.query(CHARACTER_SCHEMA);await f.db.query(HOUSE_SELECTION_SCHEMA);await f.db.query('CREATE TABLE account_audit(id TEXT,actor_id TEXT,action TEXT,details TEXT,created_at INT)');const uuid=randomUUID();await f.db.query('UPDATE site_game_links SET minecraft_uuid=? WHERE user_id=?',[uuid,f.people.Owner.id]);return {...f,uuid,service:createHouseSelection(f.db,f.keys)};}

test('website confirmation uses the same HOUSE instrument and keeps its existing change authority',async()=>{const f=await fixture();try{
 const webService=createHouseSelection(f.db,f.keys,{allowChange:true,source:'website-house-selector'});
 const route=createCharacterChoice(f.db,{authenticate:async()=>f.people.Owner,access:async()=>({nodes:['web.menu.game']}),selectionService:webService});
 const post=(faction,version)=>route(new Request('https://cp.dunerealms.com/api/account/character',{method:'POST',headers:{origin:'https://cp.dunerealms.com','content-type':'application/json'},body:JSON.stringify({faction,version,confirmed:true})}));
 let response=await post('atreides',0);assert.equal(response.status,200);let saved=await response.json();assert.ok(saved.keyId);assert.equal((await f.service.read(f.uuid)).keyId,saved.keyId);
 const webRead=await (await route(new Request('https://cp.dunerealms.com/api/account/character'))).json();assert.equal(webRead.keyId,saved.keyId);assert.equal(webRead.gameSync,'key_recorded');
 response=await post('fremen',1);assert.equal(response.status,200);saved=await response.json();assert.equal((await f.service.read(f.uuid)).selection,'fremen');assert.equal((await f.service.read(f.uuid)).keyId,saved.keyId);
 await assert.rejects(webService.choose({uuid:f.uuid,faction:'fremen',version:2,confirmed:true,requestId:randomUUID()},{expectedAccountId:f.people.Other.id}),/link changed/);
 }finally{f.db.close();}});
test('confirmed game selection writes a non-redeemable HOUSE key and existing web choice atomically; replay cannot duplicate',async()=>{const f=await fixture();try{
 const request={uuid:f.uuid,faction:'atreides',version:0,confirmed:true,requestId:randomUUID()};
 const before=await f.service.read(f.uuid);assert.equal(before.selection,null);assert.equal(before.choices.length,5);
 const result=await f.service.choose(request);assert.equal(result.selection,'atreides');assert.equal(result.mentat.name,'Thufir Hawat');assert.ok(result.keyId);assert.equal(result.version,1);
 assert.equal((await f.service.choose(request)).keyId,result.keyId);assert.equal((await f.db.query('SELECT * FROM organisation_keys')).length,1);assert.equal((await f.db.query('SELECT faction FROM site_character_choices'))[0].faction,'atreides');
 await assert.rejects(f.service.choose({...request,faction:'ordos'}),/conflict/);
 await assert.rejects(f.service.choose({...request,requestId:randomUUID(),version:1,faction:'ordos'}),/already chosen/);
 await assert.rejects(f.keys.issue({accountId:f.people.Owner.id,keyType:'character-allegiance',scopeId:'arbitrary'}),/adapter/);
 const key=(await f.keys.list(f.people.Owner.id))[0];await assert.rejects(f.keys.consume({accountId:f.people.Owner.id,keyType:'character-allegiance',code:key.code,targetId:f.people.Owner.id,requestId:randomUUID(),apply:async()=>assert.fail('must not redeem')}),/cannot be redeemed/);
 }finally{f.db.close();}});
test('lost or changed links, system accounts, stale revisions and failed audit cannot mutate House state',async()=>{const f=await fixture();try{
 const request={uuid:f.uuid,faction:'fremen',version:0,confirmed:true,requestId:randomUUID()};
 await assert.rejects(f.service.choose({...request,version:2}),/changed/);
 f.db.sqlite.exec("CREATE TRIGGER fail_house_audit BEFORE INSERT ON account_audit BEGIN SELECT RAISE(ABORT,'audit unavailable');END;");
 await assert.rejects(f.service.choose(request),/audit unavailable/);assert.equal((await f.db.query('SELECT * FROM site_character_choices')).length,0);assert.equal((await f.db.query('SELECT * FROM organisation_keys')).length,0);
 f.db.sqlite.exec('DROP TRIGGER fail_house_audit');await f.db.query("UPDATE site_accounts SET role='system_account' WHERE id=?",[f.people.Owner.id]);await assert.rejects(f.service.choose(request),/personal/);
 await f.db.query("UPDATE site_accounts SET role='player' WHERE id=?",[f.people.Owner.id]);await f.db.query('UPDATE site_game_links SET minecraft_uuid=? WHERE user_id=?',[randomUUID(),f.people.Owner.id]);await assert.rejects(f.service.choose(request),/personal/);
 }finally{f.db.close();}});
test('game endpoint rejects browser access, forged fields and unknown Houses; read never issues a key',async()=>{const f=await fixture();try{
 const secret='a'.repeat(40),api=createHouseSelectionAPI(f.db,f.keys,{GAME_LINK_SECRET:secret});
 const call=(body,token=secret)=>api(new Request('https://cp.dunerealms.com/internal/game/house',{method:'POST',headers:{'Content-Type':'application/json',Authorization:'Bearer '+token},body:JSON.stringify(body)}));
 assert.equal((await call({action:'read',uuid:f.uuid},'browser')).status,401);
 assert.equal((await call({action:'read',uuid:f.uuid,accountId:f.people.Other.id})).status,400);
 assert.equal((await call({action:'choose',uuid:f.uuid,faction:'bene',version:0,confirmed:true,requestId:randomUUID()})).status,400);
 assert.equal((await call({action:'read',uuid:f.uuid})).status,200);assert.equal((await f.db.query('SELECT * FROM organisation_keys')).length,0);
 }finally{f.db.close();}});
