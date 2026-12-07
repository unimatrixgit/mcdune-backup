import {activeSmugglerPermit} from '../node/smuggler-passage.mjs';
import {createPOLCargoService} from '../node/pol-cargo-service.mjs';
import {DatabaseSync} from 'node:sqlite';
import {collectPOLAcquisition} from '../node/pol-acquisition-evidence.mjs';
import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {systemCharacterFixture} from './system-character-fixture.mjs';
import {initializeProgression} from '../node/progression-schema.mjs';
import {ensureProgressionPolicy} from '../node/progression-policy.mjs';
import {initializePOLProgression,ensurePOLProgressionPolicy,ensurePOLRepeatablePolicy,ensureFaunaQuestPolicy,ensureBountyQuestPolicy,ensureSpiceUpgradeQuestPolicy} from '../node/progression-pol.mjs';
import {initializePOLActivityEvents,createPOLActivityEvents} from '../node/pol-activity-events.mjs';
import {initializeEntityState} from '../node/entity-state-keys.mjs';
import {createGameQuestEventsAPI} from '../node/game-quest-events.mjs';
import {createPOLProgressionRuntime} from '../node/progression-pol-runtime.mjs';
import {ensurePOLMentorPolicy} from '../node/pol-mentor-rewards.mjs';
import {createGameQuestsAPI} from '../node/game-quests.mjs';
import {meatTurninEvent} from '../node/fremen-meat-turnin.mjs';
import {bountyEvent} from '../node/bounty-quest-evidence.mjs';
import {supplyEvent} from '../node/pol-supply-evidence.mjs';
import {createPOLDossiers,POL_DOSSIER_SCHEMA} from '../node/pol-dossier-evidence.mjs';
import {createPOLCargoMissions,POL_CARGO_SCHEMA} from '../node/pol-cargo-missions.mjs';
import {createPOLCoopCargo,POL_COOP_CARGO_SCHEMA} from '../node/pol-coop-cargo.mjs';
import {FREMEN_FAUNA_TRACKS,FREMEN_HUSBANDRY_BRANCH} from '../control-panel/public/cp-v2/cp-v2-fremen-husbandry.mjs';
const secret='fremen-native-observation-test-secret-32';
async function setup(){
 const f=await systemCharacterFixture();let now=2000;const clock=()=>now;await f.characters.provision(f.people.Owner,'stilgar');await f.characters.provision(f.people.Owner,'shadout_mapes');await f.characters.provision(f.people.Owner,'chani');await f.characters.provision(f.people.Owner,'liet_kynes');await f.characters.provision(f.people.Owner,'gurney_halleck');
 await initializeProgression(f.db);await ensureProgressionPolicy(f.db,f.keys,{clock});await initializePOLProgression(f.db);await ensurePOLProgressionPolicy(f.db,f.keys,{clock});await ensurePOLRepeatablePolicy(f.db,f.keys,{clock});await ensureFaunaQuestPolicy(f.db,f.keys,{clock});await initializePOLActivityEvents(f.db);await initializeEntityState(f.db);f.db.polActivityEventsEnabled=true;f.db.polRepeatablesEnabled=true;f.db.faunaQuestsEnabled=true;
 await ensurePOLMentorPolicy(f.db,f.keys,{clock});f.db.polMentorBonusEnabled=true;
 await f.db.query('CREATE TABLE site_character_choices(user_id TEXT,minecraft_uuid TEXT,faction TEXT)');
 const actor=f.people.Member,other=f.people.Other,uuid=randomUUID(),otherUuid=randomUUID();for(const [user,id,faction]of [[actor,uuid,'fremen'],[other,otherUuid,'atreides']]){await f.db.query('UPDATE site_game_links SET minecraft_uuid=? WHERE user_id=?',[id,user.id]);await f.db.query('INSERT INTO site_character_choices VALUES(?,?,?)',[user.id,id,faction]);}
 const api=createGameQuestEventsAPI(f.db,f.keys,{GAME_LINK_SECRET:secret},{clock}),runtime=createPOLProgressionRuntime(f.db,f.keys,{clock});
 const base=()=>({eventId:randomUUID(),uuid,kind:'fauna_jerboa_breed',server:'arrakis',occurredAt:now});const request=input=>api(new Request('https://cp.dunerealms.com/internal/game/quest-events',{method:'POST',headers:{authorization:'Bearer '+secret,'content-type':'application/json'},body:JSON.stringify(input)}));
 return {...f,actor,other,uuid,otherUuid,runtime,base,request,advance:ms=>now+=ms};
}
test('all four tracks are distinct 5,10,15 fresh milestones and only the next 25 is repeatable',()=>{
 assert.equal(FREMEN_FAUNA_TRACKS.length,4);assert.equal(FREMEN_HUSBANDRY_BRANCH.quests.length,24);
 for(const track of FREMEN_FAUNA_TRACKS){const d=FREMEN_HUSBANDRY_BRANCH.quests.filter(q=>q.metric===track.metric);assert.deepEqual(d.map(q=>q.target),[5,15,30]);assert.deepEqual(d.map(q=>q.displayUnits),[5,10,15]);assert.deepEqual(d.map(q=>q.requires),[[],[d[0].id],[d[1].id]]);}
});
test('native unique offspring, faction isolation, fresh tiers and next indefinite episodes use the ordinary QST engine',async()=>{
 const f=await setup();try{
  const get=async id=>(await f.runtime.quests.list(f.actor)).quests.find(q=>q.id===id);const claim=async id=>{const q=await get(id);assert.equal(q.canClaim,true,id);return f.runtime.quests.claim(f.actor,{definitionId:id,revision:q.revision,requestId:randomUUID()});};
  const add=async n=>{for(let i=0;i<n;i++){const r=await f.request(f.base());assert.equal(r.status,200,await r.text());}};
  const foreign=await f.runtime.quests.list(f.other);assert.ok(!foreign.branches.some(b=>b.id==='fremen-husbandry'));assert.ok(!foreign.quests.some(q=>q.branch==='fremen-husbandry'));
  const skipped=await f.request({...f.base(),uuid:f.otherUuid});assert.equal(skipped.status,200);assert.equal((await skipped.json()).skipped,true);
  await assert.rejects(f.runtime.quests.start(f.other,{definitionId:'POL-FREMEN-JB-01'}),/Unknown/);
  assert.equal((await f.request({...f.base(),server:'caladan'})).status,400);assert.equal((await f.request({...f.base(),quantity:25})).status,400);
  const first=f.base(),a=await(await f.request(first)).json(),b=await(await f.request(first)).json();assert.equal(a.keyId,b.keyId);assert.equal(b.replayed,true);
  assert.equal((await get('POL-FREMEN-JB-01')).progress,1);await add(4);await claim('POL-FREMEN-JB-01');
  assert.equal((await get('POL-FREMEN-JB-02')).progress,0);await add(10);await claim('POL-FREMEN-JB-02');assert.equal((await get('POL-FREMEN-JB-03')).progress,0);
  await add(15);await claim('POL-FREMEN-JB-03');let episode=(await f.runtime.quests.list(f.actor)).quests.find(q=>q.id.startsWith('RPT-JB-'));assert.equal(episode.target,25);assert.equal(episode.progress,0);assert.equal(episode.canClaim,false);
  await add(25);await claim(episode.id);let next=(await f.runtime.quests.list(f.actor)).quests.find(q=>q.id.startsWith('RPT-JB-'));assert.equal(next.target,25);assert.equal(next.progress,0);assert.equal(next.canClaim,false);assert.notEqual(next.id,episode.id);
  assert.equal(Number((await f.db.first('SELECT total_xp FROM jarvis_progression_accounts WHERE account_id=?',[f.actor.id])).total_xp),130);
  assert.equal(Number((await f.db.first("SELECT COUNT(*) n FROM jarvis_pol_quest_reward_jobs WHERE state='queued' AND JSON_EXTRACT(payload_json,'$.schema')='pol-funded-reward-v1'")).n),4);
  await f.db.query("UPDATE site_character_choices SET faction='atreides' WHERE user_id=?",[f.actor.id]);assert.ok(!(await f.runtime.quests.list(f.actor)).branches.some(b=>b.id==='fremen-husbandry'));await assert.rejects(f.runtime.quests.claim(f.actor,{definitionId:next.id,revision:1,requestId:randomUUID()}),/Unknown/);
  assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_pol_activity_events')).n,55);
 }finally{f.db.close();}
});
test('prepared 25 and 50 cooked-meat turn-ins have separate, account-bound native receipts and cannot be invented by a menu click',async()=>{
 const f=await setup();try{
  const api=createGameQuestsAPI(f.db,{GAME_LINK_SECRET:secret},{pol:f.runtime});const request=input=>api(new Request('https://cp.dunerealms.com/internal/game/quests',{method:'POST',headers:{authorization:'Bearer '+secret,'content-type':'application/json'},body:JSON.stringify(input)}));
  const journal=await f.runtime.quests.list(f.actor),q=journal.quests.find(x=>x.metric==='pol-jerboa-meat-25'),q50=journal.quests.find(x=>x.metric==='pol-jerboa-meat-50');assert.equal(q.target,25);assert.equal(q50.target,50);
  assert.equal((await f.request({...f.base(),kind:'husbandry_meat_25',quantity:25})).status,409);assert.equal((await f.request({...f.base(),kind:'husbandry_meat_25',quantity:50})).status,400);
  const permitInput={action:'prepare_husbandry_turnin',uuid:f.uuid,kind:'pol',definitionId:q.id,requestId:randomUUID(),confirmed:true,server:'arrakis',npcUuid:randomUUID()};
  assert.equal((await request({...permitInput,quantity:50})).status,400);const response=await request(permitInput);assert.equal(response.status,200,await response.clone().text());const permit=await response.json();assert.equal(permit.quantity,25);
  const proof={...f.base(),eventId:meatTurninEvent('husbandry_meat_25',permit.requestId),kind:'husbandry_meat_25',quantity:25};assert.equal((await f.request(proof)).status,200);assert.equal((await(await f.request(proof)).json()).replayed,true);
  let updated=await f.runtime.quests.list(f.actor);assert.equal(updated.quests.find(x=>x.id===q.id).canClaim,true);assert.equal(updated.quests.find(x=>x.id===q50.id).progress,0);await f.runtime.quests.claim(f.actor,{definitionId:q.id,revision:1,requestId:randomUUID()});
  updated=await f.runtime.quests.list(f.actor);const next=updated.quests.find(x=>x.metric==='pol-jerboa-meat-25');assert.equal(next.target,25);assert.equal(next.progress,0);assert.notEqual(next.id,q.id);
 }finally{f.db.close();}
});
test('native bounty completion needs the matching accepted contract and remains idempotent',async()=>{
 const f=await setup();try{
  await ensureBountyQuestPolicy(f.db,f.keys);f.db.bountyQuestsEnabled=true;
  const source=randomUUID(),event=kind=>({...f.base(),kind,source,eventId:bountyEvent(kind,source)});
  const complete=event('bounty_complete'),accepted=event('bounty_accept');
  assert.equal((await f.request(complete)).status,409);
  assert.equal((await f.request({...accepted,eventId:randomUUID()})).status,400);
  const a=await f.request(accepted);assert.equal(a.status,200,await a.clone().text());
  const first=await a.json(),again=await(await f.request(accepted)).json();assert.equal(first.keyId,again.keyId);assert.equal(again.replayed,true);
  assert.equal((await f.request({...complete,uuid:f.otherUuid})).status,409);
  const b=await f.request(complete);assert.equal(b.status,200,await b.clone().text());
  const journal=await f.runtime.quests.list(f.actor);assert.equal(journal.quests.find(q=>q.id==='POL-BOUNTY-01').progress,1);
  assert.ok((await f.runtime.quests.list(f.other)).quests.find(q=>q.id==='POL-BOUNTY-01').progress===0);
 }finally{f.db.close();}
});
test('smuggling deliveries enter the existing sequence; an exchanged Elytra cannot satisfy spice upgrading',async()=>{
 const f=await setup();try{
  await f.characters.provision(f.people.Owner,'esmar_tuek');await ensureSpiceUpgradeQuestPolicy(f.db,f.keys);f.db.spiceUpgradeEnabled=true;f.db.smugglerContractsEnabled=true;
  const source=randomUUID(),destination=randomUUID(),delivery=()=>({...f.base(),kind:'smuggler_delivery',commodity:'water',amount:1,distance:128,opposed:false,source,destination});
  assert.equal((await f.request({...delivery(),server:'caladan'})).status,400);
  const intro=await f.request({...f.base(),kind:'smuggler_introduction'});assert.equal(intro.status,200,await intro.clone().text());
  const get=async id=>(await f.runtime.quests.list(f.actor)).quests.find(q=>q.id===id);
  const claim=async id=>{const q=await get(id);assert.equal(q.canClaim,true,id);await f.runtime.quests.claim(f.actor,{definitionId:id,revision:q.revision,requestId:randomUUID()});};
  await claim('POL-SMUGGLERS-01');const first=delivery(),a=await f.request(first);assert.equal(a.status,200,await a.clone().text());assert.equal((await(await f.request(first)).json()).replayed,true);
  await claim('POL-SMUGGLERS-02');assert.equal((await get('POL-SMUGGLERS-03')).progress,0);
  const acquired=await f.request({...f.base(),kind:'flight_elytra_acquired',source:'exchange',dimension:'NORMAL',quantity:1});assert.equal(acquired.status,200,await acquired.clone().text());
  assert.equal((await get('POL-SPICE-UPGRADE-RAW')).progress,0);
  const raw=await f.request({...f.base(),kind:'flight_spice',dimension:'NORMAL',quantity:2});assert.equal(raw.status,200,await raw.clone().text());assert.equal((await get('POL-SPICE-UPGRADE-RAW')).progress,2);
 }finally{f.db.close();}
});
test('mission supply permits are fixed, linked to a started quest and replay the same surrender',async()=>{
 const f=await setup();try{
  f.db.polSupplyEnabled=true;const api=createGameQuestsAPI(f.db,{GAME_LINK_SECRET:secret},{pol:f.runtime});
  const request=input=>api(new Request('https://cp.dunerealms.com/internal/game/quests',{method:'POST',headers:{authorization:'Bearer '+secret,'content-type':'application/json'},body:JSON.stringify(input)}));
  const input={action:'prepare_pol_supply',uuid:f.uuid,kind:'pol',definitionId:'POL-FREMEN-01',requestId:randomUUID(),confirmed:true,server:'arrakis',npcUuid:randomUUID()};
  assert.equal((await f.request({...f.base(),kind:'supply_water'})).status,409);
  assert.equal((await request({...input,quantity:1})).status,400);
  const r=await request(input);assert.equal(r.status,200,await r.clone().text());const permit=await r.json();assert.equal(permit.quantity,6);assert.equal(permit.item,'jerboa_water_vial');
  assert.equal((await(await request({...input,requestId:randomUUID()})).json()).requestId,permit.requestId);
  const proof={...f.base(),kind:'supply_water',eventId:supplyEvent('supply_water',permit.requestId)};
  assert.equal((await f.request({...proof,uuid:f.otherUuid})).status,409);
  const completed=await f.request(proof);assert.equal(completed.status,200,await completed.clone().text());assert.equal((await(await f.request(proof)).json()).replayed,true);
  const q=(await f.runtime.quests.list(f.actor)).quests.find(q=>q.id==='POL-FREMEN-01');assert.equal(q.progress,1);assert.equal(q.canClaim,true);
 }finally{f.db.close();}
});
test('fictional dossier requires the named origin, distinct witness, correct conclusion and current quest',async()=>{
 const f=await setup();try{
  await f.db.query(POL_DOSSIER_SCHEMA);await f.characters.provision(f.people.Owner,'thufir_hawat');await f.characters.provision(f.people.Owner,'duncan_idaho');await f.db.query("UPDATE site_character_choices SET faction='atreides' WHERE user_id=?",[f.actor.id]);
  const dossiers=createPOLDossiers(f.db,f.keys,{clock:()=>2000}),api=createGameQuestsAPI(f.db,{GAME_LINK_SECRET:secret},{pol:f.runtime,dossiers});
  const send=input=>api(new Request('https://cp.dunerealms.com/internal/game/quests',{method:'POST',headers:{authorization:'Bearer '+secret,'content-type':'application/json'},body:JSON.stringify(input)}));
  const id='POL-ATREIDES-01',origin=randomUUID(),witness=randomUUID(),step=(stage,npcRole,npcUuid,answer)=>({action:'dossier_step',uuid:f.uuid,kind:'pol',definitionId:id,requestId:randomUUID(),confirmed:true,stage,npcRole,npcUuid,...(answer===undefined?{}:{answer})});
  assert.equal((await send(step(0,'thufir_hawat',origin))).status,409);await f.runtime.quests.start(f.actor,{definitionId:id});
  assert.equal((await send(step(1,'duncan_idaho',witness))).status,409);const a=await send(step(0,'thufir_hawat',origin));assert.equal(a.status,200,await a.clone().text());
  let profile=await(await send({action:'read',uuid:f.uuid,kind:'pol',npcRole:'duncan_idaho'})).json();assert.equal(profile.npcContact.name,'Duncan Idaho');assert.deepEqual(profile.npcContact.avatar,{atlas:'https://cp.dunerealms.com/assets/mentat-portraits-atlas-v1.png',cell:7,columns:4,rows:2});const thufir=await(await send({action:'read',uuid:f.uuid,kind:'pol',npcRole:'thufir_hawat'})).json();assert.equal(thufir.npcContact.avatar.cell,0);const current=profile.quests.find(q=>q.id===id).dossier;assert.equal(current.stage,1);assert.match(current.dialogue,/dusk/);assert.equal(current.answers,undefined);
  assert.equal((await send(step(1,'thufir_hawat',origin))).status,409);assert.equal((await send(step(1,'duncan_idaho',witness))).status,200);assert.equal((await send(step(2,'thufir_hawat',origin,0))).status,409);
  const finish=step(2,'thufir_hawat',origin,1);const r=await send(finish);assert.equal(r.status,200,await r.clone().text());assert.equal((await r.json()).complete,true);assert.equal((await send(finish)).status,200);
  const q=(await f.runtime.quests.list(f.actor)).quests.find(q=>q.id===id);assert.equal(q.progress,1);assert.equal(q.canClaim,true);assert.equal((await f.db.first("SELECT COUNT(*) n FROM jarvis_pol_activity_events WHERE metric='pol-verified-report'")).n,1);
 }finally{f.db.close();}
});
test('cargo requires a sealed mission-bound parcel, distinct confirmed Guild arrival and original native delivery receipt',async()=>{
 const f=await setup();try{
  await f.db.query(POL_CARGO_SCHEMA);await f.db.query(POL_COOP_CARGO_SCHEMA);f.db.polSupplyEnabled=true;const bankRows=[];const bank={query:async(sql,args)=>{assert.match(sql,/state='arrived'/);assert.equal(args[0],f.actor.id);assert.equal(args[2],'arrakis');return bankRows.filter(r=>r.arrived_at>=args[3]);}};
  const clock=()=>f.base().occurredAt,cargo=createPOLCargoMissions(f.db,bank,f.keys,{clock}),api=createGameQuestsAPI(f.db,{GAME_LINK_SECRET:secret},{pol:f.runtime,cargo});const events=createGameQuestEventsAPI(f.db,f.keys,{GAME_LINK_SECRET:secret},{clock,cargo});
  const post=(fn,path,body)=>fn(new Request('https://cp.dunerealms.com/internal/game/'+path,{method:'POST',headers:{authorization:'Bearer '+secret,'content-type':'application/json'},body:JSON.stringify(body)}));const send=body=>post(api,'quests',body),observe=body=>post(events,'quest-events',body);
  const permit=await(await send({action:'prepare_pol_supply',uuid:f.uuid,kind:'pol',definitionId:'POL-FREMEN-01',requestId:randomUUID(),confirmed:true,server:'arrakis',npcUuid:randomUUID()})).json();assert.equal((await f.request({...f.base(),kind:'supply_water',eventId:supplyEvent('supply_water',permit.requestId)})).status,200);
  const base={action:'prepare_pol_cargo',kind:'pol',uuid:f.uuid,definitionId:'POL-FREMEN-02',requestId:randomUUID(),confirmed:true,npcUuid:randomUUID()},seal={...base,phase:'seal',server:'lobby',npcRole:'edric'},deliver={...base,phase:'deliver',server:'arrakis',npcRole:'stilgar'};
  assert.equal((await send(seal)).status,409);await f.runtime.quests.claim(f.actor,{definitionId:'POL-FREMEN-01',revision:1,requestId:randomUUID()});
  assert.equal((await f.runtime.quests.list(f.actor)).quests.find(q=>q.id==='POL-FREMEN-02').state,'active');assert.equal((await send({...seal,npcRole:'stilgar'})).status,409);const s=await send(seal);assert.equal(s.status,200,await s.clone().text());const sealed=await s.json();assert.equal(sealed.quantity,12);assert.equal((await(await send(seal)).json()).requestId,sealed.requestId);
  const sealReceipt={...f.base(),eventId:sealed.requestId,kind:'cargo_seal',server:'lobby'};assert.equal((await observe({...sealReceipt,server:'arrakis'})).status,409);assert.equal((await observe(sealReceipt)).status,200);assert.equal((await send(deliver)).status,409);
  f.advance(100);bankRows.push({id:randomUUID(),arrived_at:clock()});const d=await send(deliver);assert.equal(d.status,200,await d.clone().text());const delivered=await d.json();assert.equal(delivered.manifestId,sealed.manifestId);assert.notEqual(delivered.requestId,sealed.requestId);
  const finish={...f.base(),eventId:delivered.requestId,kind:'cargo_deliver',server:'arrakis'};assert.equal((await observe({...finish,uuid:f.otherUuid})).status,409);const r=await observe(finish);assert.equal(r.status,200,await r.clone().text());assert.equal((await observe(finish)).status,200);assert.equal((await f.runtime.quests.list(f.actor)).quests.find(q=>q.id==='POL-FREMEN-02').canClaim,true);
 }finally{f.db.close();}
});

