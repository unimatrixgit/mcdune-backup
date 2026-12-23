import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {campaignWarRelations} from '../node/war-native-relations.mjs';
import {transportDestination} from '../node/game-organisation-policy.mjs';
test('scheduled campaigns reserve every client home without enabling native war; active pairs are stable and deduplicated',()=>{
 const a=randomUUID(),b=randomUUID(),client=randomUUID(),player=randomUUID(),campaign={id:randomUUID(),mode:'clan',startsAt:100,endsAt:1000,winnerSideId:null,teams:[{id:a,clanIds:[a,client],roster:[{uuid:player}]},{id:b,clanIds:[b],roster:[]}]};
 const booked=campaignWarRelations([campaign],0);assert.equal(booked.length,2);assert.ok(booked.every(w=>w.reserved&&!w.active));assert.ok(booked.some(w=>w.attackerId===client||w.defenderId===client));
 const active=campaignWarRelations([campaign],100);assert.deepEqual(active.map(w=>w.keyId),booked.map(w=>w.keyId));assert.ok(active.every(w=>w.active&&!w.reserved));
 assert.deepEqual(campaignWarRelations([campaign],1000),[]);assert.deepEqual(campaignWarRelations([{...campaign,winnerSideId:a}],200),[]);
});
test('war transport respects the frozen roster while legacy rebellion passage keeps its original policy',()=>{
 const a={id:randomUUID(),lifecycle:'active'},b={id:randomUUID(),lifecycle:'active',homeBlock:{source:'minecraft',worldName:'caladan',position:{x:16,y:64,z:16}}},player=randomUUID(),war={keyId:randomUUID(),attackerId:a.id,defenderId:b.id,active:true,roster:[player]},state={clans:[a,b],wars:[war]};
 assert.throws(()=>transportDestination(state,'clan',a,'war-transport',war.keyId,randomUUID()),/agreed roster/);
 assert.equal(transportDestination(state,'clan',a,'war-transport',war.keyId,player).organisationId,b.id);
 delete war.roster;assert.equal(transportDestination(state,'clan',a,'war-transport',war.keyId).organisationId,b.id);
});
