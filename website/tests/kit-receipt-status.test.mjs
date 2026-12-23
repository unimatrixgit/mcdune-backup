import test from 'node:test';
import assert from 'node:assert/strict';
import {kitReceiptStatus} from '../control-panel/public/kit-receipt-status.mjs';
test('delivery confirmed only by delivered status',()=>{
 assert.equal(kitReceiptStatus({status:'delivered'}).label,'Delivered');
 for(const status of ['claimed','redeemed','queued','pending_delivery']){
  assert.equal(kitReceiptStatus({status}).label,'Delivery pending');
  assert.equal(kitReceiptStatus({status}).canRedeem,false);
 }
});
test('only recognized unclaimed receipts reveal redeem action',()=>{
 for(const status of ['pending','purchased','issued','unclaimed'])assert.equal(kitReceiptStatus({status}).canRedeem,true);
 for(const status of ['delivered','claimed','failed',undefined,''])assert.equal(kitReceiptStatus({status}).canRedeem,false);
});
test('unknown receipt states are never presented as delivered',()=>{
 assert.equal(kitReceiptStatus({status:'unknown'}).label,'Status unavailable');
});
import {groupKitReceipts} from '../control-panel/public/kit-receipt-status.mjs';
test('receipt groups separate purchases from sales and ignore unknown sides',()=>{
 const purchase={side:'buyer'},sale={side:'seller'};
 assert.deepEqual(groupKitReceipts([purchase,sale,{side:'mystery'},null]),{purchases:[purchase],sales:[sale]});
 assert.throws(()=>groupKitReceipts({orders:[]}),/unavailable/);
});
test('receipt UI supports refresh after redemption and only exposes valid private codes',async()=>{
 const {readFileSync}=await import('node:fs');
 const source=readFileSync(new URL('../control-panel/public/kit-market.mjs',import.meta.url),'utf8');
 assert.match(source,/refresh\.onclick=refreshOrders/);
 assert.match(source,/input\.value='';await refreshOrders\(\)/);
 assert.match(source,/title==='Purchases'&&typeof order\.code==='string'/);
 assert.match(source,/owner!==actor\?\.username\|\|serial!==refreshSerial/);
});

import {kitReceiptMetadata} from '../control-panel/public/kit-receipt-status.mjs';
test('receipt metadata shows only validated optional order reference and timestamp',()=>{
 assert.deepEqual(kitReceiptMetadata({orderId:'order_123',createdAt:'2026-11-12T12:00:00Z'}),['Order: order_123','Purchased: 2026-11-12T12:00:00.000Z']);
 assert.deepEqual(kitReceiptMetadata({orderId:'<script>',createdAt:'not-a-date'}),[]);
 assert.deepEqual(kitReceiptMetadata({}),[]);
});
