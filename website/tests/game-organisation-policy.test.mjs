import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {boardingOpen,gameHomeLocation,transportDestination} from '../node/game-organisation-policy.mjs';
test('Home Block writes require actual planet coordinates, never lobby or mismatched servers',()=>{
 const location={server:'caladan',worldName:'caladan',worldUuid:randomUUID(),position:{x:-1,y:64,z:16}};
 assert.equal(gameHomeLocation(location).position.x,-1);
 for(const change of [{server:'lobby'},{worldName:'guild_lobby'},{worldName:'arrakis'},{worldUuid:'-'.repeat(36)},{position:{x:1.5,y:64,z:0}},{position:{x:0,y:-65,z:0}},{command:'claim'}])assert.throws(()=>gameHomeLocation({...location,...change}));
});
test('shared Imperial and war passage has exactly three five-minute boarding windows',()=>{
 for(let minute=0;minute<60;minute++)assert.equal(boardingOpen(Date.UTC(2026,10,21,20,minute)),minute%20<5);
 assert.equal(boardingOpen(Date.UTC(2026,10,21,20,5)),false);
});
test('deployment needs a live participating clan and game-sourced destination',()=>{
 const home={source:'minecraft',worldName:'caladan',position:{x:20,y:64,z:20}},a={id:randomUUID(),homeBlock:home,lifecycle:'active'},b={id:randomUUID(),homeBlock:home,lifecycle:'active'},keyId=randomUUID();
 const state={clans:[a,b],wars:[{keyId,attackerId:a.id,defenderId:b.id,active:true}]};
 assert.equal(transportDestination(state,'clan',a,'war-transport',keyId).organisationId,b.id);
 assert.throws(()=>transportDestination(state,'company',a,'war-transport',keyId));state.wars[0].active=false;assert.throws(()=>transportDestination(state,'clan',a,'war-transport',keyId));
 assert.throws(()=>transportDestination(state,'clan',{...a,homeBlock:{...home,source:'web-development'}},'travel-home'));
});
