import test from 'node:test';
import assert from 'node:assert/strict';
import {createKitMarket} from '../control-panel/kit-market.mjs';

const playerUuid='12345678-1234-4234-9234-123456789012';
const otherUuid='22345678-1234-4234-9234-123456789012';
const origin='https://cp.dunerealms.com';
const token='x'.repeat(64);
test('a direct cart request cannot purchase a retired player-shop kit',async()=>{
 let fetched=false;const db={prepare(sql){return{bind(){return this;},async first(){return sql.includes('site_game_links')?{minecraft_uuid:playerUuid}:sql.includes('shop_type')?{shop_type:'player'}:{setting_value:'true'};}};}};
 const handler=createKitMarket(db,{SERVER_CONTROL_TOKEN:token,CP_ORIGIN:origin},{authenticate:async()=>({id:'account-1'}),access:async()=>({nodes:['web.menu.inventory']}),fetcher:async()=>{fetched=true;return Response.json({});}});
 const response=await handler(new Request(origin+'/api/kits/cart/checkout',{method:'POST',headers:{origin,'content-type':'application/json'},body:JSON.stringify({cartId:'32345678-1234-4234-9234-123456789012',lines:[{listingId:playerUuid,orderLineId:otherUuid,listingVersion:1,blueprintVersion:1,priceCents:10000}]})}));
 assert.equal(response.status,409);assert.equal(fetched,false);assert.match((await response.json()).message,/Player kits/);
});
function gateway(upstream){
 const db={prepare(sql){return {bind(){return {async first(){return {minecraft_uuid:playerUuid};}}}};}};
 let calls=0;
 const handler=createKitMarket(db,{SERVER_CONTROL_TOKEN:token,CP_ORIGIN:origin},{
  authenticate:async()=>({id:'account-1'}),access:async()=>({nodes:['web.menu.inventory']}),
  fetcher:async()=>{calls++;return Response.json(upstream);}
 });
 return {handler,calls:()=>calls};
}
test('kit orders reject a mismatched upstream player UUID',async()=>{
 const {handler}=gateway({playerUuid:otherUuid,orders:[]});
 const response=await handler(new Request(origin+'/api/kits/orders'));
 assert.equal(response.status,503);
 assert.match((await response.json()).message,/temporarily unavailable/);
});
test('kit orders accept the linked player UUID',async()=>{
 const {handler}=gateway({playerUuid,orders:[]});
 const response=await handler(new Request(origin+'/api/kits/orders'));
 assert.equal(response.status,200);
 assert.equal((await response.json()).playerUuid,playerUuid);
});
test('kit redemption rejects mismatched upstream player identity',async()=>{
 const {handler}=gateway({playerUuid:otherUuid,receipt:'test'});
 const response=await handler(new Request(origin+'/api/kits/redeem',{
  method:'POST',headers:{Origin:origin,'Content-Type':'application/json'},
  body:JSON.stringify({code:'DRK-'+'A'.repeat(32)})
 }));
 assert.equal(response.status,503);
});
test('kit catalogue rejects malformed upstream payloads',async()=>{
 for(const payload of [null,[],42]){
  const {handler}=gateway(payload);
  assert.equal((await handler(new Request(origin+'/api/kits/catalogue'))).status,503);
 }
});
test('kit orders reject malformed upstream payloads',async()=>{
 for(const payload of [null,[],true]){
  const {handler}=gateway(payload);
  assert.equal((await handler(new Request(origin+'/api/kits/orders'))).status,503);
 }
});

test('kit gateway disables upstream redirects to protect its bearer token',async()=>{
 let options;
 const db={prepare(){return {bind(){return {async first(){return {minecraft_uuid:playerUuid};}}}};}};
 const handler=createKitMarket(db,{SERVER_CONTROL_TOKEN:token,CP_ORIGIN:origin},{
  authenticate:async()=>({id:'account-1'}),access:async()=>({nodes:['web.menu.inventory']}),
  fetcher:async(_url,init)=>{options=init;return Response.json({playerUuid,orders:[]});}
 });
 assert.equal((await handler(new Request(origin+'/api/kits/orders'))).status,200);
 assert.equal(options.redirect,'error');
 assert.equal(options.cache,'no-store');
 assert.equal(options.headers.Authorization,'Bearer '+token);
});

