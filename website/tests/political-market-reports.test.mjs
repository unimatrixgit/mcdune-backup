import test from 'node:test';import assert from 'node:assert/strict';
import {aggregateMarketReport,createPoliticalMarketReports} from '../node/political-market-reports.mjs';
import {originPayload} from './native-origin-fixture.mjs';
const listing=(id,world='caladan',extra={})=>({id,material:'DIAMOND',payload:originPayload(world),quantity:32,price:'2.50',seller:'secret player',seller_name:'private name',...extra});
test('reports aggregate only available valid listings using creation origin, with integer stock value and no seller information',()=>{
 const report=aggregateMarketReport([listing(1),listing(2,'arrakis'),listing(3,'caladan',{quantity:0})],{arrakis:{embargoUntil:2000}},1000);
 assert.equal(report.listedStacks,1);assert.equal(report.units,'32');assert.equal(report.askingValueMinor,'8000');assert.equal(report.unsupportedListings,1);assert.equal(report.byWorld[0].world,'caladan');assert.doesNotMatch(JSON.stringify(report),/secret player|private name|seller|payload/);
 const large=aggregateMarketReport([listing(1,'caladan',{quantity:Number.MAX_SAFE_INTEGER,price:'1000000'})],{},1000);assert.equal(large.askingValueMinor,String(BigInt(Number.MAX_SAFE_INTEGER)*100000000n));assert.throws(()=>aggregateMarketReport(Array(5001).fill(listing(1)),{},1000),/unavailable/);
});
test('report adapters require matching transaction hosts and verified native tables before reading market data',async()=>{
 const connection={db:'bankdata',host:'one',port:3306,server_id:1};let reads=0;
 const central={worldTradeEnabled:false,query:async()=>[connection]},bank={first:async()=>({...connection,host:'two'}),query:async()=>{reads++;return[];}};
 await assert.rejects(createPoliticalMarketReports(central,bank,{DUNE_INVENTORY_DATABASE_URL:'mysql://report.invalid/gameplay'}).ready(),/unavailable/);assert.equal(reads,0);
 await assert.rejects(createPoliticalMarketReports(central,bank,{DUNE_INVENTORY_DATABASE_URL:'mysql://report.invalid/bad-schema'}).ready(),/unavailable/);
});
test('Guild reports count only bounded confirmed arrivals while Ordos cannot read passenger data',async()=>{
 const connection={db:'bankdata',host:'one',port:3306,server_id:1},central={worldTradeEnabled:false,query:async()=>[connection]},calls=[];
 const bank={first:async()=>connection,query:async sql=>sql.includes('information_schema')?[{name:'dune_exchange_listings',engine:'InnoDB'}]:[]};
 const service=createPoliticalMarketReports(central,bank,{DUNE_INVENTORY_DATABASE_URL:'mysql://report.invalid/gameplay'}),tx={query:async(sql,args)=>{calls.push({sql,args});if(sql.includes('information_schema'))return[{name:'pb_guild_passages',engine:'InnoDB'},{name:'pb_smuggler_passages',engine:'InnoDB'}];if(sql.includes('dune_exchange_listings'))return[listing(1)];if(sql.includes('pb_guild_passages'))return[{destination:'arrakis',total:3}];throw Error('Unexpected read');}};
 const ordos=await service.report(tx,{office:'ordos'},1000);assert.equal(ordos.transport,undefined);assert.equal(calls.some(c=>c.sql.includes('pb_guild_passages')),false);
 const guild=await service.report(tx,{office:'spacing_guild'},1000);assert.deepEqual(guild.transport.arrivals,[{world:'arrakis',total:3}]);const query=calls.find(c=>c.sql.includes("state='arrived'"));assert.deepEqual(query.args,[1000-7*86400000,1000]);assert.doesNotMatch(query.sql,/minecraft_uuid|actor_id|fare_minor/);
});
