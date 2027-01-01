import test from'node:test';import assert from'node:assert/strict';import {randomUUID}from'node:crypto';
import{createGameExchangeAPI}from'../node/game-exchange.mjs';
test('the shared game endpoint binds the linked actor, bounds requests and preserves owed deliveries when purchases are disabled',async()=>{
 const player=randomUUID(),actor={id:randomUUID(),username:'Buyer'},secret='exchange-api-test-secret-123456789';let allowed=true,paused=false,bought=0;
 const db={prepare(){return{async first(){return{setting_value:paused?'false':'true'};}};}},service={async list(user,uuid,input){assert.equal(user.id,actor.id);assert.equal(uuid,player);return{listings:[],page:input.page,mine:input.mine,hasNext:false};},async buy(){bought++;return{id:randomUUID(),state:'queued'};},async pending(){return{pending:[]};},async prepareSale(){return{allowed:true};}};
 const api=createGameExchangeAPI(db,null,null,{GAME_LINK_SECRET:secret},{actorFor:async id=>id===player?actor:null,allowed:async()=>allowed,service});
 const call=(input,token=secret)=>api(new Request('https://cp.dunerealms.com/internal/game/exchange',{method:'POST',headers:{authorization:'Bearer '+token,'content-type':'application/json'},body:JSON.stringify(input)}));
 const read={action:'read',uuid:player,mine:false,page:0};assert.equal((await call(read,'bad')).status,401);assert.equal((await call({...read,actorId:actor.id})).status,400);assert.equal((await call({...read,page:-1})).status,400);assert.equal((await call({...read,uuid:randomUUID()})).status,403);assert.equal((await call(read)).status,200);
 const buy={action:'buy',uuid:player,requestId:randomUUID(),listingId:'1',amount:1,priceMinor:2101,confirmed:true};assert.equal((await call({...buy,confirmed:false})).status,400);assert.equal((await call({...buy,amount:65})).status,400);assert.equal((await call({...buy,priceMinor:1.1})).status,400);assert.equal((await call(buy)).status,200);assert.equal(bought,1);
 allowed=false;assert.equal((await call(read)).status,403);assert.equal((await call({action:'pending',uuid:player})).status,200);allowed=true;paused=true;assert.equal((await call(read)).status,503);assert.equal((await call({action:'pending',uuid:player})).status,200);assert.equal(bought,1);
});
test('the live storage gate rejects a different transaction host or non-transactional stock tables',async()=>{
 const uuid=randomUUID(),actor={id:randomUUID(),username:'Buyer'},settings={GAME_LINK_SECRET:'s'.repeat(64),DUNE_INVENTORY_DATABASE_URL:'mysql://fixture:fixture@127.0.0.1/dunegameplay'};
 const call=api=>api(new Request('https://cp.dunerealms.com/internal/game/exchange',{method:'POST',headers:{authorization:'Bearer '+settings.GAME_LINK_SECRET,'content-type':'application/json'},body:JSON.stringify({action:'read',uuid,mine:false,page:0})}));
 for(const mode of ['other-host','MyISAM','missing','InnoDB']){
  let stockReads=0;const bank={async first(){return{host:'db',port:3306,server_id:1};},async query(sql){if(sql.includes('information_schema'))return(mode==='missing'?[]:['dune_exchange_listings','dune_exchange_sales','dune_exchange_deliveries'].map(name=>({name,engine:mode==='MyISAM'?'MyISAM':'InnoDB'})));stockReads++;return[];}},pool={dialect:'mysql',async query(){return{rows:[{host:mode==='other-host'?'elsewhere':'db',port:3306,server_id:1}]};}},db={prepare(){return{async first(){return null;}};}};
  const api=createGameExchangeAPI(db,bank,pool,settings,{actorFor:async()=>actor,allowed:async()=>true});
  assert.equal((await call(api)).status,mode==='InnoDB'?200:503);assert.equal(stockReads,mode==='InnoDB'?1:0);
 }
});
