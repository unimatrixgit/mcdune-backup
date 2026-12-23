import test from 'node:test';
import assert from 'node:assert/strict';
import {createKitCart} from '../control-panel/public/kit-cart.mjs';
const ids=['12345678-1234-4234-9234-123456789012','22345678-1234-4234-9234-123456789012','32345678-1234-4234-9234-123456789012','42345678-1234-4234-9234-123456789012'];
const listing=id=>({listingId:id,listingVersion:1,blueprintVersion:1,priceCents:10000,name:'Stillsuit',purchaseAvailable:true});
function setup(saved){const values=new Map(saved?[['cart',JSON.stringify(saved)]]:[]);let n=0;return {storage:{getItem:k=>values.get(k),setItem:(k,v)=>values.set(k,v)},uuid:()=>ids[n++],key:'cart'};}
test('cart rejects duplicate listings before storing or submitting them',()=>{
 const cart=createKitCart(setup());cart.add(listing(ids[1]));
 assert.throws(()=>cart.add(listing(ids[1])),/already in your cart/);
 assert.equal(cart.snapshot().lines.length,1);
});
test('cart refuses restored duplicate listings with different line IDs',()=>{
 const saved={cartId:ids[0],lines:[{...listing(ids[1]),orderLineId:ids[2]},{...listing(ids[1]),orderLineId:ids[3]}]};
 assert.throws(()=>createKitCart(setup(saved)),/Saved cart is invalid/);
});
test('cart accepts distinct listings and preserves retry identity after an unconfirmed checkout',async()=>{
 const cart=createKitCart(setup());cart.add(listing(ids[1]));cart.add(listing(ids[2]));
 const before=cart.snapshot();
 await assert.rejects(cart.checkout(async()=>({ok:false})),/outcome unconfirmed/);
 assert.deepEqual(cart.snapshot(),before);
});

test('cart reports invalid stored JSON without silently resetting a pending checkout',()=>{
 const storage={getItem:()=>'{bad json',setItem:()=>{throw Error('must not overwrite');}};
 assert.throws(()=>createKitCart({storage,key:'cart',uuid:()=>ids[0]}),/Saved cart is invalid/);
});
test('cart rejects saved totals outside safe integer precision',()=>{
 const saved={cartId:ids[0],lines:[{...listing(ids[1]),orderLineId:ids[2],priceCents:Number.MAX_SAFE_INTEGER},{...listing(ids[3]),orderLineId:ids[0],priceCents:10000}]};
 assert.throws(()=>createKitCart(setup(saved)),/Saved cart is invalid/);
});
test('cart rejects concurrent checkout without losing pending cart',async()=>{
 const cart=createKitCart(setup());cart.add(listing(ids[1]));
 let release;const pending=cart.checkout(()=>new Promise(resolve=>{release=resolve;}));
 await assert.rejects(cart.checkout(async()=>({ok:true})),/already in progress/);
 assert.equal(cart.snapshot().lines.length,1);
 release({ok:false});await assert.rejects(pending,/outcome unconfirmed/);
 assert.equal(cart.snapshot().lines.length,1);
});

test('cart respects staged purchase availability without changing the pending cart',()=>{
 const cart=createKitCart(setup());
 assert.throws(()=>cart.add({...listing(ids[1]),purchaseAvailable:false}),/not available for purchase/);
 assert.equal(cart.snapshot().lines.length,0);
 cart.add({...listing(ids[1]),purchaseAvailable:true});
 assert.equal(cart.snapshot().lines.length,1);
});

