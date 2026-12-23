import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {expandRegisteredClaim,registeredClaimChunks} from '../node/game-claim-expansion.mjs';import {worldGuardHomeRegion} from '../node/claim-worldguard.mjs';
const base=(x=8,z=8)=>{const id=randomUUID(),position={x,y:64,z};return {organisationId:id,source:'minecraft',tier:'BC_T0',usedChunks:1,homeBlock:{id:randomUUID(),worldUuid:'11111111-1111-4111-8111-111111111111',worldName:'caladan',position},estates:[{id:randomUUID(),chunks:1,worldguard:worldGuardHomeRegion(id,position)}]};};
test('directional edges and all-directions ring use unlocked chunk capacity and preserve the home and source geometry',()=>{
 const initial=base(-8,-8),before=structuredClone(initial);for(const direction of['north','east','south','west']){const next=expandRegisteredClaim(initial,direction,36);assert.equal(next.usedChunks,2);assert.equal(registeredClaimChunks(next).length,2);assert.deepEqual(next.homeBlock,initial.homeBlock);}
 assert.equal(expandRegisteredClaim(initial,'all',36).usedChunks,9);assert.throws(()=>expandRegisteredClaim(initial,'all',8),/unlocked limit/);assert.deepEqual(initial,before);
 const north=expandRegisteredClaim(initial,'north',36);assert.equal(expandRegisteredClaim(north,'east',36).usedChunks,4);assert.equal(expandRegisteredClaim(north,'south',36).usedChunks,3);
});
test('foreign estates, malformed geometry, overflow and exhausted capacity fail without taking land',()=>{
 const initial=base(),other=base(24,8);assert.throws(()=>expandRegisteredClaim(initial,'east',36,[other]),/overlaps/);assert.throws(()=>expandRegisteredClaim(initial,'north',1),/unlocked limit/);
 assert.throws(()=>expandRegisteredClaim(initial,'invalid',36),/direction/);const bad=structuredClone(initial);Object.values(bad.estates[0].worldguard.regions)[0].min.x=1;assert.throws(()=>expandRegisteredClaim(bad,'north',36),/boundaries/);assert.equal(initial.usedChunks,1);
});
