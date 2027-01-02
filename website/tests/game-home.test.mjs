import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {BankFixture} from './postbank-fixture.mjs';import {PostbankService} from '../node/postbank-service.mjs';import {BANK_VERSION} from '../node/postbank-catalogue.mjs';
import {createHomeTravelService,createGameHomeAPI,HOME_SCHEMA,HOME_COOLDOWN_MS,RESCUE_COOLDOWN_MS,RESCUE_FARE_MINOR} from '../node/game-home.mjs';
async function fixture(guildFare){
 const db=new BankFixture();await db.query(HOME_SCHEMA.replace(/,INDEX home_actor\([^)]*\)/,'').replace(' ENGINE=InnoDB DEFAULT CHARSET=utf8mb4',''));
 const user={id:randomUUID(),username:'traveller',uuid:randomUUID()},entity={kind:'person',key:user?.id,name:'traveller'};
 // Postbank's deterministic person entity is the lock shared by all backends.
 const {entityId}=await import('../node/postbank-authority.mjs');entity.id=entityId('person',user.id);
 let now=1000000,revoked=false,linked=true;
 const authority=async()=>({entities:[{...entity,canView:true,canActivate:true,canPay:!revoked}]}),bank=new PostbankService(db,authority);
 await bank.activate(user,{entityId:entity.id,packageKey:'pb_flow',termsVersion:BANK_VERSION,accepted:true,requestId:randomUUID()});
 const source=(await db.first("SELECT id FROM pb_accounts WHERE type_code='102' AND system_key IS NULL")).id;
 await db.query('UPDATE pb_accounts SET balance_minor=20000 WHERE id=?',[source]);
 await db.query("INSERT INTO pb_accounts(system_key,type_code,display_name,balance_minor,reserved_minor,state,created_at) VALUES('sys_game_treasury','999','Game treasury',0,0,'active',0)");
 const service=createHomeTravelService(db,{authority,resolve:async()=>linked?user:null,clock:()=>now,guildFare});
 return{db,user,service,source,input:()=>({action:'reserve',uuid:user.uuid,requestId:randomUUID(),server:'caladan',destinationHash:'a'.repeat(64)}),setTime:v=>now=v,revoke:()=>revoked=true,unlink:()=>linked=false,account:()=>db.first('SELECT balance_minor,reserved_minor FROM pb_accounts WHERE id=?',[source])};
}
test('home reserves central funds, settles exactly once and shares cooldown across backends',async()=>{
 const f=await fixture();try{const q=f.input();assert.equal((await f.service.execute(q)).state,'pending');assert.deepEqual({...await f.account()},{balance_minor:20000,reserved_minor:2500});
 assert.equal((await f.service.execute(q)).replayed,true);await assert.rejects(f.service.execute(f.input()),/previous home journey/);
 const done=await f.service.execute({...q,action:'arrive'});assert.equal(done.cooldownUntil,1000000+HOME_COOLDOWN_MS);await f.service.execute({...q,action:'arrive'});
 assert.deepEqual({...await f.account()},{balance_minor:17500,reserved_minor:0});assert.equal((await f.db.first('SELECT COUNT(*) n FROM pb_orders')).n,1);assert.equal((await f.db.first('SELECT SUM(amount_minor) n FROM pb_entries')).n,0);
 await assert.rejects(f.service.execute({...f.input(),server:'arrakis'}),/cooldown/);f.setTime(1000000+HOME_COOLDOWN_MS);assert.equal((await f.service.execute(f.input())).state,'pending');
 }finally{f.db.close();}
});
test('failed home journey releases its hold, never charges, and mismatched replays cannot alter it',async()=>{
 const f=await fixture();try{const q=f.input();await f.service.execute(q);for(const patch of [{server:'arrakis'},{destinationHash:'b'.repeat(64)}])await assert.rejects(f.service.execute({...q,...patch}),/already used/);
 await f.service.execute({...q,action:'cancel'});await f.service.execute({...q,action:'arrive'});assert.deepEqual({...await f.account()},{balance_minor:20000,reserved_minor:0});assert.equal((await f.db.first('SELECT COUNT(*) n FROM pb_orders')).n,0);assert.equal((await f.service.execute(f.input())).state,'pending');
 }finally{f.db.close();}
});
test('unknown outcomes retain reservation, ledger failures roll back and recover without a second debit',async()=>{
 const f=await fixture();try{const q=f.input();await f.service.execute(q);f.setTime(100000000);assert.equal((await f.service.execute(q)).state,'pending');
 f.db.sqlite.exec("CREATE TRIGGER fail_home BEFORE INSERT ON pb_entries BEGIN SELECT RAISE(ABORT,'ledger failed'); END");await assert.rejects(f.service.execute({...q,action:'arrive'}),/ledger failed/);assert.deepEqual({...await f.account()},{balance_minor:20000,reserved_minor:2500});assert.equal((await f.db.first('SELECT COUNT(*) n FROM pb_orders')).n,0);
 f.db.sqlite.exec('DROP TRIGGER fail_home');f.revoke();await f.service.execute({...q,action:'arrive'});assert.equal((await f.account()).balance_minor,17500);await assert.rejects(f.service.execute(f.input()),/cooldown/);
 }finally{f.db.close();}
});
test('unlinked or revoked users and insufficient balances fail closed before reserving',async()=>{
 const f=await fixture();try{f.revoke();await assert.rejects(f.service.execute(f.input()),/25 DM/);f.unlink();await assert.rejects(f.service.execute(f.input()),/Link your active/);assert.equal((await f.account()).reserved_minor,0);}finally{f.db.close();}
});
test('private home endpoint rejects account, price, world and cooldown overrides',async()=>{
 const secret='s'.repeat(64),calls=[],api=createGameHomeAPI(null,null,{GAME_LINK_SECRET:secret},{service:{execute:async b=>{calls.push(b);return{ok:true};}}});
 const b={action:'reserve',uuid:randomUUID(),requestId:randomUUID(),server:'arrakis',destinationHash:'a'.repeat(64)},request=(body,token=secret)=>new Request('https://cp.dunerealms.com/internal/game/home',{method:'POST',headers:{authorization:'Bearer '+token,'content-type':'application/json'},body:JSON.stringify(body)});
 assert.equal((await api(request(b,'bad'))).status,401);assert.equal((await api(request(b))).status,200);
 for(const patch of [{fareMinor:0},{accountId:'1'},{world:'arrakis'},{cooldown:0},{server:'other'},{action:'expire'}])assert.equal((await api(request({...b,...patch}))).status,400);assert.equal(calls.length,1);
});

