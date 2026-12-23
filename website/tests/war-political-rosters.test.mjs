import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {buildPoliticalCampaignSnapshot,currentPoliticalCampaign,politicalWarParties} from '../node/war-political-rosters.mjs';
import {createWarCampaign,captureWarProvince,imperialProvinceLocked} from '../node/war-campaign-model.mjs';
import {campaignWarRelations} from '../node/war-native-relations.mjs';
const party=id=>({kind:'politics',id});
export function politicalFixture(mode='universal'){
 const offices=['emperor','atreides','harkonnen','spacing_guild','muad_dib','ordos'].map((officeKey,i)=>{const uuid=randomUUID(),home=randomUUID();return {id:randomUUID(),officeKey,name:officeKey,lifecycle:'active',leader:{uuid},source:{keyId:randomUUID(),termId:randomUUID()},members:[{uuid,name:officeKey}],homeServer:['kaitain','caladan','giedi-prime','arrakis','arrakis','sigma-draconis-iv'][i],claimRevision:1,homeBlock:{id:home,source:'minecraft',worldUuid:randomUUID(),position:{x:16*i,y:64,z:0}}};});
 const member=randomUUID(),clan={id:randomUUID(),name:'Mother',ownerUuid:member,lifecycle:'active',members:[{uuid:member}],parent:{kind:'politics',id:'atreides'}},client={id:randomUUID(),name:'Client',lifecycle:'active',ownerUuid:randomUUID(),members:[],parent:{kind:'clan',id:clan.id}};
 const state={offices,clans:[clan,client],companies:[]},proposal={mode,parties:(mode==='world'?['atreides','harkonnen']:mode==='religious'?['spacing_guild','muad_dib','ordos']:['emperor','atreides','harkonnen']).map(party)},charters=[];
 return {state,proposal,charters,offices,clan,client,snapshot:()=>buildPoliticalCampaignSnapshot(state,proposal,charters)};
}
test('political snapshots include current military members and nested clans without changing their deeds',()=>{
 const f=politicalFixture(),before=JSON.stringify(f.state),snapshot=f.snapshot();
 assert.equal(snapshot.teams.length,3);assert.equal(snapshot.provinces.at(-1).officeKey,'emperor');assert.equal(snapshot.teams[1].roster.length,2);assert.ok(snapshot.teams[1].clanIds.includes(f.client.id));assert.equal(JSON.stringify(f.state),before);
 const campaign=createWarCampaign({...snapshot,id:randomUUID(),...f.proposal,startsAt:3600000,endsAt:7200000});
 assert.equal(currentPoliticalCampaign(campaign,f.state,f.charters).size,4);
 f.clan.members=[];assert.equal(currentPoliticalCampaign(campaign,f.state,f.charters).size,3);
 f.offices[1].source.termId=randomUUID();assert.throws(()=>currentPoliticalCampaign(campaign,f.state,f.charters),/mandate changed/);
});
test('all three native pairs and their client branches are projected; finale unlocks only after a challenger owns the rest',()=>{
 const f=politicalFixture(),campaign=createWarCampaign({...f.snapshot(),id:randomUUID(),...f.proposal,startsAt:3600000,endsAt:7200000});
 const relations=campaignWarRelations([campaign],3600001);for(let i=0;i<3;i++)for(let j=i+1;j<3;j++)assert.ok(relations.some(r=>[r.attackerId,r.defenderId].includes(campaign.teams[i].id)&&[r.attackerId,r.defenderId].includes(campaign.teams[j].id)));
 const target=campaign.provinces.at(-1);assert.equal(imperialProvinceLocked(campaign,target),true);
 let current=campaign;for(const p of campaign.provinces.filter(p=>!p.imperial&&p.sideId!==campaign.teams[1].id))current=captureWarProvince(current,{eventId:randomUUID(),playerUuid:campaign.teams[1].roster[0].uuid,provinceId:p.id,server:p.server,worldUuid:p.homeBlock.worldUuid,chunkX:Math.floor(p.homeBlock.position.x/16),chunkZ:0,claimRevision:1,expectedRevision:current.revision},3600002).campaign;
 assert.equal(imperialProvinceLocked(current,target),false);
});
test('religious Guild side automatically includes the Emperor; political allies keep their own original clan branches',()=>{
 const f=politicalFixture('religious');f.proposal.allies=[{sideKey:'politics:spacing_guild',ally:party('atreides'),accepted:true}];
 const snapshot=f.snapshot();assert.deepEqual(snapshot.teams[0].officeKeys,['spacing_guild','atreides','emperor']);assert.ok(snapshot.teams[0].clanIds.includes(f.client.id));
 assert.equal(snapshot.provinces.filter(p=>p.imperial).length,1);
 f.proposal.allies.push({sideKey:'politics:muad_dib',ally:party('atreides'),accepted:true});assert.throws(()=>f.snapshot(),/opposing sides/);
});
test('missing homes, overlapping offices and changed charters cannot silently form a campaign',()=>{
 const f=politicalFixture('world');delete f.offices[1].homeBlock;assert.throws(()=>f.snapshot(),/Home Block/);
 assert.deepEqual(politicalWarParties('world',[party('emperor'),party('atreides')]).map(p=>p.id),['emperor','atreides']);assert.throws(()=>politicalWarParties('world',[party('emperor'),party('spacing_guild')]),/native world/);
 assert.throws(()=>politicalWarParties('religious',[party('emperor'),party('atreides'),party('harkonnen')]),/Faith/);
});
test('Imperial intervention replaces one world province and cannot intervene in clan wars',()=>{
 const f=politicalFixture('world');f.proposal.allies=[{sideKey:'politics:atreides',ally:party('emperor'),accepted:true}];
 const snapshot=f.snapshot();assert.equal(snapshot.provinces.length,2);assert.equal(snapshot.provinces.some(p=>p.officeKey==='atreides'),false);assert.equal(snapshot.provinces.at(-1).officeKey,'emperor');assert.equal(snapshot.provinces.at(-1).sideId,snapshot.teams[0].id);
 assert.deepEqual(politicalWarParties('universal',[party('harkonnen'),party('atreides'),party('emperor')]).map(p=>p.id),['emperor','harkonnen','atreides']);
});
