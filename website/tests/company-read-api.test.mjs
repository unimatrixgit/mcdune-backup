import test from 'node:test';
import assert from 'node:assert/strict';
import {createCompanyAdmin} from '../node/company-admin.mjs';
const origin='https://cp.dunerealms.com';
const request=(query='view=registry')=>new Request(origin+'/api/companies/manage?'+query);
function setup({user={id:'staff'},nodes=['web.accounts.assign'],rows=[],fail=false}={}){
 const queries=[];
 const db={prepare(sql){queries.push({sql});return {bind(...params){queries.at(-1).params=params;return {all:async()=>{if(fail)throw Error('private database details');return {results:rows};}};}};}};
 return {queries,handle:createCompanyAdmin(db,origin,{authenticate:async()=>user,authorize:async()=>({nodes})})};
}
test('registry requires identity and permission before querying',async()=>{
 for(const [options,status] of [[{user:null},401],[{nodes:[]},403]]){const x=setup(options);assert.equal((await x.handle(request())).status,status);assert.equal(x.queries.length,0);}
});
test('registry returns bounded stable pages including pending records and access metadata',async()=>{
 const rows=Array.from({length:51},(_,i)=>({id:String(i),name:'Company '+i,status:'pending'})),x=setup({rows});
 const response=await x.handle(request('view=registry&page=2')),data=await response.json();
 assert.equal(response.status,200);assert.equal(response.headers.get('cache-control'),'no-store');assert.equal(data.companies.length,50);assert.equal(data.page,2);assert.equal(data.hasMore,true);assert.deepEqual(data.access,{node:'web.accounts.assign',allowed:true});assert.equal(data.companyRolesAvailable,false);
 assert.match(x.queries[0].sql,/LEFT JOIN site_accounts/);assert.match(x.queries[0].sql,/ORDER BY c.name,c.id LIMIT \? OFFSET \?/);assert.doesNotMatch(x.queries[0].sql,/\b(INSERT|UPDATE|DELETE|password|email)\b/i);assert.deepEqual(x.queries[0].params,[51,50]);
});
test('empty final page is explicit',async()=>{const x=setup();const data=await (await x.handle(request())).json();assert.deepEqual(data.companies,[]);assert.equal(data.hasMore,false);});
test('invalid pages and views fail without SQL',async()=>{for(const query of ['view=registry&page=0','view=registry&page=-1','view=registry&page=1.5','view=registry&page=1000000','view=registry&page=1%20OR%201','view=unknown']){const x=setup();assert.equal((await x.handle(request(query))).status,400);assert.equal(x.queries.length,0);}});
test('database failure is retryable without leaking internal details',async()=>{const x=setup({fail:true}),response=await x.handle(request());assert.equal(response.status,503);assert.deepEqual(await response.json(),{message:'Company registry is temporarily unavailable'});});
test('corporate audit is authorized and paged without exposing raw event details',async()=>{
 const x=setup({rows:Array.from({length:51},(_,i)=>({id:String(i),action:'register',company:'Test company',actor:'Staff',created_at:1}))});
 const data=await (await x.handle(request('view=events&page=3'))).json();assert.equal(data.events.length,50);assert.equal(data.hasMore,true);assert.equal(data.page,3);assert.match(x.queries[0].sql,/FROM corrino_company_events/);assert.match(x.queries[0].sql,/ORDER BY e.created_at DESC,e.id DESC/);assert.doesNotMatch(x.queries[0].sql,/details_json|actor_id AS|password/);assert.deepEqual(x.queries[0].params,[51,100]);
 for(const [options,status] of [[{user:null},401],[{nodes:[]},403]]){const denied=setup(options);assert.equal((await denied.handle(request('view=events'))).status,status);assert.equal(denied.queries.length,0);}
});
