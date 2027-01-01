import test from 'node:test';import assert from 'node:assert/strict';
import {holdsOnWorld,createNativeHoldingCheck} from '../node/travel-holdings.mjs';
const U='11111111-1111-1111-1111-111111111111';
const state={clans:[{lifecycle:'active',hidden:false,homeServer:'giedi-prime',homeBlock:{source:'minecraft',revision:1,worldName:'giedi_prime'},members:[{uuid:U.toUpperCase()}]},{lifecycle:'archived',hidden:false,homeServer:'kaitain',members:[{uuid:U}]}],
 companies:[{lifecycle:'active',hidden:true,homeServer:'caladan',members:[{uuid:U}]},{lifecycle:'active',hidden:false,homeServer:'sigma_draconis_iv',homeBlock:{source:'minecraft',revision:1,worldName:'sigma_draconis_iv'},members:[{uuid:U}]}]};
test('an active clan or company with a Home Block on the world counts, whatever the spelling of the world',()=>{
 assert.equal(holdsOnWorld(state,U,'giedi_prime'),true);assert.equal(holdsOnWorld(state,U,'sigma-draconis-iv'),true);
});
test('archived, hidden and foreign records and unknown people do not count',()=>{
 assert.equal(holdsOnWorld(state,U,'kaitain'),false);assert.equal(holdsOnWorld(state,U,'caladan'),false);assert.equal(holdsOnWorld(state,'22222222-2222-2222-2222-222222222222','giedi_prime'),false);
 assert.equal(holdsOnWorld(null,U,'giedi_prime'),false);assert.equal(holdsOnWorld(state,'', 'giedi_prime'),false);
});
test('the central state is cached for a minute',async()=>{
 let reads=0,now=0;const check=createNativeHoldingCheck(null,{clock:()=>now,read:async()=>{reads++;return state;}});
 assert.equal(await check(null,U,'giedi_prime'),true);assert.equal(await check(null,U,'giedi_prime'),true);assert.equal(reads,1);now=60001;await check(null,U,'giedi_prime');assert.equal(reads,2);
});


test('a registration world without a current native Home Block does not give a discount',()=>{
 const record={lifecycle:'active',hidden:false,homeServer:'giedi_prime',members:[{uuid:U}]};
 assert.equal(holdsOnWorld({clans:[record]},U,'giedi_prime'),false);
 assert.equal(holdsOnWorld({clans:[{...record,homeBlock:{source:'minecraft',revision:1,worldName:'caladan'}}]},U,'giedi_prime'),false);
});

test('booking re-reads current membership instead of spending a cached discount',async()=>{
 let snapshot=state,reads=0;const check=createNativeHoldingCheck(null,{read:async()=>{reads++;return snapshot;}});
 assert.equal(await check(null,U,'giedi_prime'),true);snapshot={clans:[],companies:[]};
 assert.equal(await check(null,U,'giedi_prime',{fresh:true}),false);assert.equal(reads,2);
});
