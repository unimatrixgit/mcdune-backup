import test from 'node:test';import assert from 'node:assert/strict';import {auditShareClass} from '../node/share-ledger.mjs';
const id='11111111-1111-1111-1111-111111111111';
function fixture({issued='10',authorized='100',positions=[{account_id:'a',quantity:'6'},{account_id:'b',quantity:'4'}],events=[{action:'issue',quantity:'10'}]}={}){return {prepare(sql){return {bind(){return {async first(){return {id,issued_shares:issued,authorized_shares:authorized};},async all(){return {results:sql.includes('positions')?positions:events};}};}};}};}
test('balanced shares reconcile without modifying data',async()=>{const r=await auditShareClass(fixture(),id);assert.equal(r.ok,true);assert.equal(r.held,'10');assert.equal(r.eventTotal,'10');});
test('position mismatch is detected',async()=>{const r=await auditShareClass(fixture({positions:[{quantity:'9'}]}),id);assert.equal(r.ok,false);assert.ok(r.problems.some(p=>p.includes('Positions')));});
test('event mismatch is detected',async()=>{const r=await auditShareClass(fixture({events:[{action:'issue',quantity:'8'}]}),id);assert.equal(r.ok,false);assert.ok(r.problems.some(p=>p.includes('events')));});
test('oversupply and negative positions are detected',async()=>{const r=await auditShareClass(fixture({authorized:'5',positions:[{quantity:'-1'}]}),id);assert.equal(r.ok,false);assert.ok(r.problems.length>=2);});
test('invalid identifier fails before querying',async()=>{await assert.rejects(auditShareClass({},'not-a-uuid'),/Invalid/);});
