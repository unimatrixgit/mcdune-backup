import test from 'node:test';
import assert from 'node:assert/strict';
import {pageContextFor} from '../scripts/portal-navigation.mjs';
import {createPanel} from '../control-panel/server.mjs';
import {LocalD1} from './d1-adapter.mjs';
test('Company CP welcome context identifies its own host and original emblem',()=>{
 for(const page of ['/','#company/overview','#company/claims'])assert.deepEqual(pageContextFor('https://corp.dunerealms.com/'+page.replace(/^\//,'')),{label:'Company CP',icon:'clans/vaerkring-v1.png'});
 assert.equal(pageContextFor('https://www.dunerealms.com/').label,'Home');
 assert.notEqual(pageContextFor('https://corp.dunerealms.com.example.invalid/').label,'Company CP');
});
test('the shared greeting permits only the exact registered Company CP origin',async()=>{
 const db=new LocalD1(),app=createPanel(db);try{
  const response=await app(new Request('https://cp.dunerealms.com/api/welcome',{headers:{Origin:'https://corp.dunerealms.com'}}));assert.equal(response.status,200);assert.equal(response.headers.get('Access-Control-Allow-Origin'),'https://corp.dunerealms.com');assert.equal(response.headers.get('Access-Control-Allow-Credentials'),'true');assert.equal(response.headers.get('Cache-Control'),'no-store');assert.deepEqual(await response.json(),{username:null,staffAccess:false});
  for(const origin of ['https://corp.dunerealms.com.example.invalid','http://corp.dunerealms.com','https://other.invalid'])assert.equal((await app(new Request('https://cp.dunerealms.com/api/welcome',{headers:{Origin:origin}}))).status,403);
 }finally{db.close();}
});
