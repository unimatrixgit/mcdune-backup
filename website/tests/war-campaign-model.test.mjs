import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {createWarCampaign,captureWarProvince,warCampaignReport,campaignPhase,interveneWorldCampaign} from '../node/war-campaign-model.mjs';
const startsAt=3600000,now=startsAt+1000;
function fixture(mode='clan'){
 const teams=Array.from({length:['universal','religious'].includes(mode)?3:2},(_,i)=>({id:'side-'+i,name:'Side '+i,roster:[{uuid:randomUUID()}]}));
 const province=(sideId,imperial=false)=>{const id=randomUUID();return {id,kind:imperial?'protected':'clan',organisationId:randomUUID(),name:'Home Block',sideId,deedKeyId:randomUUID(),claimRevision:1,server:'arrakis',homeBlock:{id,source:'minecraft',worldUuid:randomUUID(),position:{x:0,y:64,z:0}},imperial};};
 const provinces=teams.map(t=>province(t.id));if(['universal','religious'].includes(mode))provinces.push(province(teams[0].id,true));
 const input={id:randomUUID(),mode,startsAt,endsAt:startsAt+3600000,teams,provinces};
 return {input,campaign:createWarCampaign(input),teams,provinces};
}
function receipt(campaign,provinceId,side=0){
 const p=campaign.provinces.find(p=>p.id===provinceId);
 return {eventId:randomUUID(),playerUuid:campaign.teams[side].roster[0].uuid,provinceId,server:p.server,worldUuid:p.homeBlock.worldUuid,chunkX:Math.floor(p.homeBlock.position.x/16),chunkZ:Math.floor(p.homeBlock.position.z/16),claimRevision:p.claimRevision,expectedRevision:campaign.revision};
}
test('campaigns enforce their agreed roster caps and reject ambiguous team membership',()=>{
 for(const [mode,cap] of [['clan',8],['world',16],['universal',86],['religious',86]]){
  const f=fixture(mode);f.input.teams[0].roster=Array.from({length:cap+1},()=>({uuid:randomUUID()}));assert.throws(()=>createWarCampaign(f.input),/roster/);
 }
 const f=fixture();f.input.teams[1].roster=f.input.teams[0].roster;assert.throws(()=>createWarCampaign(f.input),/only one/);
});
test('native capture preserves its source snapshot, changes ownership and finishes once',()=>{
 const {campaign}=fixture(),event=receipt(campaign,campaign.provinces[1].id);
 const result=captureWarProvince(campaign,event,now),next=result.campaign;
 assert.equal(campaign.provinces[1].ownerSideId,'side-1');assert.equal(next.provinces[1].ownerSideId,'side-0');
 assert.equal(next.winnerSideId,'side-0');assert.equal(campaignPhase(next,now),'completed');
 assert.equal(captureWarProvince(next,event,now+1000).replayed,true);
 assert.throws(()=>captureWarProvince(next,{...event,playerUuid:next.teams[1].roster[0].uuid},now),/reference conflict/);
 const report=warCampaignReport(next,now);assert.equal(report.teams[0].progressPercent,100);assert.equal(report.teams[0].homeBlocks,2);
 assert.equal(JSON.stringify(report).includes(event.playerUuid),false);
});
test('capture rejects spectators, wrong servers, changed Home Blocks and stale revisions',()=>{
 const {campaign}=fixture(),event=receipt(campaign,campaign.provinces[1].id);
 for(const patch of [{playerUuid:randomUUID()},{server:'caladan'},{worldUuid:randomUUID()},{chunkX:1},{claimRevision:2},{expectedRevision:0}])assert.throws(()=>captureWarProvince(campaign,{...event,...patch},now));
 assert.throws(()=>captureWarProvince(campaign,event,startsAt-1),/not active/);
 assert.throws(()=>captureWarProvince(campaign,event,campaign.endsAt),/not active/);
});
test('Imperial final province stays hidden and immune until a challenger controls every other province',()=>{
 for(const mode of ['universal','religious']){
  let {campaign}=fixture(mode);const imperial=campaign.provinces.find(p=>p.imperial),other=campaign.provinces.find(p=>p.sideId===imperial.sideId&&!p.imperial);
  assert.equal(warCampaignReport(campaign,now).provinces.some(p=>p.id===imperial.id),false);
  assert.throws(()=>captureWarProvince(campaign,receipt(campaign,imperial.id,1),now),/cannot capture/);
  campaign=captureWarProvince(campaign,receipt(campaign,other.id,1),now).campaign;
  assert.equal(warCampaignReport(campaign,now).provinces.some(p=>p.id===imperial.id),false,'A split coalition map does not reveal the finale');
  const third=campaign.provinces.find(p=>p.sideId==='side-2');campaign=captureWarProvince(campaign,receipt(campaign,third.id,1),now+1).campaign;
  const visible=warCampaignReport(campaign,now).provinces.find(p=>p.id===imperial.id);assert.equal(visible.color,'#9855c5');
  assert.equal(campaign.imperialUnlockedAt,now+1);
  campaign=captureWarProvince(campaign,receipt(campaign,imperial.id,2),now).campaign;
  assert.equal(warCampaignReport(campaign,now).provinces.find(p=>p.id===imperial.id).color,'#45885b');
 }
});

