import {WAR_SETTLEMENT_JOB_SCHEMA} from '../node/war-settlement-jobs.mjs';
import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {BankFixture} from './postbank-fixture.mjs';
import {WAR_CAMPAIGN_SCHEMA,prepareWarCampaign} from '../node/war-campaign-store.mjs';
import {createGameWarAPI} from '../node/game-wars.mjs';
import {buildClanCampaignSnapshot} from '../node/war-rosters.mjs';
const secret='test-only-war-bridge-credential-'.repeat(2),start=3600000;
async function rig(){
 const store=new BankFixture();for(const sql of [WAR_CAMPAIGN_SCHEMA,WAR_SETTLEMENT_JOB_SCHEMA])await store.query(sql.replace(' ENGINE=InnoDB DEFAULT CHARSET=utf8mb4',''));
 const clans=[0,1].map(i=>{const id=randomUUID(),home=randomUUID(),player=randomUUID();return {id,ownerUuid:player,lifecycle:'active',name:'Clan '+i,version:1,claimRevision:1,homeServer:'arrakis',members:[{uuid:player,name:'Player '+i}],homeBlock:{id:home,source:'minecraft',worldUuid:randomUUID(),position:{x:i*32,y:64,z:0}}};});
 const state={clans},keys=clans.map(c=>({clan_id:c.id,key_id:randomUUID()})),parties=clans.map(c=>({kind:'clan',id:c.id}));
 const proposal={id:randomUUID(),mode:'clan',state:'scheduled',parties,block:{startsAt:start,endsAt:start+3600000}};
 const {campaign}=await store.transaction(tx=>prepareWarCampaign(tx,proposal,buildClanCampaignSnapshot(state,parties,keys),0));
 let enabled='true';const api=()=>createGameWarAPI(null,store,{GAME_LINK_SECRET:secret,WAR_BRIDGE_ENABLED:enabled},{clock:()=>start+1000,readState:async()=>state,readCharters:async()=>keys});
 const call=async(body,credential=secret)=>{const response=await api()(new Request('https://cp.dunerealms.com/internal/game/wars',{method:'POST',headers:{'content-type':'application/json',authorization:'Bearer '+credential},body:JSON.stringify(body)}));return {status:response.status,...await response.json()};};
 const target=clans[1],capture={action:'capture',server:'arrakis',campaignId:campaign.id,eventId:randomUUID(),uuid:clans[0].members[0].uuid,provinceId:target.homeBlock.id,claimRevision:1,expectedRevision:1,worldUuid:target.homeBlock.worldUuid,position:target.homeBlock.position};
 return {store,clans,state,campaign,call,capture,disable:()=>enabled='false'};
}
test('the existing private bridge supplies short leases and no lobby war team',async()=>{
 const f=await rig();try{
  assert.equal((await f.call({action:'read',server:'arrakis'},'forged')).status,401);
  const result=await f.call({action:'read',server:'arrakis'});assert.equal(result.status,200);assert.equal(result.campaigns.length,1);assert.equal(result.campaigns[0].leaseUntil,start+46000);
  assert.equal((await f.call({action:'read',server:'lobby'})).campaigns.length,0);
  f.disable();assert.equal((await f.call(f.capture)).status,503);assert.equal((await f.call({action:'read',server:'arrakis'})).campaigns.length,0);
 }finally{f.store.close();}
});
test('only an enrolled native player beside the unchanged registered Home Block can capture once',async()=>{
 const f=await rig();try{
  assert.equal((await f.call({...f.capture,position:{x:999,y:64,z:0}})).status,409);
  assert.equal((await f.call({...f.capture,server:'caladan'})).status,409);
  assert.equal((await f.call({...f.capture,uuid:randomUUID()})).status,409);
  let result=await f.call(f.capture);assert.equal(result.status,200);assert.equal(result.report.phase,'completed');assert.equal(result.report.revision,2);
  assert.equal((await f.call(f.capture)).replayed,true);
  assert.equal((await f.call({action:'read',server:'arrakis'})).campaigns.length,0);
 }finally{f.store.close();}
});
test('deed changes remove combat leases and prevent stale capture; leaving removes roster authority',async()=>{
 const f=await rig();try{
  f.clans[1].claimRevision=2;assert.equal((await f.call({action:'read',server:'arrakis'})).campaigns.length,0);assert.equal((await f.call(f.capture)).status,409);
  f.clans[1].claimRevision=1;f.clans[0].members=[];
  const read=await f.call({action:'read',server:'arrakis'});assert.equal(read.campaigns[0].teams[0].roster.length,0);assert.equal((await f.call(f.capture)).status,409);
 }finally{f.store.close();}
});

test('cosmetic clan revisions do not stop combat, but a different deed owner does',async()=>{
 const f=await rig();try{
  f.clans[1].version++;assert.equal((await f.call({action:'read',server:'arrakis'})).campaigns.length,1);
  f.clans[1].ownerUuid=randomUUID();assert.equal((await f.call({action:'read',server:'arrakis'})).campaigns.length,0);assert.equal((await f.call(f.capture)).status,409);
 }finally{f.store.close();}
});
