import test from 'node:test';import assert from 'node:assert/strict';
import {createApplication} from '../node/server.mjs';
const settings={EXCHANGE_READ_TOKEN:'r'.repeat(32),SERVER_CONTROL_TOKEN:'s'.repeat(64)};
const db={prepare(sql){return{bind(){return this;},async first(){assert.match(sql,/website_settings/);return{setting_value:'true'};},async all(){assert.match(sql,/site_clan_kits/);return{results:[]};}};}};
const listing={listingId:'12345678-1234-4234-9234-123456789012',listingVersion:2,blueprintVersion:3,priceCents:1000,name:'Current faction kit',sellerName:'House',quality:'common',commerceKind:'faction_sale',purchaseAvailable:false,completedSales:0};
test('actual public Exchange catalogue route uses the central bridge without an obsolete control-panel port or leaking credentials',async()=>{
 let calls=0;const app=createApplication(db,settings,{kitCatalogueFetch:async(url,init)=>{calls++;assert.equal(url,'https://cp.dunerealms.com/internal/kits/catalogue');assert.equal(init.headers.Authorization,'Bearer '+settings.EXCHANGE_READ_TOKEN);return Response.json({currency:'dunemarks',listings:[{...listing,privateField:'never-public'}]});}});
 const url='https://www.dunerealms.com/api/kits/catalogue',r=await app(new Request(url));assert.equal(r.status,200);const body=await r.text();assert.equal(JSON.parse(body).listings[0].blueprintVersion,3);for(const secret of [settings.SERVER_CONTROL_TOKEN,settings.EXCHANGE_READ_TOKEN,'privateField'])assert.ok(!body.includes(secret));
 assert.equal((await app(new Request(url))).status,200);assert.equal(calls,1,'bounded public cache shares the actual bridge');
 assert.equal((await app(new Request(url,{method:'POST'}))).status,405);assert.equal((await app(new Request(url+'?override=1'))).status,405);assert.equal(calls,1);
});
test('actual public catalogue route keeps upstream failures unavailable and retries rather than inventing kits',async()=>{
 let calls=0;const app=createApplication(db,settings,{kitCatalogueFetch:async()=>{calls++;return calls===1?new Response('offline',{status:503}):Response.json({currency:'dunemarks',listings:[listing]});}});
 const url='https://www.dunerealms.com/api/kits/catalogue';assert.equal((await app(new Request(url))).status,503);assert.equal((await app(new Request(url))).status,200);assert.equal(calls,2);
});