test('cooperative escort requires mutual consent, both actual arrivals and one original carrier receipt',async()=>{
 const f=await setup();try{
  await f.db.query(POL_CARGO_SCHEMA);await f.db.query(POL_COOP_CARGO_SCHEMA);
  await f.db.query("UPDATE site_character_choices SET faction='atreides' WHERE user_id=?",[f.actor.id]);
  const clan=randomUUID();await f.db.query("INSERT INTO site_clans VALUES(?,?,?,1)",[clan,'Escort Clan',f.actor.id]);
  for(const person of [f.actor,f.other])await f.db.query("INSERT INTO site_clan_members VALUES(?,?,'member')",[clan,person.id]);
  const id='POL-CLAN-01',q={id},rows=[],clock=()=>f.base().occurredAt,bank={query:async(sql,args)=>rows.filter(r=>r.actor===args[0]&&r.uuid===args[1]&&r.arrived_at>=args[3])};
  const service=createPOLCoopCargo(f.db,bank,f.keys,{clock}),base={npcRole:'edric',server:'lobby',npcUuid:randomUUID(),uuid:f.uuid};
  await f.runtime.quests.start(f.actor,{definitionId:id});
  await assert.rejects(service.partner(f.actor,{...base,phase:'offer',partnerId:f.other.id},q),/matching active/);
  await f.runtime.quests.start(f.other,{definitionId:id});
  const abandoned=await service.partner(f.actor,{...base,phase:'offer',partnerId:f.other.id},q);
  await assert.rejects(service.partner(f.actor,{...base,phase:'decline',pairId:abandoned.pairId},q),/appropriate party/);
  await service.partner(f.other,{...base,uuid:f.otherUuid,phase:'decline',pairId:abandoned.pairId},q);
  const withdrawn=await service.partner(f.actor,{...base,phase:'offer',partnerId:f.other.id},q);
  await service.partner(f.actor,{...base,phase:'withdraw',pairId:withdrawn.pairId},q);
  const offer=await service.partner(f.actor,{...base,phase:'offer',partnerId:f.other.id},q);
  assert.notEqual(offer.pairId,abandoned.pairId);assert.notEqual(offer.pairId,withdrawn.pairId);
  await assert.rejects(service.partner(f.other,{...base,uuid:f.otherUuid,phase:'accept',pairId:abandoned.pairId},q),/incoming/);
  await assert.rejects(service.prepare(f.actor,{...base,phase:'seal'},q),/explicitly accept/);
  await assert.rejects(service.partner(f.actor,{...base,phase:'accept',pairId:offer.pairId},q),/incoming/);
  await service.partner(f.other,{...base,uuid:f.otherUuid,phase:'accept',pairId:offer.pairId},q);
  await assert.rejects(service.partner(f.actor,{...base,phase:'withdraw',pairId:offer.pairId},q),/unaccepted invitation/);
  const seal=await service.prepare(f.actor,{...base,phase:'seal'},q);
  assert.equal(seal.quantity,4);assert.equal(seal.cargoOwnerUuid,f.uuid);
  await service.record({...f.base(),kind:'cargo_seal',eventId:seal.requestId,server:'lobby'});
  f.advance(100);const deliver={...base,phase:'deliver',server:'caladan',npcRole:'thufir_hawat'};
  rows.push({actor:f.actor.id,uuid:f.uuid,id:randomUUID(),arrived_at:clock()});
  await assert.rejects(service.prepare(f.actor,deliver,q),/Both partners/);
  rows.push({actor:f.other.id,uuid:f.otherUuid,id:randomUUID(),arrived_at:clock()});
  const permit=await service.prepare(f.actor,deliver,q);
  const receipt={...f.base(),kind:'cargo_deliver',eventId:permit.requestId,server:'caladan'};
  await assert.rejects(service.record({...receipt,uuid:f.otherUuid}),/does not match/);
  await service.record(receipt);await service.record(receipt);
  for(const person of [f.actor,f.other]){await f.runtime.collect(person);assert.equal((await f.runtime.quests.list(person)).quests.find(x=>x.id===id).canClaim,true);}
 }finally{f.db.close();}
});
test('company recovery escrows actual cargo for the assigned clan carrier, requiring pickup before a new voyage',async()=>{
 const f=await setup();try{
  await f.db.query(POL_CARGO_SCHEMA);await f.db.query(POL_COOP_CARGO_SCHEMA);
  await f.characters.provision(f.people.Owner,'roma_atani');
  const clan=randomUUID(),company=randomUUID();
  await f.db.query("INSERT INTO site_clans VALUES(?,?,?,1)",[clan,'Carrier Clan',f.other.id]);
  await f.db.query("INSERT INTO site_clan_members VALUES(?,?,'member')",[clan,f.other.id]);
  await f.db.query("INSERT INTO corrino_companies(id,slug,name,founded_by,ceo_account_id,status,created_at,updated_at) VALUES(?,?,?,?,?,'active',1,1)",[company,'recovery-company','Recovery Company',f.actor.id,f.actor.id]);
  const clock=()=>f.base().occurredAt,producer={},activity=createPOLActivityEvents(f.db,f.keys,{clock,authorizeProducer:async who=>who===producer});
  for(const [person,uuid,id,metric] of [[f.actor,f.uuid,'POL-COMPANY-01','pol-procurement'],[f.other,f.otherUuid,'POL-CLAN-01','pol-escort'],[f.other,f.otherUuid,'POL-CLAN-02','pol-interdiction']]){
   await f.runtime.quests.start(person,{definitionId:id});
   await activity.record(producer,{eventId:randomUUID(),accountId:person.id,minecraftUuid:uuid,seasonId:'S01',metric,quantity:1,occurredAt:clock(),reference:'fixture-prerequisite'});
   await f.runtime.collect(person);await f.runtime.quests.claim(person,{definitionId:id,revision:1,requestId:randomUUID()});
  }
  const companyQuest={id:'POL-COMPANY-02'},clanQuest={id:'POL-CLAN-03'};
  await f.runtime.quests.start(f.actor,{definitionId:companyQuest.id});await f.runtime.quests.start(f.other,{definitionId:clanQuest.id});
  const rows=[],bank={query:async(sql,args)=>rows.filter(r=>r.uuid===args[1]&&r.arrived_at>=args[3])},service=createPOLCoopCargo(f.db,bank,f.keys,{clock});
  const a={npcRole:'edric',server:'lobby',npcUuid:randomUUID(),uuid:f.uuid},b={...a,uuid:f.otherUuid};
  const offer=await service.partner(f.actor,{...a,phase:'offer',partnerId:f.other.id},companyQuest);
  await service.partner(f.other,{...b,phase:'accept',pairId:offer.pairId},clanQuest);
  const seal=await service.prepare(f.actor,{...a,phase:'seal'},companyQuest);
  assert.equal(seal.deferParcel,true);assert.equal(seal.cargoOwnerUuid,f.otherUuid);
  await service.record({...f.base(),kind:'cargo_seal',eventId:seal.requestId,server:'lobby'});
  f.advance(100);rows.push({uuid:f.otherUuid,id:randomUUID(),arrived_at:clock()});
  const deliver={...b,phase:'deliver',server:'caladan',npcRole:'thufir_hawat'};
  await assert.rejects(service.prepare(f.other,deliver,clanQuest),/assigned carrier/);
  await assert.rejects(service.prepare(f.actor,{...a,phase:'pickup'},companyQuest),/accepted clan carrier/);
  const pickup=await service.prepare(f.other,{...b,phase:'pickup'},clanQuest);
  assert.equal(pickup.deferParcel,false);assert.equal(pickup.manifestId,seal.manifestId);
  f.advance(100);await service.record({...f.base(),uuid:f.otherUuid,kind:'cargo_pickup',eventId:pickup.requestId,server:'lobby'});
  await assert.rejects(service.prepare(f.other,deliver,clanQuest),/distinct confirmed/);
  f.advance(100);rows.push({uuid:f.otherUuid,id:randomUUID(),arrived_at:clock()});
  const done=await service.prepare(f.other,deliver,clanQuest);
  const receipt={...f.base(),uuid:f.otherUuid,kind:'cargo_deliver',eventId:done.requestId,server:'caladan'};
  await service.record(receipt);await service.record(receipt);
  for(const [person,q] of [[f.actor,companyQuest],[f.other,clanQuest]]){await f.runtime.collect(person);assert.equal((await f.runtime.quests.list(person)).quests.find(x=>x.id===q.id).canClaim,true);}
 }finally{f.db.close();}
});
test('Ordos acquisition is available in Minecraft and counts only one settled Exchange purchase after mission acceptance',async()=>{
 const f=await setup(),sql=new DatabaseSync(':memory:');try{
  await f.characters.provision(f.people.Owner,'roma_atani');await f.db.query("UPDATE site_character_choices SET faction='ordos' WHERE user_id=?",[f.actor.id]);
  const clock=()=>f.base().occurredAt,producer={},activity=createPOLActivityEvents(f.db,f.keys,{clock,authorizeProducer:async who=>who===producer});
  for(const [id,metric] of [['POL-ORDOS-01','pol-trade-intelligence'],['POL-ORDOS-02','pol-strategic-procurement']]){
   await f.runtime.quests.start(f.actor,{definitionId:id});
   await activity.record(producer,{eventId:randomUUID(),accountId:f.actor.id,minecraftUuid:f.uuid,seasonId:'S01',metric,quantity:1,occurredAt:clock(),reference:'fixture-prerequisite'});
   await f.runtime.collect(f.actor);await f.runtime.quests.claim(f.actor,{definitionId:id,revision:1,requestId:randomUUID()});
  }
  const id='POL-ORDOS-03';await f.runtime.quests.start(f.actor,{definitionId:id});
  sql.exec("CREATE TABLE pb_orders(id TEXT,actor_id TEXT,source_id INT,target_id INT,state TEXT,mode TEXT,posted_at INT);CREATE TABLE pb_accounts(id INT,client_number INT);CREATE TABLE pb_clients(client_number INT,entity_id TEXT);CREATE TABLE pb_entities(id TEXT,kind TEXT,external_key TEXT);CREATE TABLE pb_exchange_levies(payment_id TEXT);INSERT INTO pb_accounts VALUES(1,1),(2,1),(3,2);INSERT INTO pb_clients VALUES(1,'p'),(2,'other');");
  sql.prepare("INSERT INTO pb_entities VALUES('p','person',?)").run(f.actor.id);
  const insert=(state,mode,to,at)=>{const order=randomUUID();sql.prepare('INSERT INTO pb_orders VALUES(?,?,1,?,?,?,?)').run(order,f.actor.id,to,state,mode,at);return order;};
  insert('posted','exchange',3,clock()-1);insert('pending','exchange',3,clock());insert('posted','exchange',2,clock());insert('posted','instant',3,clock());
  const levy=insert('posted','exchange',3,clock());sql.prepare('INSERT INTO pb_exchange_levies VALUES(?)').run(levy);
  const bank={query:async(text,args)=>sql.prepare(text).all(...args)},collect=()=>collectPOLAcquisition(f.db,bank,f.keys,f.actor,{clock});
  await collect();assert.equal((await f.db.first("SELECT COUNT(*) n FROM jarvis_pol_activity_events WHERE metric='pol-settled-acquisition'")).n,0);
  const order=insert('posted','exchange',3,clock());await collect();await collect();await f.runtime.collect(f.actor);
  const q=(await f.runtime.quests.list(f.actor)).quests.find(q=>q.id===id);assert.equal(q.executionRequirements.minecraft,true);assert.equal(q.canClaim,true);
  const evidence=await f.db.query("SELECT * FROM jarvis_pol_activity_events WHERE metric='pol-settled-acquisition'");assert.equal(evidence.length,1);assert.equal(evidence[0].source_reference,'bank-exchange:'+order);
 }finally{sql.close();f.db.close();}
});
test('Edric offers only currently eligible cargo missions before acceptance, including global clan missions',async()=>{
 const f=await setup();try{
  await f.db.query(POL_CARGO_SCHEMA);await f.db.query(POL_COOP_CARGO_SCHEMA);await f.characters.provision(f.people.Owner,'edric');
  const cargo=createPOLCargoService(f.db,{query:async()=>[]},f.keys,{clock:()=>f.base().occurredAt}),api=createGameQuestsAPI(f.db,{GAME_LINK_SECRET:secret},{pol:f.runtime,cargo});
  const load=async uuid=>(await(await api(new Request('https://cp.dunerealms.com/internal/game/quests',{method:'POST',headers:{authorization:'Bearer '+secret,'content-type':'application/json'},body:JSON.stringify({action:'read',kind:'pol',uuid,npcRole:'edric'})}))).json());
  assert.equal((await load(f.otherUuid)).quests.find(q=>q.id==='POL-CLAN-01').cargo,undefined);
  const clan=randomUUID();await f.db.query("INSERT INTO site_clans VALUES(?,?,?,1)",[clan,'Other House Clan',f.other.id]);await f.db.query("INSERT INTO site_clan_members VALUES(?,?,'member')",[clan,f.other.id]);
  const journal=await load(f.otherUuid),q=journal.quests.find(q=>q.id==='POL-CLAN-01');
  assert.equal(q.canStart,true);assert.deepEqual(q.cargo,{stage:'accept',role:'edric',server:'lobby'});
  assert.equal(journal.quests.find(q=>q.id==='POL-CLAN-03').cargo,undefined);
 }finally{f.db.close();}
});
test('Esmar introduction in the Guild grants a personal hour without refreshing the existing hour on another click',async()=>{
 const f=await setup();try{
  await f.characters.provision(f.people.Owner,'esmar_tuek');const clock=()=>f.base().occurredAt,permit=()=>activeSmugglerPermit(f.db,f.keys,f.actor,f.uuid,clock());
  assert.equal(await permit(),null);await f.request({...f.base(),kind:'smuggler_introduction',server:'arrakis'});assert.equal(await permit(),null);
  const intro={...f.base(),kind:'smuggler_introduction',server:'lobby'},r=await f.request(intro);assert.equal(r.status,200,await r.clone().text());
  const first=await permit();assert.equal(first.expiresAt,clock()+3600000);f.advance(5000);await f.request({...f.base(),kind:'smuggler_introduction',server:'lobby'});assert.deepEqual(await permit(),first);
  f.advance(3595000);assert.equal(await permit(),null);await f.request({...f.base(),kind:'smuggler_introduction',server:'lobby'});assert.equal((await permit()).expiresAt,clock()+3600000);
  assert.equal(await activeSmugglerPermit(f.db,f.keys,f.other,f.otherUuid,clock()),null);
 }finally{f.db.close();}
});
