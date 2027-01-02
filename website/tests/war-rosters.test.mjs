import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {clanWarBranch,buildClanWarRoster,buildClanCampaignSnapshot} from '../node/war-rosters.mjs';
import {createWarCampaign} from '../node/war-campaign-model.mjs';
const clan=(parent=null)=>{const id=randomUUID(),home=randomUUID(),player=randomUUID();return {id,ownerUuid:player,name:'Clan '+id,lifecycle:'active',version:1,parent:parent?{kind:'clan',id:parent}:null,members:[{uuid:player,name:'Captain',role:'owner'}],homeServer:'arrakis',claimRevision:1,homeBlock:{id:home,source:'minecraft',worldUuid:randomUUID(),position:{x:0,y:64,z:0}}};};
test('clients and grandchildren autofill their original mother without rewriting any ownership record',()=>{
 const a=clan(),b=clan(a.id),c=clan(b.id),other=clan(),rows=[c,other,b,a],before=structuredClone(rows);
 const branch=clanWarBranch(rows,a.id);assert.deepEqual(branch.map(c=>c.id),[a.id,b.id,c.id]);
 const roster=buildClanWarRoster(branch,2);assert.equal(roster.roster.length,2);assert.equal(roster.reserves.length,1);assert.equal(roster.roster[0].uuid,a.members[0].uuid);assert.deepEqual(rows,before);
});
test('the agreed clan proposal resolves actual native Home Blocks and includes client provinces',()=>{
 const a=clan(),b=clan(a.id),enemy=clan(),clans=[a,b,enemy],parties=[a,enemy].map(c=>({kind:'clan',id:c.id}));
 const snapshot=buildClanCampaignSnapshot({clans},parties,clans.map(c=>({clan_id:c.id,key_id:randomUUID()})));
 const campaign=createWarCampaign({...snapshot,id:randomUUID(),mode:'clan',startsAt:3600000,endsAt:7200000});assert.equal(campaign.provinces.length,3);assert.equal(campaign.teams[0].roster.length,2);
});
test('cyclic branches, protected targets, missing native homes and unverified UUIDs fail closed',()=>{
 const a=clan(),b=clan(a.id);a.parent={kind:'clan',id:b.id};assert.throws(()=>clanWarBranch([a,b],randomUUID()),/no longer active/);assert.throws(()=>clanWarBranch([a,b],a.id),/cycle/);
 const outsider=clan();assert.throws(()=>clanWarBranch([a,b,outsider],outsider.id),/cycle/);
 const x=clan(),y=clan(),parties=[x,y].map(c=>({kind:'clan',id:c.id}));x.protected=true;assert.throws(()=>buildClanCampaignSnapshot({clans:[x,y]},parties,[]),/Protected/);
 x.protected=false;x.homeBlock.source='web-development';assert.throws(()=>buildClanCampaignSnapshot({clans:[x,y]},parties,[]),/in game/);
 assert.throws(()=>buildClanWarRoster([{members:[{uuid:'fake'}]}],8),/verified game/);
});

test('explicit roster can choose client reserves, rejects outsiders and uses charter owner priority',()=>{
 const a=clan(),child=clan(a.id),extra=randomUUID();a.members.push({uuid:extra,name:'Member',role:'member'});a.members[0].role='member';
 const branch=[a,child],before=structuredClone(branch);
 assert.equal(buildClanWarRoster(branch,1).roster[0].uuid,a.ownerUuid);
 const selected=buildClanWarRoster(branch,1,[child.ownerUuid]);assert.equal(selected.roster[0].uuid,child.ownerUuid);assert.equal(selected.reserves.length,2);
 assert.throws(()=>buildClanWarRoster(branch,1,[randomUUID()]),/no longer belongs/);assert.throws(()=>buildClanWarRoster(branch,1,[extra,child.ownerUuid]),/capacity/);
 assert.throws(()=>buildClanWarRoster(branch,8,[extra,extra]),/unique/);assert.deepEqual(branch,before);
});
test('a conquered client gains only voluntarily pledged verified Imperial candidates, not an extra clan-war side or province',()=>{const target=clan(),enemy=clan(),soldier=randomUUID();target.parent={kind:'politics',id:'emperor',origin:'conquest'};const emperor={id:randomUUID(),officeKey:'emperor',lifecycle:'active',leader:{uuid:soldier},members:[{uuid:soldier,name:'Imperial soldier'}],source:{keyId:randomUUID(),termId:randomUUID()}},state={clans:[target,enemy],offices:[emperor]},parties=[target,enemy].map(c=>({kind:'clan',id:c.id})),charters=state.clans.map(c=>({clan_id:c.id,key_id:randomUUID()}));assert.equal(buildClanCampaignSnapshot(state,parties,charters).teams[0].roster.length,1);const support={sideKey:'clan:'+target.id,ally:{kind:'politics',id:'emperor'},accepted:true};const defended=buildClanCampaignSnapshot(state,parties,charters,{}, {},[support]);assert.equal(defended.teams.length,2);assert.equal(defended.provinces.length,2);assert.ok(defended.teams[0].roster.some(m=>m.uuid===soldier));assert.equal(defended.teams[0].mandates[0].termId,emperor.source.termId);});
