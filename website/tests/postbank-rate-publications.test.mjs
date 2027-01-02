import {test} from 'node:test';import assert from 'node:assert/strict';import {BankFixture} from './postbank-fixture.mjs';
import {PostbankRatePublications,ensureRatesPublication} from '../node/postbank-rate-publications.mjs';import {queueRatesPublication} from '../node/postbank-financial-policy.mjs';
import {createPostbankApi} from '../node/postbank-api.mjs';
const actor='00000000-0000-4000-8000-000000000001',request=path=>new Request('https://cp.dunerealms.com/api/bank/public/'+path);
test('the tariff register is anonymous and does not invoke account authentication',async()=>{
 const db=new BankFixture();try{await ensureRatesPublication(db,actor,100);let calls=0;const api=createPostbankApi({},db,{}, {authenticate:async()=>{calls++;return null;}});const response=await api(request('rates'));assert.equal(response.status,200);assert.equal(calls,0);assert.equal(response.headers.get('Access-Control-Allow-Origin'),'*');}finally{db.close();}
});
test('public register publishes immutable versioned PDFs without private payroll wages',async()=>{
 const db=new BankFixture();try{
  const id=await ensureRatesPublication(db,actor,100),publisher=new PostbankRatePublications(db,{clock:()=>200,renderer:async()=>Buffer.from('%PDF-test')});
  assert.equal(await ensureRatesPublication(db,actor,101),id);
  const before=await publisher.publicResponse(request('rates')),data=await before.json();assert.equal(data.pdfReady,false);assert(!JSON.stringify(data).includes('netMinor'));assert.equal(before.headers.get('Access-Control-Allow-Origin'),'*');
  assert.equal((await publisher.publicResponse(request('rates.pdf?version='+id))).status,503);
  assert.equal((await publisher.process()).generated,1);
  const pdf=await publisher.publicResponse(request('rates.pdf?version='+id));assert.equal(pdf.headers.get('Content-Type'),'application/pdf');assert.equal(await pdf.text(),'%PDF-test');
  const next=await db.transaction(tx=>queueRatesPublication(tx,actor,100));assert.notEqual(next,id);
  const latest=await (await publisher.publicResponse(request('rates'))).json();assert.equal(latest.version,next);assert.equal(latest.pdfReady,false);assert(latest.publishedAt>data.publishedAt);
  assert.equal((await publisher.publicResponse(request('rates.pdf'))).status,503);
  assert.equal((await publisher.publicResponse(request('rates.pdf?version='+id))).status,200);
 }finally{db.close();}
});
test('worker leases prevent concurrent duplicate rendering and failures remain retryable',async()=>{
 const db=new BankFixture();try{
  await ensureRatesPublication(db,actor,100);let broken=true,calls=0;
  const publisher=new PostbankRatePublications(db,{clock:()=>200,renderer:async()=>{calls++;if(broken)throw Error('Renderer private error');return Buffer.from('%PDF-test');}});
  const first=await Promise.all([publisher.process(),publisher.process()]);assert.equal(calls,1);assert.equal(first.reduce((n,r)=>n+r.failed,0),1);
  assert.equal((await publisher.process()).generated,0);broken=false;publisher.clock=()=>400000;assert.equal((await publisher.process()).generated,1);
  assert.equal((await publisher.publicResponse(request('rates?accountId=1'))).status,400);
 }finally{db.close();}
});
