import test from 'node:test';
import assert from 'node:assert/strict';
import {createKitCatalogueBridge,createPublicKitMarket,publicKitCatalogue} from '../node/kit-catalogue.mjs';
const token='x'.repeat(64),readToken='y'.repeat(32);
const catalogue={currency:'dunemarks',listings:[]};
test('retired Player Kit offers disappear while clan kits using the older personal-sale category remain',()=>{
 const base={listingVersion:1,blueprintVersion:1,priceCents:10000,name:'Kit',sellerName:'Seller',quality:'common',completedSales:0,commerceKind:'personal_sale'};
 const rows=['player','clan'].map((shopType,i)=>({...base,shopType,listingId:`${i+1}2345678-1234-4234-9234-123456789012`}));
 const output=publicKitCatalogue({currency:'dunemarks',listings:rows});assert.equal(output.listings.length,1);assert.equal(output.listings[0].shopType,'clan');
});
test('internal kit catalogue uses protected native fetch and honors disabled rollout gate',async()=>{
 let options;
 const db={prepare(){return {async first(){return {setting_value:'false'};},async all(){return {results:[]};}};}};
 const handler=createKitCatalogueBridge({EXCHANGE_READ_TOKEN:readToken,SERVER_CONTROL_TOKEN:token},{db,fetcher:async(_url,init)=>{options=init;return Response.json(catalogue);}});
 const response=await handler(new Request('https://cp.dunerealms.com/internal/kits/catalogue',{headers:{Authorization:'Bearer '+readToken}}));
 assert.equal(response.status,200);
 assert.equal(options.redirect,'error');assert.equal(options.cache,'no-store');
 assert.equal(options.headers.Authorization,'Bearer '+token);
});
test('internal kit catalogue refuses malformed native payloads',async()=>{
 for(const response of [new Response('<html/>',{headers:{'Content-Type':'text/html'}}),Response.json({listings:null,currency:'dunemarks'}),Response.json({listings:[],currency:'dunemarks',padding:'x'.repeat(1048576)})]){
  const handler=createKitCatalogueBridge({EXCHANGE_READ_TOKEN:readToken,SERVER_CONTROL_TOKEN:token},{fetcher:async()=>response});
  assert.equal((await handler(new Request('https://cp.dunerealms.com/internal/kits/catalogue',{headers:{Authorization:'Bearer '+readToken}}))).status,503);
 }
});
test('public kit market refuses redirects and malformed upstream data',async()=>{
 let options;
 const handler=createPublicKitMarket({EXCHANGE_READ_TOKEN:readToken},{fetcher:async(_url,init)=>{options=init;return new Response('<html/>',{headers:{'Content-Type':'text/html'}});}});
 assert.equal((await handler(new Request('https://www.dunerealms.com/api/kits/catalogue'))).status,503);
 assert.equal(options.redirect,'error');assert.equal(options.cache,'no-store');
 assert.equal(options.headers.Authorization,'Bearer '+readToken);
});

test('public catalogue rejects duplicate listing IDs including case variants',()=>{
 const id='12345678-1234-4234-9234-123456789012';
 const listing={listingId:id,listingVersion:1,blueprintVersion:1,priceCents:10000,name:'Kit',sellerName:'Seller',quality:'common',completedSales:0};
 assert.throws(()=>publicKitCatalogue({currency:'dunemarks',listings:[listing,{...listing,listingId:id.toUpperCase()}]}),/Invalid catalogue/);
});
test('public catalogue fails closed on missing purchase flags for non-personal kits',()=>{
 const id='12345678-1234-4234-9234-123456789012';
 const listing={listingId:id,listingVersion:1,blueprintVersion:1,priceCents:10000,name:'Kit',sellerName:'Seller',quality:'common',completedSales:0};
 for(const kind of ['official_sale','faction_sale','server_sale']){
  assert.equal(publicKitCatalogue({currency:'dunemarks',listings:[{...listing,commerceKind:kind}]}).listings[0].purchaseAvailable,false);
 }
 assert.equal(publicKitCatalogue({currency:'dunemarks',listings:[{...listing,commerceKind:'personal_sale',shopType:'clan'}]}).listings[0].purchaseAvailable,true);
 assert.equal(publicKitCatalogue({currency:'dunemarks',listings:[{...listing,commerceKind:'personal_sale',shopType:'clan',purchaseAvailable:false}]}).listings[0].purchaseAvailable,false);
});

test('internal catalogue preserves native disabled listings even when rollout gate is enabled',async()=>{
 const listing={listingId:'12345678-1234-4234-9234-123456789012',listingVersion:1,blueprintVersion:1,priceCents:10000,name:'Kit',sellerName:'Seller',quality:'common',completedSales:0,commerceKind:'official_sale',purchaseAvailable:false};
 const db={prepare(){return {async first(){return {setting_value:'true'};},async all(){return {results:[]};}};}};
 const handler=createKitCatalogueBridge({EXCHANGE_READ_TOKEN:readToken,SERVER_CONTROL_TOKEN:token},{db,fetcher:async()=>Response.json({currency:'dunemarks',listings:[listing]})});
 const response=await handler(new Request('https://cp.dunerealms.com/internal/kits/catalogue',{headers:{Authorization:'Bearer '+readToken}}));
 assert.equal(response.status,200);assert.equal((await response.json()).listings[0].purchaseAvailable,false);
});
test('internal catalogue keeps personal sales disabled when native explicitly denies purchase',async()=>{
 const listing={listingId:'12345678-1234-4234-9234-123456789012',listingVersion:1,blueprintVersion:1,priceCents:10000,name:'Kit',sellerName:'Seller',quality:'common',completedSales:0,commerceKind:'personal_sale',shopType:'clan',purchaseAvailable:false};
 const handler=createKitCatalogueBridge({EXCHANGE_READ_TOKEN:readToken,SERVER_CONTROL_TOKEN:token},{fetcher:async()=>Response.json({currency:'dunemarks',listings:[listing]})});
 const response=await handler(new Request('https://cp.dunerealms.com/internal/kits/catalogue',{headers:{Authorization:'Bearer '+readToken}}));
 assert.equal(response.status,200);assert.equal((await response.json()).listings[0].purchaseAvailable,false);
});

test('internal catalogue requires explicit native availability for gated non-personal sales',async()=>{
 const base={listingId:'12345678-1234-4234-9234-123456789012',listingVersion:1,blueprintVersion:1,priceCents:10000,name:'Kit',sellerName:'Seller',quality:'common',completedSales:0,commerceKind:'official_sale'};
 const db={prepare(){return {async first(){return {setting_value:'true'};},async all(){return {results:[]};}};}};
 for(const purchaseAvailable of [undefined,null,'true',0,true]){
  const listing={...base};if(purchaseAvailable!==undefined)listing.purchaseAvailable=purchaseAvailable;
  const handler=createKitCatalogueBridge({EXCHANGE_READ_TOKEN:readToken,SERVER_CONTROL_TOKEN:token},{db,fetcher:async()=>Response.json({currency:'dunemarks',listings:[listing]})});
  const response=await handler(new Request('https://cp.dunerealms.com/internal/kits/catalogue',{headers:{Authorization:'Bearer '+readToken}}));
  assert.equal(response.status,200);assert.equal((await response.json()).listings[0].purchaseAvailable,purchaseAvailable===true);
 }
});
