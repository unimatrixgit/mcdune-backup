import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {imperialRaidFixture} from './imperial-raid-fixture.mjs';
import {createImperialRaidWar,raidWarId} from '../node/imperial-raid-war.mjs';
import {WAR_EXCHANGE_SCHEMA} from '../node/war-exchange.mjs';
import {EVENT_SCHEMA} from '../node/jarvis-events.mjs';
import {WAR_MUSTER_SCHEMA} from '../node/war-muster.mjs';
import {WAR_CAMPAIGN_SCHEMA} from '../node/war-campaign-store.mjs';
import {captureWarProvince,createWarCampaign,warCampaignReport} from '../node/war-campaign-model.mjs';
import {STAFF_OFFICE_ACCOUNT_ID} from '../node/organisation-keys.mjs';
const id=n=>'00000000-0000-4000-8000-'+String(n).padStart(12,'0');
async function fixture({started=true}={}){
 const f=await imperialRaidFixture();f.options.members=12;
 for(const sql of [...WAR_EXCHANGE_SCHEMA,...EVENT_SCHEMA,...WAR_MUSTER_SCHEMA,WAR_CAMPAIGN_SCHEMA])await f.db.query(sql);
 await f.db.query('INSERT INTO jarvis_imperial_raid_clans(clan_id,revenge_against,revenge_until,revenge_level,chain_id) VALUES(?,?,?,?,?)',[id(3),id(4),f.clock()+86400000,2,id(50)]);
 const {response}=await f.accept(),p=response.order;
 if(started){f.setTime(p.acceptedAt+600321);await f.service.execute({action:'ack',server:'arrakis',orderId:p.id,eventId:randomUUID(),phase:'started',occurredAt:f.clock()});}
 const options={allowed:true},war=createImperialRaidWar(f.db,f.db,{clock:f.clock,verifyStorage:async()=>undefined,readState:f.readState,allowBlock:async()=>{if(options.gate)await options.gate();return options.allowed;}});
 const payload={orderId:p.id,chainId:p.chainId,orderingClanId:p.orderingClanId,targetClanId:p.targetClanId};
 return {...f,p,war,warOptions:options,payload,launch:()=>war.launch(null,payload)};
}
test('paid third retaliation uses the original campaign and calendar records NOW with both complete clan rosters',async()=>{
 const f=await fixture();try{const now=f.clock(),r=await f.launch();assert.equal(r.warId,raidWarId(f.p.chainId));const row=await f.db.first('SELECT * FROM jarvis_war_campaigns WHERE id=?',[r.warId]),c=JSON.parse(row.snapshot_json);assert.equal(c.startsAt,now);assert.notEqual(c.startsAt%3600000,0);assert.deepEqual(c.teams.map(t=>t.roster.length),[12,12]);assert.equal(c.teams.flatMap(t=>t.reserves).length,0);assert.equal(c.raidEscalation.receiptKeyId,f.p.receiptKeyId);assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_events')).n,1);assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_war_slots')).n,2);assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_war_rosters')).n,2);assert.equal((await f.db.first("SELECT COUNT(*) n FROM jarvis_war_history WHERE action='launched'")).n,1);assert.equal((await f.db.first('SELECT war_campaign_id FROM jarvis_imperial_raid_orders WHERE id=?',[f.p.id])).war_campaign_id,r.warId);assert.equal((await f.db.first('SELECT actor_id FROM jarvis_war_proposals')).actor_id,STAFF_OFFICE_ACCOUNT_ID);assert.deepEqual(warCampaignReport(c,now).teams.map(t=>t.capacity),[12,12]);const home=c.provinces.find(p=>p.sideId!==c.teams[0].id);const captured=captureWarProvince(c,{eventId:randomUUID(),playerUuid:c.teams[0].roster[0].uuid,provinceId:home.id,server:home.server,worldUuid:home.homeBlock.worldUuid,chunkX:Math.floor(home.homeBlock.position.x/16),chunkZ:Math.floor(home.homeBlock.position.z/16),claimRevision:home.claimRevision,expectedRevision:c.revision},now+1000);assert.equal(captured.campaign.winnerSideId,c.teams[0].id);const ordinary={...c,id:randomUUID()};delete ordinary.raidEscalation;assert.throws(()=>createWarCampaign(ordinary),/snapshot/);ordinary.startsAt=3600000;ordinary.endsAt=7200000;ordinary.launchedAt=3600000;assert.throws(()=>createWarCampaign(ordinary),/roster/);}finally{f.close();}
});
test('replayed escalation returns the original campaign without another declaration or bank charge',async()=>{
 const f=await fixture();try{const a=await f.launch();f.setTime(f.clock()+5000);const b=await f.launch();assert.equal(a.warId,b.warId);assert.equal(b.replayed,true);assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_war_campaigns')).n,1);assert.equal((await f.db.first('SELECT COUNT(*) n FROM pb_orders')).n,1);}finally{f.close();}
});
test('a paid receipt alone, neutral prestart or unverified chain cannot start a war',async()=>{
 const f=await fixture({started:false});try{await assert.rejects(f.launch(),/real started/);await f.neutral(f.p);await assert.rejects(f.launch(),/neutral/);assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_war_campaigns')).n,0);}finally{f.close();}
 const g=await fixture();try{await assert.rejects(g.war.launch(null,{...g.payload,chainId:randomUUID()}),/chain/);assert.equal((await g.db.first('SELECT COUNT(*) n FROM jarvis_war_proposals')).n,0);}finally{g.close();}
});
test('existing war protection and protected-clan rules cannot be bypassed by escalation',async()=>{
 const f=await fixture();try{f.warOptions.allowed=false;await assert.rejects(f.launch(),/protect/);assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_war_proposals')).n,0);f.warOptions.allowed=true;f.options.protected=true;await assert.rejects(f.launch(),/Protected/);assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_war_campaigns')).n,0);}finally{f.close();}
});
test('campaign insertion failure rolls back proposal/calendar/rosters and the order’s war receipt together',async()=>{
 const f=await fixture();try{f.db.sqlite.exec("CREATE TRIGGER fail_raid_war BEFORE INSERT ON jarvis_war_campaigns BEGIN SELECT RAISE(ABORT,'injected campaign failure'); END;");await assert.rejects(f.launch(),/injected/);for(const table of ['jarvis_war_proposals','jarvis_events','jarvis_war_rosters','jarvis_war_slots'])assert.equal((await f.db.first('SELECT COUNT(*) n FROM '+table)).n,0);assert.equal((await f.db.first('SELECT war_campaign_id FROM jarvis_imperial_raid_orders WHERE id=?',[f.p.id])).war_campaign_id,null);assert.equal((await f.db.first('SELECT COUNT(*) n FROM pb_orders')).n,1);f.db.sqlite.exec('DROP TRIGGER fail_raid_war');assert.equal((await f.launch()).replayed,false);}finally{f.close();}
});
test('neutral result and launch serialize: either refund without a war, or a delivered war without a refund',async()=>{
 for(const neutralFirst of [true,false]){const f=await fixture();try{
  f.setTime(f.clock()+1000);
  const cancel=()=>f.service.execute({action:'outcome',server:'arrakis',orderId:f.p.id,eventId:randomUUID(),outcome:'interrupted',startedAt:f.p.acceptedAt+600321,occurredAt:f.clock(),activeMillis:1000});
  if(neutralFirst){const a=cancel(),b=f.launch();const r=await Promise.allSettled([a,b]);assert.equal(r[0].status,'fulfilled');}
  else{let enter,release;const entered=new Promise(r=>enter=r),held=new Promise(r=>release=r);f.warOptions.gate=async()=>{enter();await held;};const a=f.launch();await entered;const b=cancel();release();const r=await Promise.allSettled([a,b]);assert.equal(r[0].status,'fulfilled');assert.equal(r[1].status,'fulfilled');}
  assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_war_campaigns')).n,neutralFirst?0:1);
  assert.equal((await f.db.first("SELECT COUNT(*) n FROM jarvis_imperial_raid_jobs WHERE kind='refund'")).n,neutralFirst?1:0);
 }finally{f.close();}}
});
