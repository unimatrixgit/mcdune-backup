import {openStarterKitDelivery} from '../node/starter-kit-delivery.mjs';
import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {companyFixture} from './company-deed-fixture.mjs';
import {initializeProgression} from '../node/progression-schema.mjs';
import {QUEST_DEFINITIONS} from '../node/progression-definitions.mjs';
import {createProgressionRuntime} from '../node/progression-runtime.mjs';
import {initializeStarterKitEvents,createStarterKitEvents,verifiedStarterKitEvidence} from '../node/starter-kit-events.mjs';
import {ensureStarterKitRewardPolicy,syncStarterKitRewards} from '../node/starter-kit-rewards.mjs';
import {createStarterKitEventAPI} from '../node/starter-kit-api.mjs';
import {defaultKitEquipment} from '../control-panel/public/kit-design-model.mjs';
import {STARTER_REPAIR_PARTS,STARTER_KIT_POLICY} from '../control-panel/public/starter-kit-policy.mjs';
import {STAFF_OFFICE_ACCOUNT_ID} from '../node/organisation-keys.mjs';
async function fixture({cap=70}={}){
 const f=await companyFixture();await initializeProgression(f.db);await initializeStarterKitEvents(f.db);f.db.starterKitEventsEnabled=true;
 await f.db.query('CREATE TABLE site_character_choices(user_id TEXT,minecraft_uuid TEXT,faction TEXT)');
 for(const p of Object.values(f.people)){await f.db.query('UPDATE site_game_links SET minecraft_uuid=? WHERE user_id=?',[randomUUID(),p.id]);const link=await f.db.first('SELECT minecraft_uuid FROM site_game_links WHERE user_id=?',[p.id]);await f.db.query("INSERT INTO site_character_choices VALUES(?,?,'atreides')",[p.id,link.minecraft_uuid]);}
 const now=Date.now(),user=f.people.Member,link=await f.db.first('SELECT minecraft_uuid FROM site_game_links WHERE user_id=?',[user.id]);
 await f.db.query("INSERT INTO jarvis_progression_seasons(season_id,starts_at,ends_at,level_cap,curve_base,state) VALUES('S01',?,?,?,25,'active')",[now-10000,now+86400000,cap]);
 for(const d of QUEST_DEFINITIONS.filter(d=>['faction-kit','starter-kit-repair'].includes(d.metric)))await f.db.query('INSERT INTO jarvis_quest_config(definition_id,revision,xp,reward_json,updated_by,updated_at) VALUES(?,1,?,NULL,?,?)',[d.id,d.xp,user.id,now]);
 const producer={},events=createStarterKitEvents(f.db,f.keys,{clock:()=>now,authorizeProducer:async actor=>actor===producer}),runtime=createProgressionRuntime(f.db,null,f.keys,{clock:()=>now});
 const acquired={eventId:randomUUID(),uuid:link.minecraft_uuid,seasonId:'S01',kind:'acquired',occurredAt:now,kitInstanceId:randomUUID(),blueprintId:randomUUID(),blueprintVersion:3,faction:'atreides',snapshot:{name:'Faction Stillsuit',quality:'common',commerceKind:'faction_sale',color:'#336633',lore:['The original faction kit.'],equipment:defaultKitEquipment()},remainingDurabilityBps:5000};
 const repair=keyId=>({eventId:randomUUID(),uuid:link.minecraft_uuid,seasonId:'S01',kind:'repaired',occurredAt:now+1,kitInstanceId:acquired.kitInstanceId,acquisitionKeyId:keyId,parts:STARTER_REPAIR_PARTS.map(p=>({id:p.id,quantity:p.quantity})),damagedKitSurrendered:true});
 const deliveries=new Map();let fail=false;const postgres={async query(sql,args){if(fail)throw Error('Inventory unavailable');if(sql.startsWith('INSERT')){if(deliveries.has(args[0]))return {rowCount:0};deliveries.set(args[0],{buyer_uuid:args[1],snapshot_json:args[2],snapshot_hash:args[3],delivered_at:null});return {rowCount:1};}return {rows:[deliveries.get(args[0])].filter(Boolean)};}};
 return {...f,now,user,producer,events,runtime,acquired,repair,postgres,deliveries,outage:value=>fail=value};
}
async function claimAcquisition(f){const a=await f.events.record(f.producer,f.acquired);await f.runtime.collect(f.user);await f.runtime.quests.claim(f.user,{definitionId:'S1-H-01',revision:1,requestId:randomUUID()});return a;}
async function claimRepair(f,keyId){const receipt=await f.events.record(f.producer,f.repair(keyId));await f.runtime.collect(f.user);const claim={definitionId:'S1-H-02',revision:2,requestId:randomUUID()};await f.runtime.quests.claim(f.user,claim);await f.runtime.quests.claim(f.user,claim);return receipt;}
test('Q0 and its four parts use one shared definition; only bound trusted events record acquisition and physical surrender',async()=>{
 const f=await fixture();try{
  assert.equal(STARTER_KIT_POLICY.remainingDurabilityBps,5000);assert.equal(STARTER_REPAIR_PARTS.length,4);assert.deepEqual(QUEST_DEFINITIONS.find(d=>d.id==='S1-H-02').requires,['S1-H-01']);
  await assert.rejects(f.events.record(f.user,f.acquired),/producer/);await assert.rejects(f.events.record(f.producer,{...f.acquired,remainingDurabilityBps:10000}),/half durability/);
  const a=await f.events.record(f.producer,f.acquired);assert.equal((await f.events.record(f.producer,f.acquired)).replayed,true);
  const priorName=f.acquired.snapshot.name;f.acquired.snapshot.name='Changed blueprint';assert.equal((await verifiedStarterKitEvidence(f.db,f.user.id,'S01')).acquisition.snapshot.name,priorName);f.acquired.snapshot.name=priorName;
  await assert.rejects(f.events.record(f.producer,{...f.acquired,eventId:randomUUID()}),/conflict/);
  const repair=f.repair(a.keyId);for(const bad of [{...repair,damagedKitSurrendered:false},{...repair,parts:repair.parts.slice(1)},{...repair,parts:[repair.parts[0],repair.parts[0],...repair.parts.slice(2)]},{...repair,kitInstanceId:randomUUID()}])await assert.rejects(f.events.record(f.producer,bad));
  assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_starter_kit_events')).n,1);
  const r=await f.events.record(f.producer,repair),proof=await verifiedStarterKitEvidence(f.db,f.user.id,'S01');assert.equal(proof.repairKeyId,r.keyId);assert.equal(proof.acquisitionKeyId,a.keyId);assert.equal(proof.acquisition.snapshot.equipment.version,3);
 }finally{f.db.close();}
});
test('real QST claims reuse the existing reward outbox and deliver one intact snapshot only after a durable inventory acknowledgement',async()=>{
 const f=await fixture();try{
  await ensureStarterKitRewardPolicy(f.db,f.keys,{clock:()=>f.now});assert.equal((await ensureStarterKitRewardPolicy(f.db,f.keys,{clock:()=>f.now})).replayed,true);
  const a=await claimAcquisition(f);await assert.rejects(f.runtime.quests.claim(f.user,{definitionId:'S1-H-02',revision:2,requestId:randomUUID()}),/not complete/);
  await claimRepair(f,a.keyId);assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_quest_reward_jobs')).n,1);
  const pending=(await f.db.first('SELECT key_id FROM jarvis_quest_reward_jobs')).key_id;f.deliveries.set(pending,{buyer_uuid:randomUUID(),snapshot_hash:'b'.repeat(64),delivered_at:f.now});assert.equal((await syncStarterKitRewards(f.db,f.postgres)).retained,1);assert.equal((await f.db.first('SELECT state FROM jarvis_quest_reward_jobs')).state,'queued');f.deliveries.delete(pending);
  f.outage(true);assert.equal((await syncStarterKitRewards(f.db,f.postgres)).retained,1);assert.equal(f.deliveries.size,0);f.outage(false);
  const query=f.db.query.bind(f.db);let interrupt=true;f.db.query=async(sql,args=[])=>{if(interrupt&&sql.startsWith('UPDATE jarvis_quest_reward_jobs')){interrupt=false;throw Error('Lost central acknowledgement after inventory commit');}return query(sql,args);};
  assert.deepEqual(await syncStarterKitRewards(f.db,f.postgres),{queued:1,acknowledged:0,retained:1});assert.equal(f.deliveries.size,1);assert.equal((await f.db.first('SELECT state FROM jarvis_quest_reward_jobs')).state,'queued');
  assert.deepEqual(await syncStarterKitRewards(f.db,f.postgres),{queued:0,acknowledged:0,retained:0});assert.equal((await f.db.first('SELECT state FROM jarvis_quest_reward_jobs')).state,'delivery_queued');
  assert.equal((await syncStarterKitRewards(f.db,f.postgres)).queued,0);assert.equal(f.deliveries.size,1);const [keyId,delivery]=[...f.deliveries][0];const snapshot=JSON.parse(delivery.snapshot_json);assert.equal(snapshot.name,f.acquired.snapshot.name);assert.equal(snapshot.equipment.version,3);assert.equal(snapshot.remainingDurabilityBps,undefined,'The existing intact-kit renderer receives its original supported snapshot');
  delivery.delivered_at=f.now+10;assert.equal((await syncStarterKitRewards(f.db,f.postgres)).acknowledged,1);assert.equal((await f.db.first('SELECT state FROM jarvis_quest_reward_jobs WHERE key_id=?',[keyId])).state,'delivered');assert.equal((await syncStarterKitRewards(f.db,f.postgres)).acknowledged,0);
 }finally{f.db.close();}
});
test('XP-threshold completion can queue its reward but cannot invent consumed repair parts or an intact kit',async()=>{
 const f=await fixture({cap:3});try{
  await ensureStarterKitRewardPolicy(f.db,f.keys,{clock:()=>f.now});const a=await claimAcquisition(f);
  await f.runtime.quests.claim(f.user,{definitionId:'S1-H-02',revision:2,requestId:randomUUID()});assert.equal((await syncStarterKitRewards(f.db,f.postgres)).retained,1);assert.equal(f.deliveries.size,0);
  await f.events.record(f.producer,f.repair(a.keyId));assert.equal((await syncStarterKitRewards(f.db,f.postgres)).queued,1);assert.equal(f.deliveries.size,1);
 }finally{f.db.close();}
});
test('revoked source keys and mismatched inventory receipts never grant another kit, and custom rewards are preserved',async()=>{
 const f=await fixture();try{
  await ensureStarterKitRewardPolicy(f.db,f.keys,{clock:()=>f.now});const a=await claimAcquisition(f),repair=await claimRepair(f,a.keyId);
  await f.keys.revoke({accountId:STAFF_OFFICE_ACCOUNT_ID,keyId:repair.keyId,authorize:async()=>true});assert.equal((await syncStarterKitRewards(f.db,f.postgres)).retained,1);assert.equal(f.deliveries.size,0);
  await f.db.query("UPDATE jarvis_quest_config SET reward_json='{}' WHERE definition_id='S1-H-02'");await assert.rejects(ensureStarterKitRewardPolicy(f.db,f.keys,{clock:()=>f.now}),/requires review/);assert.equal((await f.db.first("SELECT reward_json FROM jarvis_quest_config WHERE definition_id='S1-H-02'")).reward_json,'{}');
 }finally{f.db.close();}
});
test('equipment API uses existing private game authority; a website session, stale identity or extra fields cannot assert an inventory event',async()=>{
 const f=await fixture();try{
  const secret='a'.repeat(64),api=createStarterKitEventAPI(f.db,f.keys,{GAME_LINK_SECRET:secret},{clock:()=>f.now}),send=(body,auth)=>api(new Request('https://cp.dunerealms.com/internal/equipment/starter-event',{method:'POST',headers:{'Content-Type':'application/json',...(auth?{Authorization:'Bearer '+auth}:{})},body:JSON.stringify(body)}));
  assert.equal((await send(f.acquired)).status,401);assert.equal((await send({...f.acquired,accountId:f.user.id},secret)).status,409);
  await f.db.query('DELETE FROM site_game_links WHERE user_id=?',[f.user.id]);assert.equal((await send(f.acquired,secret)).status,409);assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_starter_kit_events')).n,0);
 }finally{f.db.close();}
});