test('kit gateway rejects non-JSON upstream success responses',async()=>{
 const db={prepare(){return {bind(){return {async first(){return {minecraft_uuid:playerUuid};}}}};}};
 const handler=createKitMarket(db,{SERVER_CONTROL_TOKEN:token,CP_ORIGIN:origin},{
  authenticate:async()=>({id:'account-1'}),access:async()=>({nodes:['web.menu.inventory']}),
  fetcher:async()=>new Response('<html>unexpected</html>',{status:200,headers:{'Content-Type':'text/html'}})
 });
 const response=await handler(new Request(origin+'/api/kits/orders'));
 assert.equal(response.status,503);
 assert.match((await response.json()).message,/temporarily unavailable/);
});

test('kit gateway fails closed for missing or malformed permission sets',async()=>{
 for(const permissionSet of [null,{}, {nodes:null},{nodes:'web.menu.inventory'}, {nodes:[]}]){
  let dbReads=0,upstreamCalls=0;
  const db={prepare(){dbReads++;throw Error('database must not be read');}};
  const handler=createKitMarket(db,{SERVER_CONTROL_TOKEN:token,CP_ORIGIN:origin},{
   authenticate:async()=>({id:'account-1'}),access:async()=>permissionSet,
   fetcher:async()=>{upstreamCalls++;return Response.json({listings:[],currency:'dunemarks'});}
  });
  const response=await handler(new Request(origin+'/api/kits/catalogue'));
  assert.equal(response.status,403);
  assert.equal(dbReads,0);assert.equal(upstreamCalls,0);
 }
});

test('kit gateway rejects oversized or malformed response length headers',async()=>{
 for(const length of ['1048577','invalid','-1']){
  const db={prepare(){return {bind(){return {async first(){return {minecraft_uuid:playerUuid};}}}};}};
  const handler=createKitMarket(db,{SERVER_CONTROL_TOKEN:token,CP_ORIGIN:origin},{
   authenticate:async()=>({id:'account-1'}),access:async()=>({nodes:['web.menu.inventory']}),
   fetcher:async()=>new Response(JSON.stringify({playerUuid,orders:[]}),{headers:{'Content-Type':'application/json','Content-Length':length}})
  });
  assert.equal((await handler(new Request(origin+'/api/kits/orders'))).status,503);
 }
});

test('kit gateway rejects oversized bodies without a content-length header',async()=>{
 const db={prepare(){return {bind(){return {async first(){return {minecraft_uuid:playerUuid};}}}};}};
 const handler=createKitMarket(db,{SERVER_CONTROL_TOKEN:token,CP_ORIGIN:origin},{
  authenticate:async()=>({id:'account-1'}),access:async()=>({nodes:['web.menu.inventory']}),
  fetcher:async()=>new Response(JSON.stringify({playerUuid,orders:[],padding:'x'.repeat(1048576)}),{headers:{'Content-Type':'application/json'}})
 });
 assert.equal((await handler(new Request(origin+'/api/kits/orders'))).status,503);
});

test('kit gateway denies malformed account identity before permission or database access',async()=>{
 for(const account of [null,{}, {id:null},{id:0},{id:'  '}]){
  let accesses=0,reads=0;
  const handler=createKitMarket({prepare(){reads++;throw Error('unexpected DB read');}},{SERVER_CONTROL_TOKEN:token},{
   authenticate:async()=>account,access:async()=>{accesses++;return {nodes:['web.menu.inventory']};}
  });
  const response=await handler(new Request(origin+'/api/kits/catalogue'));
  assert.equal(response.status,401);assert.equal(accesses,0);assert.equal(reads,0);
 }
});

