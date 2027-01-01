import test from 'node:test';import assert from 'node:assert/strict';
import {creditXP,transferReservedXP} from '../node/progression-xp-ledger.mjs';
test('XP credits fill the current cap and reserve every excess point',()=>{
 const original={totalXP:90,effectiveXP:90,reserveXP:0};
 assert.deepEqual(creditXP(original,30,{capXP:100}),{totalXP:120,effectiveXP:100,reserveXP:20});
 assert.equal(original.totalXP,90);
 assert.deepEqual(creditXP({totalXP:120,effectiveXP:100,reserveXP:20},10,{capXP:100}),{totalXP:130,effectiveXP:100,reserveXP:30});
});
test('sealed reserve transfer moves XP without duplicating lifetime XP',()=>{
 const state={totalXP:180,effectiveXP:100,reserveXP:80};
 assert.deepEqual(transferReservedXP(state,{sealedAmount:80,capXP:150}),{totalXP:180,effectiveXP:150,reserveXP:30});
 assert.throws(()=>transferReservedXP(state,{sealedAmount:81,capXP:150}));
});
test('corrupt balances, negative credits and unsafe integers are rejected',()=>{
 assert.throws(()=>creditXP({totalXP:100,effectiveXP:99,reserveXP:0},10,{capXP:100}));
 assert.throws(()=>creditXP({totalXP:0,effectiveXP:0,reserveXP:0},-1,{capXP:100}));
 assert.throws(()=>creditXP({totalXP:Number.MAX_SAFE_INTEGER,effectiveXP:0,reserveXP:Number.MAX_SAFE_INTEGER},1,{capXP:100}));
});
