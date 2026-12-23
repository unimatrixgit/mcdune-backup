import {WAR_SETTLEMENT_JOB_SCHEMA} from '../node/war-settlement-jobs.mjs';
import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {BankFixture} from './postbank-fixture.mjs';
import {WAR_CAMPAIGN_SCHEMA,prepareWarCampaign,readWarCampaignReport,createWarCaptureService,cancelPreparedWarCampaign} from '../node/war-campaign-store.mjs';
import {warProvinceGeometry} from '../control-panel/public/cp-v2/cp-v2-war-province-geometry.mjs';
const now=3600000;
async function fixture(){
 const store=new BankFixture();for(const sql of [WAR_CAMPAIGN_SCHEMA,WAR_SETTLEMENT_JOB_SCHEMA])await store.query(sql.replace(' ENGINE=InnoDB DEFAULT CHARSET=utf8mb4',''));
 const parties=[0,1].map(()=>({kind:'clan',id:randomUUID()}));
 const proposal={id:randomUUID(),state:'scheduled',mode:'clan',parties,block:{startsAt:now+3600000,endsAt:now+7200000}};
 const snapshot={teams:parties.map((party,i)=>({id:'side-'+i,name:'Side '+i,party,roster:[{uuid:randomUUID()}]})),provinces:parties.map((p,i)=>{const id=randomUUID();return {id,kind:'clan',organisationId:p.id,name:'Home',sideId:'side-'+i,deedKeyId:randomUUID(),claimRevision:2,server:'arrakis',homeBlock:{id,source:'minecraft',worldUuid:randomUUID(),position:{x:i*16,y:64,z:0}}};})};
 return {store,proposal,snapshot,prepare:()=>store.transaction(tx=>prepareWarCampaign(tx,proposal,snapshot,now))};
}
test('only an agreed future block and its exact named sides can prepare a deployment',async()=>{
 const f=await fixture();try{
  assert.equal((await f.prepare()).replayed,false);assert.equal((await f.prepare()).replayed,true);
  assert.equal((await readWarCampaignReport(f.store,f.proposal.id,now)).phase,'scheduled');
  f.snapshot.teams[0].party={kind:'clan',id:randomUUID()};await assert.rejects(f.prepare(),/match the agreed/);
 }finally{f.store.close();}
});
test('capture verifier and durable campaign revision prevent unverified effects and duplicate progress',async()=>{
 const f=await fixture();try{
  const {campaign}=await f.prepare(),p=campaign.provinces[1];
  const event={eventId:randomUUID(),playerUuid:campaign.teams[0].roster[0].uuid,provinceId:p.id,server:p.server,worldUuid:p.homeBlock.worldUuid,chunkX:Math.floor(p.homeBlock.position.x/16),chunkZ:Math.floor(p.homeBlock.position.z/16),claimRevision:p.claimRevision,expectedRevision:1};
  assert.throws(()=>createWarCaptureService(f.store),/verifier/);
  const denied=createWarCaptureService(f.store,{clock:()=>campaign.startsAt+1,verifyCapture:async()=>false});await assert.rejects(denied(campaign.id,event),/could not be verified/);
  assert.equal((await readWarCampaignReport(f.store,campaign.id)).revision,1);
  const service=createWarCaptureService(f.store,{clock:()=>campaign.startsAt+1,verifyCapture:async()=>true});
  assert.equal((await service(campaign.id,event)).report.winnerSideId,'side-0');assert.equal((await service(campaign.id,event)).replayed,true);
  assert.equal((await readWarCampaignReport(f.store,campaign.id)).revision,2);
 }finally{f.store.close();}
});
test('province geometry covers the whole strategic map without overlaps or moving slot assignments',()=>{
 for(const count of [1,2,3,12,40]){
  const cells=warProvinceGeometry(count);assert.deepEqual(cells,warProvinceGeometry(count));assert.equal(cells.length,count);
  let area=0;
  for(const cell of cells){const points=[...cell.path.matchAll(/[ML]([\d.]+),([\d.]+)/g)].map(m=>[Number(m[1]),Number(m[2])]);assert.ok(points.length>=3);area+=Math.abs(points.reduce((sum,p,i)=>{const q=points[(i+1)%points.length];return sum+p[0]*q[1]-q[0]*p[1];},0)/2);}
  assert.ok(Math.abs(area-560000)<25,'Provinces must partition the complete map.');
 }
});

test('withdrawing a prepared future campaign prevents it becoming active later',async()=>{
 const f=await fixture();try{
  await f.prepare();await f.store.transaction(tx=>cancelPreparedWarCampaign(tx,f.proposal.id,now));
  assert.equal((await readWarCampaignReport(f.store,f.proposal.id,now+3600001)).phase,'cancelled');
  const p=f.snapshot.provinces[1],event={eventId:randomUUID(),playerUuid:f.snapshot.teams[0].roster[0].uuid,provinceId:p.id,server:p.server,worldUuid:p.homeBlock.worldUuid,chunkX:1,chunkZ:0,claimRevision:2,expectedRevision:2};
  const service=createWarCaptureService(f.store,{verifyCapture:async()=>true,clock:()=>now+3600001});await assert.rejects(service(f.proposal.id,event),/not active/);
 }finally{f.store.close();}
});

test('the same players or client Home Blocks cannot be booked through a second proposal',async()=>{
 const f=await fixture();try{
  await f.prepare();const another={...f.proposal,id:randomUUID()};
  await assert.rejects(f.store.transaction(tx=>prepareWarCampaign(tx,another,f.snapshot,now)),/already deployed/);
  another.block={startsAt:f.proposal.block.endsAt,endsAt:f.proposal.block.endsAt+3600000};
  assert.equal((await f.store.transaction(tx=>prepareWarCampaign(tx,another,f.snapshot,now))).replayed,false);
 }finally{f.store.close();}
});