test('kit checkout rejects duplicate listings and duplicate order line IDs before pricing queries',async()=>{
 const id1='12345678-1234-4234-9234-123456789012';
 const id2='22345678-1234-4234-9234-123456789012';
 const id3='32345678-1234-4234-9234-123456789012';
 const line=(listingId,orderLineId)=>({listingId,orderLineId,listingVersion:1,blueprintVersion:1,priceCents:10000});
 for(const lines of [[line(id1,id2),line(id1,id3)],[line(id1,id2),line(id3,id2)]]){
  let pricingQueries=0,nativeCalls=0;
  const db={prepare(sql){if(!sql.includes('site_game_links'))pricingQueries++;return {bind(){return {async first(){return {minecraft_uuid:playerUuid};}}}};}};
  const handler=createKitMarket(db,{SERVER_CONTROL_TOKEN:token,CP_ORIGIN:origin},{
   authenticate:async()=>({id:'account-1'}),access:async()=>({nodes:['web.menu.inventory']}),
   fetcher:async()=>{nativeCalls++;return Response.json({playerUuid});}
  });
  const response=await handler(new Request(origin+'/api/kits/cart/checkout',{method:'POST',headers:{Origin:origin,'Content-Type':'application/json'},body:JSON.stringify({cartId:id3,lines})}));
  assert.equal(response.status,400);assert.equal(pricingQueries,0);assert.equal(nativeCalls,0);
 }
});

test('kit write endpoints require JSON media type before contacting native service',async()=>{
 for(const path of ['/api/kits/redeem','/api/kits/arc/claim','/api/kits/cart/checkout']){
  for(const contentType of [null,'text/plain','application/x-www-form-urlencoded']){
   let calls=0;
   const db={prepare(){return {bind(){return {async first(){return {minecraft_uuid:playerUuid};}}}};}};
   const handler=createKitMarket(db,{SERVER_CONTROL_TOKEN:token,CP_ORIGIN:origin},{
    authenticate:async()=>({id:'account-1'}),access:async()=>({nodes:['web.menu.inventory']}),
    fetcher:async()=>{calls++;return Response.json({playerUuid});}
   });
   const headers={Origin:origin};if(contentType)headers['Content-Type']=contentType;
   const response=await handler(new Request(origin+path,{method:'POST',headers,body:'{}'}));
   assert.equal(response.status,415);assert.equal(calls,0);
  }
 }
});

test('kit checkout rejects unsafe aggregate prices and cart ID reuse before native calls',async()=>{
 const cartId='32345678-1234-4234-9234-123456789012';
 const line=(listingId,orderLineId,priceCents)=>({listingId,orderLineId,listingVersion:1,blueprintVersion:1,priceCents});
 const invalid=[
  [line('12345678-1234-4234-9234-123456789012',cartId,10000)],
  [line('12345678-1234-4234-9234-123456789012','22345678-1234-4234-9234-123456789012',Number.MAX_SAFE_INTEGER),line('42345678-1234-4234-9234-123456789012','52345678-1234-4234-9234-123456789012',10000)]
 ];
 for(const lines of invalid){
  let calls=0;
  const db={prepare(sql){if(!sql.includes('site_game_links'))throw Error('Unexpected pricing lookup');return {bind(){return {async first(){return {minecraft_uuid:playerUuid};}}}};}};
  const handler=createKitMarket(db,{SERVER_CONTROL_TOKEN:token,CP_ORIGIN:origin},{
   authenticate:async()=>({id:'account-1'}),access:async()=>({nodes:['web.menu.inventory']}),
   fetcher:async()=>{calls++;return Response.json({playerUuid});}
  });
  const response=await handler(new Request(origin+'/api/kits/cart/checkout',{method:'POST',headers:{Origin:origin,'Content-Type':'application/json'},body:JSON.stringify({cartId,lines})}));
  assert.equal(response.status,400);assert.equal(calls,0);
 }
});

