import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {companyFixture} from './company-deed-fixture.mjs';import {ECONOMIC_SNAPSHOT_SCHEMA,createEconomicSnapshots} from '../node/jarvis-economic-snapshots.mjs';
import {createEconomyHistory} from '../node/jarvis-economy-public.mjs';
import {normalisedEconomicSeries} from '../control-panel/public/cp-v2/cp-v2-economy-chart.mjs';
test('public economy history stays empty until real snapshots exist and rejects writes and ambiguous filters',async()=>{
 const {db,keys}=await companyFixture();try{
 await db.query(ECONOMIC_SNAPSHOT_SCHEMA);const route=createEconomyHistory(db,{clock:()=>10000}),url='https://cp.dunerealms.com/api/bank/public/economy';
 assert.equal((await (await route(new Request(url))).json()).state,'awaiting-baseline');
 assert.equal((await route(new Request(url,{method:'POST'}))).status,405);
 for(const query of ['?period=30D&period=7D','?accountId=someone','?period=forever'])assert.equal((await route(new Request(url+query))).status,400);
 const service=createEconomicSnapshots(db,keys,{authorize:async()=>true,clock:()=>10000});
 await service.capture({}, {id:randomUUID(),baselineId:'new-budget',observedAt:9000,policyVersion:1,circulatingMinor:10000,referenceMinor:10000,indexMicros:1000000});
 const data=await (await route(new Request(url))).json();assert.equal(data.records.length,1);assert.equal(data.baselineId,'new-budget');assert.equal(data.records[0].circulatingMinor,10000);assert.equal(data.records[0].savingsBps,null);
 assert(!Object.hasOwn(data.records[0],'code'));assert(!Object.hasOwn(data.records[0],'accountId'));
 }finally{db.close();}
});
test('normalisation preserves gaps and never invents a line from a zero baseline',()=>{
 assert.deepEqual(normalisedEconomicSeries([{v:100},{v:null},{v:120}],'v'),[{i:0,value:100},null,{i:2,value:120}]);
 assert.deepEqual(normalisedEconomicSeries([{v:0},{v:100}],'v'),[]);
 assert.deepEqual(normalisedEconomicSeries([{v:null},{v:50}],'v'),[null,{i:1,value:100}]);
 assert.deepEqual(normalisedEconomicSeries([],'v'),[]);
});

test('a reset hides old-epoch charts while awaiting the real payroll',async()=>{const route=createEconomyHistory({query:async()=>{throw Error('Old history must not be read');}},{clock:()=>10000,bank:{first:async()=>({policy_json:JSON.stringify({enabled:true,state:'awaiting-payroll',epoch:'new-epoch',resetAt:9000}),version:1})}});const data=await(await route(new Request('https://cp.dunerealms.com/api/bank/public/economy'))).json();assert.equal(data.state,'awaiting-payroll');assert.deepEqual(data.records,[]);assert.match(data.message,/first completed payroll/);});
