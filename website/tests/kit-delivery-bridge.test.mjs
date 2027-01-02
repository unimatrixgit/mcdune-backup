import test from 'node:test';
import assert from 'node:assert/strict';
import {syncKitDeliveries,validateQueuedKit} from '../node/kit-delivery-bridge.mjs';
import {defaultKitEquipment} from '../control-panel/public/kit-design-model.mjs';

const receipt=()=>({id:'11111111-1111-4111-8111-111111111111',buyer_uuid:'22222222-2222-4222-8222-222222222222',quantity:1,gross_cents:10000,completed_at:1000,redeem_requested_at:2000,delivered_at:null,snapshot_json:JSON.stringify({name:'Desert Sentinel',quality:'uncommon',commerceKind:'personal_sale',equipment:defaultKitEquipment()})});
function fixture(){const row=receipt(),outbox=new Map();let acknowledgements=0;const mysql={async execute(sql,values){if(sql.startsWith('SELECT'))return [[...(row.delivered_at===null?[row]:[])]];assert(sql.startsWith('UPDATE dune_kit_sales SET delivered_at='));assert.equal(values[1],row.id);assert.equal(values[2],row.buyer_uuid);assert.equal(values[3],validateQueuedKit({...row,delivered_at:null}).hash);if(row.delivered_at!==null)return [{affectedRows:0}];row.delivered_at=values[0];acknowledgements++;return [{affectedRows:1}];}},postgres={async query(sql,values){if(sql.startsWith('INSERT')){if(outbox.has(values[0]))return {rowCount:0};outbox.set(values[0],{buyer_uuid:values[1],snapshot_hash:values[3],snapshot_json:values[2],delivered_at:null});return {rowCount:1};}return {rows:[outbox.get(values[0])].filter(Boolean)};}};return {row,outbox,mysql,postgres,acks:()=>acknowledgements};}

test('queued claims remain unfulfilled until the atomic game inventory commit is acknowledged',async()=>{
 const f=fixture();assert.deepEqual(await syncKitDeliveries(f.mysql,f.postgres),{queued:1,acknowledged:0,retained:0});
 assert.equal(f.row.delivered_at,null);assert.equal(f.acks(),0);
 assert.deepEqual(await syncKitDeliveries(f.mysql,f.postgres),{queued:0,acknowledged:0,retained:0});assert.equal(f.outbox.size,1);
 f.outbox.get(f.row.id).delivered_at=3000;
 assert.deepEqual(await syncKitDeliveries(f.mysql,f.postgres),{queued:0,acknowledged:1,retained:0});assert.equal(f.acks(),1);
 await syncKitDeliveries(f.mysql,f.postgres);assert.equal(f.acks(),1);
});

test('a conflicting buyer or immutable snapshot cannot acknowledge another claim',async()=>{
 const f=fixture();await syncKitDeliveries(f.mysql,f.postgres);const queued=f.outbox.get(f.row.id);queued.buyer_uuid='33333333-3333-4333-8333-333333333333';queued.delivered_at=3000;
 assert.deepEqual(await syncKitDeliveries(f.mysql,f.postgres),{queued:0,acknowledged:0,retained:1});assert.equal(f.acks(),0);
 queued.buyer_uuid=f.row.buyer_uuid;queued.snapshot_hash='0'.repeat(64);
 assert.equal((await syncKitDeliveries(f.mysql,f.postgres)).retained,1);assert.equal(f.acks(),0);
});

test('unpaid, unrequested and invalid item metadata never enter the delivery outbox',async()=>{
 for(const change of [r=>r.gross_cents=0,r=>r.redeem_requested_at=null,r=>r.quantity=2,r=>r.buyer_uuid='invalid',r=>r.snapshot_json='{"name":"bad","quality":"legendary","equipment":{}}']){const f=fixture();change(f.row);assert.throws(()=>validateQueuedKit(f.row));assert.equal((await syncKitDeliveries(f.mysql,f.postgres)).retained,1);assert.equal(f.outbox.size,0);assert.equal(f.acks(),0);}
});