test('kit gateway rejects unsupported routes and methods before authentication or database access',async()=>{
 for(const [method,path] of [['GET','/api/kits/redeem'],['POST','/api/kits/catalogue'],['DELETE','/api/kits/orders'],['GET','/api/kits/unknown']]){
  let auth=0,reads=0,upstream=0;
  const handler=createKitMarket({prepare(){reads++;throw Error('Unexpected DB read');}},{SERVER_CONTROL_TOKEN:token},{
   authenticate:async()=>{auth++;return {id:'account-1'};},
   access:async()=>({nodes:['web.menu.inventory']}),
   fetcher:async()=>{upstream++;return Response.json({});}
  });
  const response=await handler(new Request(origin+path,{method}));
  assert.equal(response.status,405);assert.equal(auth,0);assert.equal(reads,0);assert.equal(upstream,0);
 }
});
test('authenticated kit catalogue never queries private player links',async()=>{
 let reads=0,calls=0;
 const db={prepare(){reads++;throw Error('No player link required for catalogue');}};
 const handler=createKitMarket(db,{SERVER_CONTROL_TOKEN:token,CP_ORIGIN:origin},{
  authenticate:async()=>({id:'account-1'}),access:async()=>({nodes:['web.menu.inventory']}),
  fetcher:async()=>{calls++;return Response.json({currency:'dunemarks',listings:[]});}
 });
 const response=await handler(new Request(origin+'/api/kits/catalogue'));
 assert.equal(response.status,200);assert.equal(reads,0);assert.equal(calls,1);
});
test('kit writes reject invalid origin and content type before querying linked identities',async()=>{
 for(const path of ['/api/kits/redeem','/api/kits/arc/claim','/api/kits/cart/checkout']){
  for(const headers of [{Origin:'https://untrusted.example','Content-Type':'application/json'},{Origin:origin,'Content-Type':'text/plain'}]){
   let reads=0,calls=0;
   const handler=createKitMarket({prepare(){reads++;throw Error('Unexpected DB access');}},{SERVER_CONTROL_TOKEN:token,CP_ORIGIN:origin},{
    authenticate:async()=>({id:'account-1'}),access:async()=>({nodes:['web.menu.inventory']}),
    fetcher:async()=>{calls++;return Response.json({});}
   });
   const response=await handler(new Request(origin+path,{method:'POST',headers,body:'{}'}));
   assert.equal(response.status,headers.Origin===origin?415:403);
   assert.equal(reads,0);assert.equal(calls,0);
  }
 }
});
test('kit orders and quest arc still require linked player UUID',async()=>{
 for(const path of ['/api/kits/orders','/api/kits/arc']){
  let calls=0;
  const db={prepare(){return {bind(){return {async first(){return null;}}}};}};
  const handler=createKitMarket(db,{SERVER_CONTROL_TOKEN:token},{
   authenticate:async()=>({id:'account-1'}),access:async()=>({nodes:['web.menu.inventory']}),
   fetcher:async()=>{calls++;return Response.json({});}
  });
  assert.equal((await handler(new Request(origin+path))).status,409);assert.equal(calls,0);
 }
});

test('kit order gateway rejects malformed and excessive native receipts',async()=>{
 const base={side:'buyer',status:'pending',name:'Stillsuit',grossDunemarks:100};
 for(const orders of [null,{},Array.from({length:501},()=>base),[null],[{...base,side:'unknown'}],[{...base,status:12}],[{...base,name:null}],[{...base,grossDunemarks:-1}],[{...base,code:'bad'}]]){
  const {handler}=gateway({playerUuid,orders});
  assert.equal((await handler(new Request(origin+'/api/kits/orders'))).status,503);
 }
});
test('kit order gateway preserves valid native receipts for the linked player',async()=>{
 const order={side:'buyer',status:'pending',name:'Stillsuit',grossDunemarks:100,code:'DRK-'+ 'A'.repeat(32)};
 const {handler}=gateway({playerUuid,orders:[order]});
 const response=await handler(new Request(origin+'/api/kits/orders'));
 assert.equal(response.status,200);assert.deepEqual((await response.json()).orders,[order]);
});

