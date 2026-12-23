import test from 'node:test';import assert from 'node:assert/strict';
import {economicIndex,demandFactor,systemPrice,indexedRateBps,indexedPay} from '../node/jarvis-economy-policy.mjs';
test('circulation index has an explicit positive baseline and stable neutral demand',()=>{
 assert.equal(economicIndex({circulatingMinor:1600,referenceMinor:100}),2);
 assert.equal(demandFactor({sold:0,offered:0}),1);
 assert.throws(()=>economicIndex({circulatingMinor:100,referenceMinor:0}));
 assert.throws(()=>demandFactor({sold:-1,offered:0}));
});
test('system price respects absolute bounds, daily movement and minor-unit rounding',()=>{
 assert.equal(systemPrice({baseMinor:10000,currentMinor:10000,index:2}),10500);
 assert.equal(systemPrice({baseMinor:10000,currentMinor:10000,index:0}),9500);
 assert.equal(systemPrice({baseMinor:10000,currentMinor:20000,index:99}),20000);
 assert.equal(systemPrice({baseMinor:10000,currentMinor:5000,index:0}),5000);
 assert.equal(systemPrice({baseMinor:1,currentMinor:1,index:2}),1);
 assert.throws(()=>systemPrice({baseMinor:100,currentMinor:999,index:1}));
});
test('rates use basis points and explicit policy bounds',()=>{
 const shared={index:1.2,minBps:0,maxBps:2000};
 assert.equal(indexedRateBps({...shared,baseBps:200,sensitivityBps:500}),300);
 assert.equal(indexedRateBps({...shared,baseBps:450,sensitivityBps:1000}),650);
 assert.equal(indexedRateBps({...shared,index:100,baseBps:450,sensitivityBps:1000}),2000);
});
test('pay indexes from base salary rather than compounding an unchanged index',()=>{
 assert.equal(indexedPay({baseMinor:10000,currentMinor:10000,index:1.2}),10500);
 assert.equal(indexedPay({baseMinor:10000,currentMinor:12000,index:1.2}),12000);
 assert.equal(indexedPay({baseMinor:10000,currentMinor:10000,index:0.8}),9500);
});