test('cart checks current listing availability, versions and price without modifying saved lines',()=>{
 const cart=createKitCart(setup());cart.add(listing(ids[1]));const original=cart.snapshot();
 for(const changed of [{...listing(ids[1]),purchaseAvailable:false},{...listing(ids[1]),listingVersion:2},{...listing(ids[1]),blueprintVersion:2},{...listing(ids[1]),priceCents:12000}]){
  assert.throws(()=>cart.validateCatalogue([changed]),/changed or is unavailable/);
  assert.deepEqual(cart.snapshot(),original);
 }
 assert.throws(()=>cart.validateCatalogue([]),/changed or is unavailable/);
 assert.throws(()=>cart.validateCatalogue(null),/catalogue unavailable/);
 assert.equal(cart.validateCatalogue([listing(ids[1])]),true);
});
test('checkout UI refreshes catalogue and validates saved prices before sending payment',async()=>{
 const {readFileSync}=await import('node:fs');
 const source=readFileSync(new URL('../control-panel/public/kit-market.mjs',import.meta.url),'utf8');
 assert.match(source,/const fresh=await kitApi\('catalogue'\);cart\.validateCatalogue\(fresh\.listings\);return kitApi\('cart\/checkout',payload\)/);
});

test('cart rejects ambiguous duplicate catalogue entries before payment',()=>{
 const cart=createKitCart(setup());cart.add(listing(ids[1]));
 assert.throws(()=>cart.validateCatalogue([listing(ids[1]),listing(ids[1])]),/changed or is unavailable/);
 assert.equal(cart.snapshot().lines.length,1);
});
test('checkout revalidation blocks stale prices without submitting or clearing the cart',async()=>{
 const cart=createKitCart(setup());cart.add(listing(ids[1]));
 const before=cart.snapshot();let sent=0;
 await assert.rejects(cart.checkout(async payload=>{
  cart.validateCatalogue([{...listing(ids[1]),priceCents:12000}]);
  sent++;return {ok:true,cartId:payload.cartId};
 }),/changed or is unavailable/);
 assert.equal(sent,0);assert.deepEqual(cart.snapshot(),before);
});

test('cart refuses generated duplicate order line identifiers before storage mutation',()=>{
 const values=new Map(),storage={getItem:k=>values.get(k),setItem:(k,v)=>values.set(k,v)};
 let n=0;const cart=createKitCart({uuid:()=>[ids[0],ids[2],ids[2]][n++],storage,key:'cart'});
 cart.add(listing(ids[1]));const original=cart.snapshot();
 assert.throws(()=>cart.add(listing(ids[3])),/Refresh this listing/);
 assert.deepEqual(cart.snapshot(),original);
});
test('cart retains confirmed purchase reference if a replacement cart ID is invalid',async()=>{
 const values=new Map(),storage={getItem:k=>values.get(k),setItem:(k,v)=>values.set(k,v)};
 let n=0;const cart=createKitCart({uuid:()=>[ids[0],ids[2],'bad-id'][n++],storage,key:'cart'});
 cart.add(listing(ids[1]));const original=cart.snapshot();
 await assert.rejects(cart.checkout(async payload=>({ok:true,cartId:payload.cartId})),/Checkout confirmed/);
 assert.deepEqual(cart.snapshot(),original);
});

test('cart fails closed when catalogue omits purchase permission',()=>{
 const cart=createKitCart(setup());
 assert.throws(()=>cart.add({...listing(ids[1]),purchaseAvailable:undefined}),/not available for purchase/);
 assert.throws(()=>cart.add({...listing(ids[1]),purchaseAvailable:'true'}),/not available for purchase/);
 cart.add(listing(ids[1]));const saved=cart.snapshot();
 assert.throws(()=>cart.validateCatalogue([{...listing(ids[1]),purchaseAvailable:undefined}]),/changed or is unavailable/);
 assert.deepEqual(cart.snapshot(),saved);
});

test('legacy personal-sale listings remain purchasable when permission flag is absent',()=>{
 const cart=createKitCart(setup());
 const legacy={...listing(ids[1]),commerceKind:'personal_sale'};delete legacy.purchaseAvailable;
 cart.add(legacy);assert.equal(cart.validateCatalogue([legacy]),true);
 assert.throws(()=>cart.validateCatalogue([{...legacy,purchaseAvailable:false}]),/changed or is unavailable/);
});

