import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {companyFixture} from './company-deed-fixture.mjs';
import {initializeEntityState,createEntityStateKeys,validateEntityState} from '../node/entity-state-keys.mjs';
import {STAFF_OFFICE_ACCOUNT_ID} from '../node/organisation-keys.mjs';
async function fixture(){const f=await companyFixture();await initializeEntityState(f.db);const actor=f.people.Owner;
 const service=createEntityStateKeys(f.db,f.keys,{clock:()=>1000,authorizeEvent:async a=>a.id===actor.id,authorizeRead:async a=>a.id===actor.id,authorizeEvidence:async a=>a.id===actor.id});
 const event={eventId:randomUUID(),source:'verified-test',action:'death',targetUuid:randomUUID(),targetKind:'player',entityType:'minecraft:player',actorUuid:randomUUID(),cause:'player_attack',scope:'arrakis',world:'arrakis',occurredAt:900,references:{missionId:'assassination-1'},attributes:{loreDeath:true}};
 return {...f,actor,service,event};}
test('ESK records one verified event, rejects changed replay and is a non-redeemable system key',async()=>{const f=await fixture();try{
 const one=await f.service.record(f.actor,f.event);assert.equal((await f.service.record(f.actor,f.event)).keyId,one.keyId);assert.equal((await f.db.query('SELECT key_id FROM jarvis_entity_state_events')).length,1);
 assert.equal((await f.service.get(f.actor,one.keyId)).targetUuid,f.event.targetUuid);
 await assert.rejects(f.service.record(f.actor,{...f.event,cause:'lava'}),/conflict/);
 await assert.rejects(f.service.record(f.people.Member,{...f.event,eventId:randomUUID()}),/issuer/);
 const key=(await f.keys.list(STAFF_OFFICE_ACCOUNT_ID)).find(k=>k.id===one.keyId);assert.ok(key.code.startsWith('ESK-'));
 await assert.rejects(f.keys.consume({accountId:STAFF_OFFICE_ACCOUNT_ID,keyType:'entity-state',code:key.code,targetId:f.actor.id,requestId:randomUUID(),apply:async()=>{throw Error('must not run');}}),/cannot be redeemed/);
 }finally{f.db.close();}});
test('one death supports independent quest and deed receipts, once per consumer reference; failed work rolls back',async()=>{const f=await fixture();try{
 const {keyId}=await f.service.record(f.actor,f.event);let count=0;const request={keyId,consumer:'quest',referenceId:'quest-1',conditions:{action:'death',targetUuid:f.event.targetUuid}};
 assert.equal((await f.service.useEvidence(f.actor,request,async()=>({n:++count}))).replayed,false);
 assert.equal((await f.service.useEvidence(f.actor,request,async()=>({n:++count}))).replayed,true);assert.equal(count,1);
 await f.service.useEvidence(f.actor,{...request,consumer:'deed',referenceId:'deed-1'},async()=>({n:++count}));assert.equal(count,2);
 await assert.rejects(f.service.useEvidence(f.actor,{...request,referenceId:'wrong',conditions:{action:'ban'}},async()=>++count),/objective/);
 await assert.rejects(f.service.useEvidence(f.actor,{...request,referenceId:'fails'},async()=>{throw Error('domain failed');}),/domain failed/);
 assert.equal((await f.db.query('SELECT * FROM jarvis_entity_state_receipts')).length,2);
 }finally{f.db.close();}});
test('mob/environment deaths and linked respawn/unban retain history without inventing a killer',async()=>{const f=await fixture();try{
 const death=await f.service.record(f.actor,{...f.event,targetKind:'mob',entityType:'minecraft:zombie',actorUuid:null,cause:'lava'});
 const respawn=await f.service.record(f.actor,{...f.event,eventId:randomUUID(),targetKind:'mob',entityType:'minecraft:zombie',actorUuid:null,cause:'respawn',action:'respawn',previousKeyId:death.keyId,occurredAt:950});assert.ok(respawn.keyId);
 await assert.rejects(f.service.record(f.actor,{...f.event,eventId:randomUUID(),action:'unban',previousKeyId:death.keyId}),/transition/);
 assert.throws(()=>validateEntityState({...f.event,targetKind:'mob',action:'ban'}),/target/);
 assert.throws(()=>validateEntityState({...f.event,xp:999}),/fields/);
 assert.throws(()=>validateEntityState({...f.event,attributes:{sql:{text:'x'}}}),/attribute/);
 }finally{f.db.close();}});