test('kit order gateway never exposes redemption codes on seller or fulfilled receipts',async()=>{
 const code='DRK-'+'A'.repeat(32);
 const orders=[{side:'seller',status:'pending',name:'Kit',grossDunemarks:10,code},{side:'buyer',status:'delivered',name:'Kit',grossDunemarks:10,code},{side:'buyer',status:'pending',name:'Kit',grossDunemarks:10,code}];
 const {handler}=gateway({playerUuid,orders});
 const response=await handler(new Request(origin+'/api/kits/orders'));
 assert.equal(response.status,200);
 const result=(await response.json()).orders;
 assert.equal(result[0].code,undefined);assert.equal(result[1].code,undefined);assert.equal(result[2].code,code);
});
test('kit order gateway validates optional order reference and timestamp',async()=>{
 const base={side:'buyer',status:'pending',name:'Kit',grossDunemarks:10};
 for(const extra of [{orderId:'<script>'},{createdAt:'yesterday'},{createdAt:'2026-11-12T25:00:00Z'}]){
  const {handler}=gateway({playerUuid,orders:[{...base,...extra}]});
  assert.equal((await handler(new Request(origin+'/api/kits/orders'))).status,503);
 }
 const {handler}=gateway({playerUuid,orders:[{...base,orderId:'order_123',createdAt:'2026-11-12T12:00:00Z'}]});
 assert.equal((await handler(new Request(origin+'/api/kits/orders'))).status,200);
});

test('kit catalogue rejects oversized or non-object listing collections',async()=>{
 for(const listings of [Array(501).fill({}),[null],[false],[[]],[3]]){
  const {handler}=gateway({currency:'dunemarks',listings});
  const response=await handler(new Request(origin+'/api/kits/catalogue'));
  assert.equal(response.status,503);
  assert.match((await response.json()).message,/temporarily unavailable/);
 }
 const {handler}=gateway({currency:'dunemarks',listings:[{}]});
 assert.equal((await handler(new Request(origin+'/api/kits/catalogue'))).status,200);
});

test('quest arc rejects malformed chapter records from native API',async()=>{
 const valid={index:0,title:'First Chapter',unlocked:true,claimed:false};
 for(const chapters of [null,{},Array(6).fill(valid),[null],[{...valid,index:5}],[{...valid,title:3}],[{...valid,unlocked:'true'}],[{...valid,claimed:0}]]){
  const {handler}=gateway({playerUuid,chapters});
  const response=await handler(new Request(origin+'/api/kits/arc'));
  assert.equal(response.status,503);
 }
 const {handler}=gateway({playerUuid,chapters:[valid]});
 assert.equal((await handler(new Request(origin+'/api/kits/arc'))).status,200);
});

test('quest arc rejects duplicate chapter indexes even when individual chapters are valid',async()=>{
 const chapter={index:0,title:'First Chapter',unlocked:true,claimed:false};
 const {handler}=gateway({playerUuid,chapters:[chapter,{...chapter,title:'Duplicated'}]});
 const response=await handler(new Request(origin+'/api/kits/arc'));
 assert.equal(response.status,503);
 assert.match((await response.json()).message,/temporarily unavailable/);
});

test('kit checkout rejects mismatched buyer UUID in native success response',async()=>{
 const cartId='32345678-1234-4234-9234-123456789012';
 const listingId='42345678-1234-4234-9234-123456789012';
 const orderLineId='52345678-1234-4234-9234-123456789012';
 const db={prepare(sql){const statement={async first(){return sql.includes('website_settings')?{setting_value:'true'}:{minecraft_uuid:playerUuid,commerce_kind:'personal_sale'};},bind(){return statement;}};return statement;}};
 const handler=createKitMarket(db,{SERVER_CONTROL_TOKEN:token,CP_ORIGIN:origin},{
  authenticate:async()=>({id:'account-1'}),access:async()=>({nodes:['web.menu.inventory']}),
  fetcher:async()=>Response.json({buyerUuid:otherUuid,ok:true})
 });
 const response=await handler(new Request(origin+'/api/kits/cart/checkout',{method:'POST',headers:{Origin:origin,'Content-Type':'application/json'},body:JSON.stringify({cartId,lines:[{listingId,orderLineId,listingVersion:1,blueprintVersion:1,priceCents:100}]})}));
 assert.equal(response.status,503);
 assert.match((await response.json()).message,/temporarily unavailable/);
});

