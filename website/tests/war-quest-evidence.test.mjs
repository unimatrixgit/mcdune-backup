import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID,createHash} from 'node:crypto';
import {systemCharacterFixture} from './system-character-fixture.mjs';
import {initializePOLProgression,ensurePOLProgressionPolicy,ensureWarQuestPolicy} from '../node/progression-pol.mjs';
import {initializePOLActivityEvents,createPOLActivityEvents} from '../node/pol-activity-events.mjs';
import {createPOLProgressionRuntime} from '../node/progression-pol-runtime.mjs';
import {warQuestEvidence} from '../node/war-quest-evidence.mjs';
test('campaign evidence credits the existing POL engine once; forged game metrics and stale victory sources cannot claim',async()=>{
 const f=await systemCharacterFixture();try{
  await f.characters.provision(f.people.Owner,'thufir_hawat');await initializePOLProgression(f.db);await ensurePOLProgressionPolicy(f.db,f.keys,{clock:()=>2000});await ensureWarQuestPolicy(f.db,f.keys,{clock:()=>2000});await initializePOLActivityEvents(f.db);f.db.polActivityEventsEnabled=true;
  const uuid=randomUUID(),team=randomUUID(),campaign={id:randomUUID(),startsAt:3000,endsAt:3603000,teams:[{id:team,roster:[{uuid}]}],provinces:[{ownerSideId:team}],captures:[],winnerSideId:null};
  await f.db.query('UPDATE site_game_links SET minecraft_uuid=? WHERE user_id=?',[uuid,f.people.Member.id]);
  let time=4000,receipt=null;const bank={query:async()=>[{snapshot_json:JSON.stringify(campaign)}]},central={query:async()=>receipt?[receipt]:[]},runtime=createPOLProgressionRuntime(f.db,f.keys,{clock:()=>time,bank});
  await runtime.collect(f.people.Member);const first=(await runtime.quests.list(f.people.Member)).quests.find(q=>q.id==='POL-WAR-01');assert.equal(first.canClaim,true);assert.equal(first.xp,150);
  const input={definitionId:first.id,revision:first.revision,requestId:randomUUID()};await runtime.quests.claim(f.people.Member,input);assert.equal((await runtime.quests.claim(f.people.Member,input)).replayed,true);
  const events=createPOLActivityEvents(f.db,f.keys,{clock:()=>time,authorizeProducer:async()=>true});await assert.rejects(events.record({}, {eventId:randomUUID(),accountId:f.people.Member.id,minecraftUuid:uuid,seasonId:'S01',metric:'pol-war-victory',quantity:1,occurredAt:time,reference:randomUUID()}),/Registered quest/);
  const evidence=()=>warQuestEvidence(bank,central,{minecraftUuid:uuid,startsAt:2000,endsAt:100000,now:time});assert.equal((await evidence()).totals.has('pol-war-capture'),false);
  campaign.winnerSideId=team;campaign.captures.push({eventId:randomUUID(),playerUuid:uuid,sideId:team,capturedAt:3500});assert.equal((await evidence()).totals.get('pol-war-capture'),1);assert.equal((await evidence()).totals.has('pol-war-victory'),false);
  const sourceHash=createHash('sha256').update(JSON.stringify(campaign)).digest('hex');receipt={fields_json:JSON.stringify({campaignId:campaign.id,winnerId:team,sourceHash}),manifest_json:JSON.stringify({receipt:{winnerId:team,sourceHash,settledAt:3800}})};
  assert.equal((await evidence()).totals.get('pol-war-victory'),1);campaign.captures[0].playerUuid=randomUUID();assert.equal((await evidence()).totals.has('pol-war-victory'),false);
  assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_pol_quest_claims')).n,1);
 }finally{f.db.close();}
});
