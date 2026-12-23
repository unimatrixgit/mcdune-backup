import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {projectMilitaryClans,militaryClanId,politicalBankReference} from '../node/war-military-projection.mjs';
import {scopeNativeState} from '../node/native-server-scope.mjs';
import {entityId} from '../node/postbank-authority.mjs';
const source=()=>{const owner={uuid:randomUUID(),name:'Leader'},home={id:randomUUID(),source:'minecraft',worldUuid:randomUUID(),position:{x:10,y:64,z:10}};return {clans:[{id:randomUUID(),lifecycle:'active',homeServer:'caladan',members:[owner],parent:{kind:'politics',id:'emperor'}}],companies:[],offices:[{id:randomUUID(),officeKey:'emperor',name:'Emperor',lifecycle:'active',homeServer:'kaitain',homeBlock:home,claimRevision:4,members:[{...owner,role:'officeholder'}],leader:owner,source:{keyId:randomUUID(),termId:randomUUID()}}],wars:[],review:[]};};
test('military faction reuses POL deed, roster, art, bank and exact Home Block without duplicating primary membership',()=>{
 const state=source(),before=structuredClone(state),view=projectMilitaryClans(state),mil=view.clans[1];
 assert.deepEqual(state,before);assert.equal(mil.name,'Sardaukar');assert.equal(mil.id,militaryClanId('emperor'));assert.equal(mil.source.keyId,state.offices[0].source.keyId);
 assert.deepEqual(mil.homeBlock,state.offices[0].homeBlock);assert.equal(mil.claimRevision,4);assert.deepEqual(mil.members,[]);assert.deepEqual(mil.militaryMembers,state.offices[0].members);assert.deepEqual(mil.claimedChunks,[]);assert.equal(mil.homeProjection,'shared-political');assert.equal(mil.bank.entityId,entityId('office','emperor'));
 assert.equal(view.clans[0].parent.id,mil.id);assert.deepEqual(view.clans[0].members,state.clans[0].members);assert.equal(view.clans[0].parent.sourceOfficeKey,'emperor');
});
test('world databases include local counterparts and only their referenced foreign military mother',()=>{
 const view=projectMilitaryClans(source());assert.equal(scopeNativeState(view,'caladan').clans.length,2);assert.equal(scopeNativeState(view,'kaitain').clans.length,1);assert.equal(scopeNativeState(view,'arrakis').clans.length,0);
});
test('unresolved political deed retains its native identity for review and unknown banks are not invented',()=>{
 const state=source();state.offices[0].militaryReview=true;const view=projectMilitaryClans(state);assert.equal(view.clans.length,1);assert.deepEqual(view.review.at(-1),{kind:'clan',id:militaryClanId('emperor')});
 assert.equal(politicalBankReference('clan_delegate'),null);assert.throws(()=>militaryClanId('made-up'),/Unknown/);
});