test('rescue reserves 1000 DM, settles once and imposes a network-wide 24-hour cooldown',async()=>{
 const f=await fixture();
 try{
  await f.db.query('UPDATE pb_accounts SET balance_minor=200000 WHERE id=?',[f.source]);
  const q={...f.input(),mode:'rescue'};
  assert.equal((await f.service.execute(q)).fareMinor,RESCUE_FARE_MINOR);
  await assert.rejects(f.service.execute({...q,mode:'world',action:'arrive'}),/already used/);
  const result=await f.service.execute({...q,action:'arrive'});
  await f.service.execute({...q,action:'arrive'});
  assert.equal(result.cooldownUntil,1000000+RESCUE_COOLDOWN_MS);
  assert.deepEqual({...await f.account()},{balance_minor:100000,reserved_minor:0});
  await assert.rejects(f.service.execute({...f.input(),server:'arrakis',mode:'rescue'}),/cooldown/);
  assert.equal((await f.service.execute(f.input())).state,'pending');
 }finally{f.db.close();}
});

test('world home uses the Guild tariff at reservation and retains it even if the tariff changes',async()=>{
 let quotedFare=13000;
 const f=await fixture(async()=>quotedFare);
 try{
  const q={...f.input(),mode:'world'};
  assert.equal((await f.service.execute(q)).fareMinor,13000);
  quotedFare=17000;
  const result=await f.service.execute({...q,action:'arrive'});
  assert.equal(result.fareMinor,13000);
  assert.equal(result.cooldownUntil,1000000+24*60*60*1000);
  assert.deepEqual({...await f.account()},{balance_minor:7000,reserved_minor:0});
  await assert.rejects(f.service.execute({...f.input(),mode:'world'}),/cooldown/);
 }finally{f.db.close();}
});
