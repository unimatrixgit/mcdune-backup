
import test from 'node:test';import assert from 'node:assert/strict';import {createExchangePurchase} from '../control-panel/exchange-purchase.mjs';import {randomUUID} from 'node:crypto';
test('web purchase requires exact same-origin authenticated intent and never accepts a supplied player UUID',async()=>{
 let calls=0,seen;const handler=createExchangePurchase({}, {async purchaseFor(user,input){calls++;seen=input;return{id:input.requestId,state:'relisted'};}},{identify:async()=>({id:'signed-in-user'})});
 const input={action:'buy_resell',requestId:randomUUID(),listingId:'1',amount:1,priceMinor:100,resalePriceMinor:200,confirmed:true};
 const call=(value,origin='https://cp.dunerealms.com')=>handler(new Request('https://cp.dunerealms.com/api/exchange/purchase',{method:'POST',headers:{origin,'content-type':'application/json'},body:JSON.stringify(value)}));
 assert.equal((await call(input,'https://evil.example')).status,403);assert.equal((await call({...input,uuid:randomUUID()})).status,400);assert.equal((await call({...input,resalePriceMinor:100})).status,400);assert.equal((await call({...input,confirmed:false})).status,400);assert.equal(calls,0);assert.equal((await call(input)).status,200);assert.deepEqual(seen,input);assert.equal(calls,1);
});