test('the revealed Imperial finale never disappears again after a counterattack',()=>{
 let {campaign}=fixture('universal');const imperial=campaign.provinces.find(p=>p.imperial),own=campaign.provinces.find(p=>p.sideId==='side-0'&&!p.imperial),third=campaign.provinces.find(p=>p.sideId==='side-2');
 campaign=captureWarProvince(campaign,receipt(campaign,own.id,1),now).campaign;campaign=captureWarProvince(campaign,receipt(campaign,third.id,1),now+1).campaign;
 campaign=captureWarProvince(campaign,receipt(campaign,own.id,0),now+2).campaign;
 assert.equal(warCampaignReport(campaign,now+2).provinces.some(p=>p.id===imperial.id),true);assert.equal(campaign.imperialUnlockedAt,now+1);
 campaign=captureWarProvince(campaign,receipt(campaign,imperial.id,2),now+3).campaign;assert.equal(campaign.provinces.find(p=>p.imperial).ownerSideId,'side-2');
});
test('Imperial intervention is forbidden in clan wars and does not hide a world-war province',()=>{
 const clan=fixture();clan.input.provinces[0].imperial=true;assert.throws(()=>createWarCampaign(clan.input),/cannot intervene/);
 const world=fixture('world');world.input.provinces[0].imperial=true;
 const c=createWarCampaign(world.input);assert.equal(warCampaignReport(c,now).provinces.length,2);
});
test('an expired campaign does not invent a victory or transfer deeds',()=>{
 const {campaign}=fixture();assert.equal(campaignPhase(campaign,campaign.endsAt),'expired');assert.equal(warCampaignReport(campaign,campaign.endsAt).winnerSideId,null);
 const invalid=fixture();invalid.input.provinces[1].homeBlock={...structuredClone(invalid.input.provinces[0].homeBlock),id:invalid.input.provinces[1].id};assert.throws(()=>createWarCampaign(invalid.input),/share one Home Block/);
});

test('Green enters an active World War without altering Blue or Red progress and must conquer all provinces',()=>{
 const f=fixture('world');f.input.teams[0].homeServer='arrakis';f.input.teams[1].homeServer='caladan';const extra=structuredClone(f.input.provinces[1]);extra.id=randomUUID();extra.organisationId=randomUUID();extra.homeBlock.id=extra.id;extra.homeBlock.worldUuid=randomUUID();f.input.provinces.push(extra);const c=createWarCampaign(f.input),prior=captureWarProvince(c,receipt(c,c.provinces[1].id),now).campaign;
 const team={id:'green',party:{kind:'politics',id:'ordos'},name:'Green',homeServer:'sigma-draconis-iv',roster:Array.from({length:16},()=>({uuid:randomUUID()}))};const province=structuredClone(extra);province.id=randomUUID();province.organisationId=randomUUID();province.homeBlock.id=province.id;province.homeBlock.worldUuid=randomUUID();province.sideId=team.id;province.server=team.homeServer;
 const green=interveneWorldCampaign(prior,{team,provinces:[province]},now+1);assert.deepEqual(green.teams.slice(0,2),prior.teams);assert.deepEqual(green.provinces.slice(0,3),prior.provinces);assert.deepEqual(green.captures,prior.captures);assert.equal(green.provinces[3].ownerSideId,'green');assert.throws(()=>interveneWorldCampaign(green,{team,provinces:[province]},now+2),/two-team/);assert.throws(()=>interveneWorldCampaign(prior,{team:{...team,homeServer:'caladan'},provinces:[province]},now+2),/independent/);
 let result=green;for(const p of green.provinces.slice(0,3))result=captureWarProvince(result,receipt(result,p.id,2),now+3).campaign;assert.equal(result.winnerSideId,'green');assert.equal(warCampaignReport(result,now+3).teams[2].progressPercent,100);
});
