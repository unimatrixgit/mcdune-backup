import test from 'node:test';
import assert from 'node:assert/strict';
import {createGameImperialRaidsAPI} from '../node/game-imperial-raids.mjs';
import {createImperialRaidRuntime} from '../node/imperial-raid-runtime.mjs';
import {imperialRaidHomeReservations,imperialRaidCalendarAvailable} from '../node/imperial-raid-reservations.mjs';
import {imperialRaidFixture} from './imperial-raid-fixture.mjs';
import {createImperialRaidWar} from '../node/imperial-raid-war.mjs';
const settings={GAME_LINK_SECRET:'synthetic-test-secret'.repeat(3),IMPERIAL_RAIDS_ENABLED:'true',WAR_BRIDGE_ENABLED:'true',POSTBANK_ENABLED:'true'};
const req=(body,options={})=>new Request('https://example.invalid/internal/game/imperial-raids'+(options.query||''),{method:options.method||'POST',headers:{'content-type':'application/json',authorization:'Bearer '+settings.GAME_LINK_SECRET,...options.headers},...(options.method==='GET'?{}:{body:JSON.stringify(body)})});
test('actual central MySQL root contract needs query/transaction only; first is supplied by transaction/read adapters',async()=>{
 const f=await imperialRaidFixture();try{
  const raw={query:f.db.query.bind(f.db),transaction:f.db.transaction.bind(f.db)},entity=(await f.db.first('SELECT entity_id FROM pb_clients')).entity_id;
  const runtime=createImperialRaidRuntime(raw,f.db,f.keys,{clock:f.clock,verifyStorage:async()=>undefined,verifyCampaigns:false,readState:f.readState,warAuthority:async()=>({canManageWar:true}),bankAuthority:()=>async()=>({entities:[{id:entity,canPay:true,canView:true}]})});
  const i=f.intent();assert.equal((await runtime.execute({action:'context',server:i.server,uuid:i.uuid,orderingClanId:i.orderingClanId,targetClanId:i.targetClanId})).context.uniqueSourceAccountId,'1');
  const central={...raw,query:async(sql,args=[])=>sql.startsWith('SELECT DATABASE()')?[{db:'synthetic_central',host:'fixture',port:3306,server_id:1}]:sql.includes('information_schema.TABLES')?args.slice(1).map(name=>({name,engine:'InnoDB'})):sql.includes('`.pb_accounts')?[{id:1}]:f.db.query(sql,args)};
  const bank={first:async()=>({db:'synthetic_bank',host:'fixture',port:3306,server_id:1})};
  await assert.rejects(createImperialRaidWar(central,bank,{clock:f.clock}).launch(null,{orderId:i.requestId}),/paid third-retaliation receipt/);
 }finally{f.close();}
});
test('strict authenticated feature-gated bridge validates before running domain code and hides private exceptions',async()=>{
 let calls=0;const runtime={execute:async input=>{calls++;return {ok:true,schema:1,orders:[],server:input.server};}},api=createGameImperialRaidsAPI(runtime,settings),poll={action:'poll',server:'arrakis'};
 for(const [input,options,status]of [[poll,{method:'GET'},405],[poll,{headers:{authorization:'Bearer wrong'}},401],[poll,{query:'?a=1'},400],[{...poll,feeMinor:'1'},{},400],[{...poll,server:'lobby'},{},400],[{...poll,large:'a'.repeat(17000)},{},400]])assert.equal((await api(req(input,options))).status,status);
 assert.equal(calls,0);assert.equal((await api(req(poll))).status,200);assert.equal(calls,1);
 assert.equal((await createGameImperialRaidsAPI(runtime,{...settings,IMPERIAL_RAIDS_ENABLED:'false'})(req(poll))).status,503);assert.equal(calls,1);
 const broken=createGameImperialRaidsAPI({execute:async()=>{throw Error('private SQL credential detail');}},settings),response=await broken(req(poll));assert.equal(response.status,503);assert.doesNotMatch(await response.text(),/private|SQL|credential/);
});
test('runtime recovery invokes original atomic refund and durable worker, retrying only the same receipt',async()=>{
 const f=await imperialRaidFixture();try{
  const {response}=await f.accept();const reservations=await imperialRaidHomeReservations(f.db,{lock:true});assert.equal(reservations.length,1);assert.equal(reservations[0].kind,'imperial-raid');assert.equal(reservations[0].active,false);assert.equal(reservations[0].reserved,true);
  const state=await f.readState();assert.equal(await imperialRaidCalendarAvailable(f.db,[{kind:'clan',id:response.order.targetClanId}],state),false);
  await f.neutral(response.order);assert.equal((await imperialRaidHomeReservations(f.db)).length,0);
  assert.equal(await imperialRaidCalendarAvailable(f.db,[{kind:'clan',id:response.order.targetClanId}],state),true);
  const runtime=createImperialRaidRuntime(f.db,f.db,f.keys,{clock:f.clock,verifyStorage:async()=>undefined,verifyCampaigns:false});
  await f.db.query("UPDATE pb_accounts SET state='closed' WHERE id=2");const pending=await runtime.processJobs();assert.equal(pending.deferred,1);assert.equal((await f.db.first('SELECT COUNT(*) n FROM pb_orders')).n,1);
  await f.db.query("UPDATE pb_accounts SET state='active' WHERE id=2");assert.equal((await runtime.processJobs()).completed,1);assert.equal((await runtime.processJobs()).attempted,0);assert.equal((await f.db.first('SELECT COUNT(*) n FROM pb_orders')).n,2);assert.equal((await f.db.first('SELECT balance_minor FROM pb_accounts WHERE id=1')).balance_minor,10000000);
 }finally{f.close();}
});