test('browser kit API handles non-JSON responses without exposing raw parser errors',async()=>{
 const {readFileSync}=await import('node:fs');
 const source=readFileSync(new URL('../control-panel/public/kit-market.mjs',import.meta.url),'utf8');
 const definition=source.match(/export async function kitApi\(path,body\)\{[^\n]+\}/)?.[0];
 assert.ok(definition,'Kit API export must remain available');
 const api=new Function('fetch',definition.replace('export async function kitApi','async function kitApi')+';return kitApi;')(async()=>({ok:false,json:async()=>{throw SyntaxError('unexpected HTML');}}));
 await assert.rejects(api('catalogue'),/unreadable response/);
});
test('browser kit API validates response shapes and uses server error messages',async()=>{
 const {readFileSync}=await import('node:fs');
 const source=readFileSync(new URL('../control-panel/public/kit-market.mjs',import.meta.url),'utf8');
 const definition=source.match(/export async function kitApi\(path,body\)\{[^\n]+\}/)?.[0];
 const makeApi=response=>new Function('fetch',definition.replace('export async function kitApi','async function kitApi')+';return kitApi;')(async()=>response);
 await assert.rejects(makeApi({ok:true,json:async()=>[]})('catalogue'),/invalid response/);
 await assert.rejects(makeApi({ok:false,json:async()=>({message:'No permission'})})('catalogue'),/No permission/);
 assert.deepEqual(await makeApi({ok:true,json:async()=>({listings:[]})})('catalogue'),{listings:[]});
});

test('checkout deep links explain unavailable kits without adding them to a cart',async()=>{
 const {readFileSync}=await import('node:fs');
 const source=readFileSync(new URL('../control-panel/public/kit-market.mjs',import.meta.url),'utf8');
 assert.match(source,/listing\.purchaseAvailable!==true&&\!\(listing\.purchaseAvailable===undefined&&listing\.commerceKind==='personal_sale'\)/);
 assert.match(source,/displayed for browsing but is not yet available to purchase/);
});

test('checkout validates catalogue listings before rendering a cart',async()=>{
 const {readFileSync}=await import('node:fs');
 const source=readFileSync(new URL('../control-panel/public/kit-market.mjs',import.meta.url),'utf8');
 assert.match(source,/if\(!Array\.isArray\(data\?\.listings\)\)throw Error/);
 assert.ok(source.indexOf('if(!Array.isArray(data?.listings))')<source.indexOf("checkoutSection.replaceChildren(el('h2','Kit Checkout'),el('p','Review the current price"));
});
test('checkout deep links reject ambiguous case-variant catalogue IDs',async()=>{
 const {readFileSync}=await import('node:fs');
 const source=readFileSync(new URL('../control-panel/public/kit-market.mjs',import.meta.url),'utf8');
 assert.match(source,/data\.listings\.filter\(r=>r\?\.listingId\?\.toLowerCase\(\)===id\.toLowerCase\(\)\)/);
 assert.match(source,/matches\.length===1\?matches\[0\]:null/);
});

test('cart rejects case-variant duplicate listing IDs and generated line IDs',()=>{
 const cart=createKitCart(setup());cart.add(listing(ids[1]));
 assert.throws(()=>cart.add(listing(ids[1].toUpperCase())),/already in your cart/);
 const storage={getItem:()=>null,setItem:()=>{}};let n=0;
 const other=createKitCart({storage,key:'cart',uuid:()=>[ids[0],ids[2],ids[2].toUpperCase()][n++]});
 other.add(listing(ids[1]));
 assert.throws(()=>other.add(listing(ids[3])),/Refresh this listing/);
});
test('restored cart rejects case-variant duplicate identifiers and line/cart collision',()=>{
 const line=(listingId,orderLineId)=>({...listing(listingId),orderLineId});
 for(const lines of [[line(ids[1],ids[2]),line(ids[1].toUpperCase(),ids[3])],[line(ids[1],ids[2]),line(ids[3],ids[2].toUpperCase())],[line(ids[1],ids[0].toUpperCase())]]){
  assert.throws(()=>createKitCart(setup({cartId:ids[0],lines})),/Saved cart is invalid/);
 }
});
test('cart matches listing IDs case-insensitively when revalidating catalogue',()=>{
 const cart=createKitCart(setup());cart.add(listing(ids[1]));
 assert.equal(cart.validateCatalogue([listing(ids[1].toUpperCase())]),true);
 assert.throws(()=>cart.validateCatalogue([listing(ids[1]),listing(ids[1].toUpperCase())]),/changed or is unavailable/);
});