test('unsafe snapshots, wrong faction or expired seasons cannot manufacture physical equipment facts',async()=>{
 const f=await fixture();try{
  const missing=await f.runtime.collect(f.user);assert.deepEqual(missing.sources.find(s=>s.name==='starter-equipment').pendingMetrics,['faction-kit','starter-kit-repair']);
  for(const bad of [{...f.acquired,faction:'harkonnen'},{...f.acquired,snapshot:{...f.acquired.snapshot,command:'give'}},{...f.acquired,occurredAt:f.now+30001}])await assert.rejects(f.events.record(f.producer,bad));
  await f.db.query("UPDATE jarvis_progression_seasons SET ends_at=? WHERE season_id='S01'",[f.now-1]);await assert.rejects(f.events.record(f.producer,f.acquired),/active source season/);assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_starter_kit_events')).n,0);
 }finally{f.db.close();}
});

test('the existing scheduler connects only the private configured kit inventory; configuration failures retain reward jobs',async()=>{
 const f=await fixture();try{
  await ensureStarterKitRewardPolicy(f.db,f.keys,{clock:()=>f.now});const a=await claimAcquisition(f);await claimRepair(f,a.keyId);let created=0,closed=0;
  const config={postgres:{host:'127.0.0.1',port:15432,database:'inventory',user:'fixture',password:'fixture-secret'}},createPool=async()=>{created++;return {...f.postgres,async end(){closed++;}};},logger={warn(){}};
  const denied=await openStarterKitDelivery(f.db,{}, {readConfig:async()=>({mode:0o644,config}),createPool,logger});assert.equal(denied.configured,false);assert.equal(created,0);assert.equal((await denied.drain()).retained,1);assert.equal((await f.db.first('SELECT state FROM jarvis_quest_reward_jobs')).state,'queued');
  const good=await openStarterKitDelivery(f.db,{}, {readConfig:async()=>({mode:0o640,config}),createPool,logger});assert.equal(good.configured,true);assert.equal((await good.drain()).queued,1);await good.close();assert.equal(closed,1);
 }finally{f.db.close();}
});