test('kit redemption and chapter claims reject mismatched native UUID responses',async()=>{
 const db={prepare(){const statement={async first(){return {minecraft_uuid:playerUuid};},bind(){return statement;}};return statement;}};
 for(const [path,body] of [['/api/kits/redeem',{code:'DRK-'+'A'.repeat(32)}],['/api/kits/arc/claim',{index:0}]]){
  const handler=createKitMarket(db,{SERVER_CONTROL_TOKEN:token,CP_ORIGIN:origin},{
   authenticate:async()=>({id:'account-1'}),access:async()=>({nodes:['web.menu.inventory']}),
   fetcher:async()=>Response.json({uuid:otherUuid,ok:true})
  });
  const response=await handler(new Request(origin+path,{method:'POST',headers:{Origin:origin,'Content-Type':'application/json'},body:JSON.stringify(body)}));
  assert.equal(response.status,503,path);
  assert.match((await response.json()).message,/temporarily unavailable/);
 }
});

test('kit redemption accepts only known native delivery states',async()=>{
 const request=()=>new Request(origin+'/api/kits/redeem',{method:'POST',headers:{Origin:origin,'Content-Type':'application/json'},body:JSON.stringify({code:'DRK-'+'A'.repeat(32)})});
 for(const status of [undefined,null,'',false,'fulfilled','not-delivered']){
  const {handler}=gateway({uuid:playerUuid,status});
  const response=await handler(request());
  assert.equal(response.status,503);
 }
 for(const status of ['queued','pending','delivered']){
  const {handler}=gateway({uuid:playerUuid,status});
  assert.equal((await handler(request())).status,200);
 }
});

test('quest claim requires explicit pending funding state from native API',async()=>{
 const request=()=>new Request(origin+'/api/kits/arc/claim',{method:'POST',headers:{Origin:origin,'Content-Type':'application/json'},body:JSON.stringify({index:0})});
 for(const pending of [undefined,null,0,'false']){
  const {handler}=gateway({uuid:playerUuid,pending});
  assert.equal((await handler(request())).status,503);
 }
 for(const pending of [true,false]){
  const {handler}=gateway({uuid:playerUuid,pending});
  assert.equal((await handler(request())).status,200);
 }
});

test('kit receipts reject fractional or unsafe native currency amounts',async()=>{
 const base={side:'buyer',status:'pending',name:'Stillsuit',grossDunemarks:100};
 for(const grossDunemarks of [0.5,100.25,Number.MAX_SAFE_INTEGER+1,'100',null]){
  const {handler}=gateway({playerUuid,orders:[{...base,grossDunemarks}]});
  assert.equal((await handler(new Request(origin+'/api/kits/orders'))).status,503);
 }
 for(const grossDunemarks of [0,100,Number.MAX_SAFE_INTEGER]){
  const {handler}=gateway({playerUuid,orders:[{...base,grossDunemarks}]});
  assert.equal((await handler(new Request(origin+'/api/kits/orders'))).status,200);
 }
});

test('checkout rejects case-variant duplicate UUIDs and cart-line reuse',async()=>{
 const cartId='32345678-1234-4234-9234-123456789012';
 const listingId='a2345678-1234-4234-9234-123456789012';
 const orderLineId='b2345678-1234-4234-9234-123456789012';
 const otherId='c2345678-1234-4234-9234-123456789012';
 const line=(listing,order)=>({listingId:listing,orderLineId:order,listingVersion:1,blueprintVersion:1,priceCents:100});
 for(const lines of [
  [line(listingId,orderLineId),line(listingId.toUpperCase(),otherId)],
  [line(listingId,orderLineId),line(otherId,orderLineId.toUpperCase())],
  [line(listingId,cartId.toUpperCase())]
 ]){
  let upstream=0;
  const db={prepare(sql){const statement={async first(){return {minecraft_uuid:playerUuid};},bind(){return statement;}};return statement;}};
  const handler=createKitMarket(db,{SERVER_CONTROL_TOKEN:token,CP_ORIGIN:origin},{
   authenticate:async()=>({id:'account-1'}),access:async()=>({nodes:['web.menu.inventory']}),
   fetcher:async()=>{upstream++;return Response.json({buyerUuid:playerUuid});}
  });
  const response=await handler(new Request(origin+'/api/kits/cart/checkout',{method:'POST',headers:{Origin:origin,'Content-Type':'application/json'},body:JSON.stringify({cartId,lines})}));
  assert.equal(response.status,400);assert.equal(upstream,0);
 }
});