test('checkout checks saved listing IDs without case sensitivity',async()=>{
 const {readFileSync}=await import('node:fs');
 const source=readFileSync(new URL('../control-panel/public/kit-market.mjs',import.meta.url),'utf8');
 assert.match(source,/cart\.snapshot\(\)\.lines\.some\(l=>l\.listingId\.toLowerCase\(\)===id\.toLowerCase\(\)\)/);
});
test('checkout validates catalogue before replacing the displayed review',async()=>{
 const {readFileSync}=await import('node:fs');
 const source=readFileSync(new URL('../control-panel/public/kit-market.mjs',import.meta.url),'utf8');
 const start=source.indexOf('async function checkout()');
 const check=source.indexOf('if(!Array.isArray(data?.listings))',start);
 const review=source.indexOf("checkoutSection.replaceChildren(el('h2','Kit Checkout'),el('p','Review the current price",start);
 assert.ok(start>=0&&check>start&&review>check);
});

test('cart refuses malformed listing names without saving invalid lines',()=>{
 for(const name of ['',null,123,'Line\nBreak','X'.repeat(65)]){
  const cart=createKitCart(setup());
  assert.throws(()=>cart.add({...listing(ids[1]),name}),/Refresh this listing/);
  assert.equal(cart.snapshot().lines.length,0);
 }
 const cart=createKitCart(setup());cart.add(listing(ids[1]));assert.equal(cart.snapshot().lines.length,1);
});
test('restored cart rejects missing and control-character listing names',()=>{
 for(const name of [undefined,'','Kit\u0000Name','Kit\nName']){
  const line={...listing(ids[1]),orderLineId:ids[2]};if(name===undefined)delete line.name;else line.name=name;
  assert.throws(()=>createKitCart(setup({cartId:ids[0],lines:[line]})),/Saved cart is invalid/);
 }
});

test('cart removal matches canonical UUID identity regardless of case',()=>{
 const cart=createKitCart(setup());cart.add(listing(ids[1]));
 const line=cart.snapshot().lines[0];
 cart.remove(line.orderLineId.toUpperCase());
 assert.equal(cart.snapshot().lines.length,0);
});
test('cart refuses a case-variant duplicate generated order line ID',()=>{
 const original=ids[2].replace('4234','ABCD');
 const storage={getItem:()=>JSON.stringify({cartId:ids[0],lines:[{...listing(ids[1]),orderLineId:original}]}),setItem:()=>{throw Error('must not persist duplicate');}};
 const cart=createKitCart({storage,key:'cart',uuid:()=>original.toLowerCase()});
 assert.throws(()=>cart.add(listing(ids[3])),/Refresh this listing/);
});

test('confirmed checkout refuses a replacement cart ID reused from a paid line',async()=>{
 const saved={cartId:ids[0],lines:[{...listing(ids[1]),orderLineId:ids[2]}]};
 const storage=setup(saved);storage.uuid=()=>ids[2];
 const cart=createKitCart(storage);
 await assert.rejects(cart.checkout(async()=>({ok:true,cartId:ids[0]})),/Checkout confirmed/);
 assert.deepEqual(cart.snapshot(),saved,'Keep the original receipt reference when next ID is unsafe');
});

test('checkout accepts case-normalized native cart ID without losing confirmation',async()=>{
 const values=new Map(),storage={getItem:k=>values.get(k),setItem:(k,v)=>values.set(k,v)};
 const oldId='a2345678-1234-4234-9234-123456789012';
 const lineId='b2345678-1234-4234-9234-123456789012';
 const newId='c2345678-1234-4234-9234-123456789012';
 let n=0;const cart=createKitCart({uuid:()=>[oldId,lineId,newId][n++],storage,key:'cart'});
 cart.add(listing(ids[1]));
 const result=await cart.checkout(async payload=>({ok:true,cartId:payload.cartId.toUpperCase()}));
 assert.equal(result.ok,true);
 assert.deepEqual(cart.snapshot(),{cartId:newId,lines:[]});
});
