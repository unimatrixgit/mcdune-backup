import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {BankFixture} from './postbank-fixture.mjs';import {createPostbankApi} from '../node/postbank-api.mjs';
function fixture(principal='owner'){
 const db=new BankFixture(),user={id:randomUUID(),username:'Fixture'};let calls=0;
 const central={prepare(sql){return{bind(){return this;},async first(){return sql.includes('org_control_principals')?{principal_kind:principal}:null;},async all(){return{results:[]};}};}};
 const api=createPostbankApi(central,db,{}, {authenticate:async()=>user,authority:async()=>({entities:[],readAdmin:true,manageAdmin:true}),scheduledTasks:[{key:'api_due',slot:()=>10,async run(){calls++;}}]});
 const origin='https://cp.dunerealms.com',send=(body={confirmed:true},from=origin)=>api(new Request(origin+'/api/bank/admin/scheduler/run',{method:'POST',headers:{origin:from,'Content-Type':'application/json'},body:JSON.stringify(body)}));
 return{db,send,calls:()=>calls};
}
test('A general bank manager cannot run the scheduler without a pinned control identity',async()=>{
 const f=fixture('department_head');try{assert.equal((await f.send()).status,403);assert.equal(f.calls(),0);}finally{f.db.close();}
});
test('Big Four manual runs require same-origin confirmation and cannot override a calendar',async()=>{
 const f=fixture();try{assert.equal((await f.send({confirmed:true},'https://evil.invalid')).status,403);assert.equal((await f.send({confirmed:true,force:true})).status,400);assert.equal(f.calls(),0);
 assert.equal((await f.send()).status,200);assert.equal((await f.send()).status,200);assert.equal(f.calls(),2);assert.equal((await f.db.first("SELECT COUNT(*) n FROM pb_audit WHERE action='central_scheduler_run'")).n,2);
 }finally{f.db.close();}
});
