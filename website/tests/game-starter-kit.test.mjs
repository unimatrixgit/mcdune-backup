import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {companyFixture} from './company-deed-fixture.mjs';import {initializeKitsets} from '../node/kitsets.mjs';import {GAME_ORGANISATION_SCHEMA} from '../node/game-organisations.mjs';
import {initializeProgression} from '../node/progression-schema.mjs';import {QUEST_DEFINITIONS} from '../node/progression-definitions.mjs';import {createProgressionRuntime} from '../node/progression-runtime.mjs';
import {initializeStarterKitEvents,verifiedStarterKitEvidence} from '../node/starter-kit-events.mjs';import {ensureStarterKitRewardPolicy,syncStarterKitRewards} from '../node/starter-kit-rewards.mjs';import {createGameStarterKit} from '../node/game-starter-kit.mjs';
async function fixture(){
 const f=await companyFixture();await initializeKitsets(f.db);await f.db.query(GAME_ORGANISATION_SCHEMA);await initializeProgression(f.db);await initializeStarterKitEvents(f.db);f.db.starterKitEventsEnabled=true;
 await f.db.query('CREATE TABLE site_character_choices(user_id TEXT,minecraft_uuid TEXT,faction TEXT)');const user=f.people.Member,uuid=randomUUID(),now=Date.now();await f.db.query('UPDATE site_game_links SET minecraft_uuid=? WHERE user_id=?',[uuid,user.id]);await f.db.query("INSERT INTO site_character_choices VALUES(?,?,'atreides')",[user.id,uuid]);
 await f.db.query("INSERT INTO jarvis_progression_seasons(season_id,starts_at,ends_at,level_cap,curve_base,state) VALUES('S01',?,?,70,25,'active')",[now-10000,now+86400000]);
 for(const d of QUEST_DEFINITIONS.filter(d=>['faction-kit','starter-kit-repair'].includes(d.metric)))await f.db.query('INSERT INTO jarvis_quest_config(definition_id,revision,xp,reward_json,updated_by,updated_at) VALUES(?,1,?,NULL,?,?)',[d.id,d.xp,user.id,now]);
 await ensureStarterKitRewardPolicy(f.db,f.keys,{clock:()=>now});
 const service=createGameStarterKit(f.db,f.keys,{GAME_LINK_SECRET:'s'.repeat(64)},{clock:()=>now}),runtime=createProgressionRuntime(f.db,null,f.keys,{clock:()=>now});
 const input=operation=>({uuid,requestId:randomUUID(),npcUuid:randomUUID(),server:'caladan',operation});
 const proof=(permit,kind)=>({eventId:permit.requestId,uuid,kind,server:'caladan',occurredAt:now});
 return{...f,user,uuid,now,service,runtime,input,proof};
}
test('preparing a House kit records one instruction, never physical progress or inventory',async()=>{
 const f=await fixture();try{const a=await f.service.prepare(f.user,f.input('obtain')),b=await f.service.prepare(f.user,f.input('obtain'));assert.equal(a.requestId,b.requestId);assert.equal(a.instanceId,b.instanceId);assert.equal(a.items.length,5);assert.equal(a.remainingDurabilityBps,5000);assert.equal(await verifiedStarterKitEvidence(f.db,f.user.id,'S01'),null);
 assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_kitset_versions')).n,1);assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_game_organisation_actions')).n,1);await assert.rejects(f.service.prepare(f.user,f.input('repair')),/acquisition/);
 }finally{f.db.close();}
});
test('actual inventory receipts bind acquisition and repair to the original instance, with safe replay',async()=>{
 const f=await fixture();try{const obtain=await f.service.prepare(f.user,f.input('obtain')),acquired=await f.service.record(f.proof(obtain,'starter_acquired'));assert.equal(acquired.eventId,obtain.requestId);assert.equal((await f.service.record(f.proof(obtain,'starter_acquired'))).replayed,true);
 const repair=await f.service.prepare(f.user,f.input('repair'));assert.equal(repair.instanceId,obtain.instanceId);assert.equal(repair.parts.length,4);await assert.rejects(f.service.record(f.proof(repair,'starter_acquired')),/match/);
 await f.service.record(f.proof(repair,'starter_repaired'));const evidence=await verifiedStarterKitEvidence(f.db,f.user.id,'S01');assert.equal(evidence.acquisitionKeyId,acquired.keyId);assert.equal(evidence.repair.kitInstanceId,obtain.instanceId);assert.equal(evidence.acquisition.snapshot.version,2);
 }finally{f.db.close();}
});
test('real repair claims use the current central kit delivery and require its durable receipt to close',async()=>{
 const f=await fixture();try{const obtain=await f.service.prepare(f.user,f.input('obtain'));await f.service.record(f.proof(obtain,'starter_acquired'));await f.runtime.collect(f.user);await f.runtime.quests.claim(f.user,{definitionId:'S1-H-01',revision:1,requestId:randomUUID()});
 const repair=await f.service.prepare(f.user,f.input('repair'));await f.service.record(f.proof(repair,'starter_repaired'));await f.runtime.collect(f.user);await f.runtime.quests.claim(f.user,{definitionId:'S1-H-02',revision:2,requestId:randomUUID()});
 let legacyCalls=0;assert.deepEqual(await syncStarterKitRewards(f.db,{query:async()=>{legacyCalls++;throw Error('Retired inventory path');}}),{queued:0,acknowledged:0,retained:0});assert.equal(legacyCalls,0);
 const [grant]=await f.service.pendingRepairs(f.uuid,'caladan'),data=JSON.parse(Buffer.from(grant.payload,'base64'));assert.equal(data.items.length,5);assert.equal(data.action,'items.kitset-grant');
 await f.service.acknowledgeRepairs(f.uuid,'caladan',[randomUUID()]);assert.equal((await f.service.pendingRepairs(f.uuid,'caladan')).length,1);
 await f.service.acknowledgeRepairs(f.uuid,'caladan',[data.recipients[0].receiptId]);assert.equal((await f.service.pendingRepairs(f.uuid,'caladan')).length,0);assert.equal((await f.db.first('SELECT state FROM jarvis_quest_reward_jobs')).state,'delivered');
 }finally{f.db.close();}
});
test('changed link, source key, House or instruction data cannot manufacture starter facts',async()=>{
 const f=await fixture();try{const obtain=await f.service.prepare(f.user,f.input('obtain'));await assert.rejects(f.service.prepare(f.people.Other,f.input('obtain')),/identity/);await assert.rejects(f.service.record({...f.proof(obtain,'starter_acquired'),uuid:randomUUID()}));
 await f.db.query("UPDATE site_character_choices SET faction='harkonnen' WHERE user_id=?",[f.user.id]);await assert.rejects(f.service.record(f.proof(obtain,'starter_acquired')),/match/);await f.db.query("UPDATE site_character_choices SET faction='atreides' WHERE user_id=?",[f.user.id]);
 await f.db.query("UPDATE jarvis_game_organisation_actions SET result_json='{}' WHERE request_id=?",[obtain.requestId]);await assert.rejects(f.service.record(f.proof(obtain,'starter_acquired')),/unavailable/);assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_starter_kit_events')).n,0);
 }finally{f.db.close();}
});
test('starter reward lookup leaves unrelated gifts available for players without a House or active starter season',async()=>{
 const f=await fixture();try{await f.db.query('DELETE FROM site_character_choices WHERE user_id=?',[f.user.id]);assert.deepEqual(await f.service.pendingRepairs(f.uuid,'caladan'),[]);await f.service.acknowledgeRepairs(f.uuid,'caladan',[randomUUID()]);await f.db.query("UPDATE jarvis_progression_seasons SET state='closed'");assert.deepEqual(await f.service.pendingRepairs(f.uuid,'caladan'),[]);}finally{f.db.close();}
});
test('starter journal access needs no NPC and retains the once-only bound instruction',async()=>{
 const f=await fixture();try{const {npcUuid,...input}=f.input('obtain');const journal=await f.service.prepare(f.user,{...input,access:'journal'});assert.equal(journal.access,'journal');assert.equal(journal.npcUuid,undefined);const old=await f.service.prepare(f.user,f.input('obtain'));assert.equal(old.requestId,journal.requestId);assert.equal(old.instanceId,journal.instanceId);await assert.rejects(f.service.prepare(f.user,input),/confirmed starter journal/);await assert.rejects(f.service.prepare(f.user,{...input,access:'journal',npcUuid}),/confirmed starter journal/);}
 finally{f.db.close();}
});
