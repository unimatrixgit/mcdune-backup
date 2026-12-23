import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {BankFixture} from './postbank-fixture.mjs';import {PostbankService} from '../node/postbank-service.mjs';import {BANK_VERSION} from '../node/postbank-catalogue.mjs';
import {createGuildService,createGameGuildAPI,GUILD_SCHEMA,SMUGGLER_PASSAGE_SCHEMA} from '../node/game-guild.mjs';
async function fixture(allowJourney,surcharge=async()=>0,discount=async()=>0,options={}){
 const db=new BankFixture();await db.query(GUILD_SCHEMA.replace(/,INDEX guild_pending\([^)]*\)/,'').replace(' ENGINE=InnoDB DEFAULT CHARSET=utf8mb4',''));
 const user={id:randomUUID(),username:'traveller',uuid:randomUUID(),faction:'atreides',version:1,keyId:randomUUID()},entity={id:randomUUID(),kind:'person',key:null,name:'traveller'};entity.key=user.id;
 let now=1200000,revoked=false,arrivals=0,linked=true,passage=false;
 const authority=async()=>({entities:[{...entity,canView:true,canActivate:true,canPay:!revoked}]}),bank=new PostbankService(db,authority);
 await bank.activate(user,{entityId:entity.id,packageKey:'pb_flow',termsVersion:BANK_VERSION,accepted:true,requestId:randomUUID()});
 const source=(await db.first("SELECT id FROM pb_accounts WHERE type_code='102' AND system_key IS NULL")).id;
 await db.query('UPDATE pb_accounts SET balance_minor=20000 WHERE id=?',[source]);
 await db.query("INSERT INTO pb_accounts(system_key,type_code,display_name,balance_minor,reserved_minor,state,created_at) VALUES('sys_game_treasury','999','Game treasury',0,0,'active',0)");
 await db.query(SMUGGLER_PASSAGE_SCHEMA.replace(" ENGINE=InnoDB DEFAULT CHARSET=utf8mb4",""));const service=createGuildService(db,{...options,authority,allowJourney,surcharge,discount,allowArrakis:async(house,traveller)=>typeof passage==='function'?passage(house,traveller):passage,resolve:async()=>linked?user:null,clock:()=>now,recordArrival:async()=>{arrivals++;}});
 return{db,user,service,source,setPassage:v=>passage=v,input:()=>({uuid:user.uuid,requestId:randomUUID(),keyId:user.keyId,version:1,fareMinor:10000}),setTime:v=>now=v,revoke:()=>revoked=true,unlink:()=>linked=false,arrivals:()=>arrivals,account:()=>db.first('SELECT balance_minor,reserved_minor FROM pb_accounts WHERE id=?',[source])};
}
test('Imperial Arrakis passage is checked at quote, boarding and arrival; revocation releases unused fare',async()=>{
 const f=await fixture();try{
  assert.deepEqual((await f.service.quote(f.user.uuid)).destinations,['caladan']);await assert.rejects(f.service.board({...f.input(),destination:'arrakis'}),/no Imperial passage/);f.setPassage(true);assert.deepEqual((await f.service.quote(f.user.uuid)).destinations,['caladan','arrakis']);await assert.rejects(f.service.board({...f.input(),destination:'kaitain'}),/no Imperial passage/);
  await f.service.board({...f.input(),destination:'arrakis'});assert.equal((await f.account()).reserved_minor,10000);f.setPassage(false);assert.equal((await f.service.arrive(f.user.uuid,'arrakis')).passage,null);assert.equal((await f.account()).reserved_minor,0);assert.equal((await f.account()).balance_minor,20000);
  f.setPassage(true);await f.service.board({...f.input(),destination:'arrakis'});assert.equal((await f.service.arrive(f.user.uuid,'arrakis')).passage.state,'arrived');assert.equal((await f.account()).balance_minor,10000);
 }finally{f.db.close();}
});
test('organisation permission receives the actual linked traveller at quote, boarding and arrival',async()=>{const f=await fixture();try{let membership=true,checks=0;f.setPassage((house,user)=>{assert.equal(house,'atreides');assert.equal(user.id,f.user.id);checks++;return membership;});assert((await f.service.quote(f.user.uuid)).destinations.includes('arrakis'));await f.service.board({...f.input(),destination:'arrakis'});assert(checks>=3);membership=false;assert.equal((await f.service.arrive(f.user.uuid,'arrakis')).passage,null);assert.equal((await f.account()).balance_minor,20000);assert.equal((await f.account()).reserved_minor,0);}finally{f.db.close();}});
test('Guild uses central available funds, reserves at boarding, posts once only on the correct destination arrival',async()=>{
 const f=await fixture();try{
  assert.equal((await f.service.quote(f.user.uuid)).affordable,true);
  const input=f.input(),booking=await f.service.board(input);assert.equal(booking.destination,'caladan');assert.equal(booking.fareMinor,10000);assert.equal((await f.account()).balance_minor,20000);assert.equal((await f.account()).reserved_minor,10000);
  assert.equal((await f.service.board(input)).replayed,true);assert.equal((await f.account()).reserved_minor,10000);
  assert.equal((await f.service.arrive(f.user.uuid,'arrakis')).passage,null);assert.equal((await f.account()).balance_minor,20000);
  assert.equal((await f.service.arrive(f.user.uuid,'caladan')).passage.state,'arrived');assert.equal((await f.account()).balance_minor,10000);assert.equal((await f.account()).reserved_minor,0);
  await f.service.arrive(f.user.uuid,'caladan');assert.equal((await f.db.first('SELECT COUNT(*) n FROM pb_orders')).n,1);assert.equal((await f.db.first('SELECT SUM(amount_minor) n FROM pb_entries')).n,0);
  await assert.rejects(f.service.board({...input,keyId:randomUUID()}),/House key/);
 }finally{f.db.close();}
});

test('new Guild tariffs update quotes and reservations while old confirmed fares remain payable and safely retryable',async()=>{
 let percent=0;const f=await fixture(undefined,async()=>percent);try{
  const old=f.input();await f.service.board(old);percent=5;assert.equal((await f.service.quote(f.user.uuid)).fareMinor,10500);assert.equal((await f.service.board(old)).fareMinor,10000);assert.equal((await f.service.board(old)).replayed,true);
  await f.service.arrive(f.user.uuid,'caladan');assert.equal((await f.account()).balance_minor,10000);await assert.rejects(f.service.board(f.input()),/fare changed/);assert.equal((await f.account()).reserved_minor,0);
  await f.db.query('UPDATE pb_accounts SET balance_minor=20000 WHERE id=?',[f.source]);const next={...f.input(),fareMinor:10500};await f.service.board(next);assert.equal((await f.account()).reserved_minor,10500);percent=0;await f.service.arrive(f.user.uuid,'caladan');assert.equal((await f.account()).balance_minor,9500);
  percent=6;await assert.rejects(f.service.quote(f.user.uuid),/requires review/);
 }finally{f.db.close();}
});
test('preferred fares use the current native House, compose with the capped surcharge and never change confirmed fares',async()=>{
 let percent=25,house;const f=await fixture(undefined,async()=>5,async value=>{house=value;return percent;});try{
  const quote=await f.service.quote(f.user.uuid);assert.equal(house,'atreides');assert.equal(quote.fareMinor,7875);assert.deepEqual(quote.destinations,['caladan']);const input={...f.input(),fareMinor:7875};await f.service.board(input);percent=0;assert.equal((await f.service.board(input)).fareMinor,7875);await f.service.arrive(f.user.uuid,'caladan');assert.equal((await f.account()).balance_minor,12125);assert.equal((await f.service.quote(f.user.uuid)).fareMinor,10500);
  percent=26;await assert.rejects(f.service.quote(f.user.uuid),/requires review/);
 }finally{f.db.close();}
});
test('failed transfers expire without charging; a closed boarding window, changed identity, no funds or revoked authority cannot reserve',async()=>{
 const f=await fixture();try{
  f.setTime(1500000);await assert.rejects(f.service.board(f.input()),/Boarding opens/);f.setTime(1200000);
  await f.service.board(f.input());f.setTime(1320001);assert.equal(await f.service.expire(),1);assert.equal((await f.account()).reserved_minor,0);assert.equal((await f.account()).balance_minor,20000);assert.equal((await f.db.first('SELECT COUNT(*) n FROM pb_orders')).n,0);
  f.setTime(2400000);f.revoke();await assert.rejects(f.service.board(f.input()),/Not enough available/);f.unlink();await assert.rejects(f.service.board(f.input()),/House key/);
 }finally{f.db.close();}
});
test('arrival ledger failure rolls back posting and preserves the fare reservation for a safe retry',async()=>{
 const f=await fixture();try{await f.service.board(f.input());f.db.sqlite.exec("CREATE TRIGGER fail_guild BEFORE INSERT ON pb_entries BEGIN SELECT RAISE(ABORT,'ledger failed'); END");await assert.rejects(f.service.arrive(f.user.uuid,'caladan'),/ledger failed/);assert.equal((await f.account()).balance_minor,20000);assert.equal((await f.account()).reserved_minor,10000);assert.equal((await f.db.first('SELECT COUNT(*) n FROM pb_orders')).n,0);f.db.sqlite.exec('DROP TRIGGER fail_guild');await f.service.arrive(f.user.uuid,'caladan');assert.equal((await f.account()).balance_minor,10000);}finally{f.db.close();}
});
test('Guild API requires the existing service credential and rejects destination, fare and account overrides',async()=>{
 const secret='s'.repeat(64),calls=[],api=createGameGuildAPI(null,null,null,{GAME_LINK_SECRET:secret},{service:{quote:async uuid=>{calls.push(uuid);return{ok:true};}}}),uuid=randomUUID();
 const request=(body,token=secret)=>new Request('https://cp.dunerealms.com/internal/game/guild',{method:'POST',headers:{authorization:'Bearer '+token,'content-type':'application/json'},body:JSON.stringify(body)});
 assert.equal((await api(request({action:'quote',uuid},'bad'))).status,401);assert.equal((await api(request({action:'quote',uuid}))).status,200);
 for(const extra of [{fareMinor:0},{accountId:'3'},{destination:'arrakis'}])assert.equal((await api(request({action:'quote',uuid,...extra}))).status,400);assert.equal(calls.length,1);
});
test('embargo removes quotes, prevents both directions and releases a pending destination fare without charging',async()=>{
 let embargo=false;const f=await fixture(async(source,destination)=>!embargo||![source,destination].includes('caladan'));try{
  await f.service.board(f.input());embargo=true;assert.deepEqual((await f.service.quote(f.user.uuid)).destinations,[]);await assert.rejects(f.service.checkTravel(f.user.uuid,'caladan','lobby'),/embargoed/);await assert.rejects(f.service.board(f.input()),/embargoed/);assert.equal((await f.service.arrive(f.user.uuid,'caladan')).passage,null);assert.equal((await f.account()).reserved_minor,0);assert.equal((await f.account()).balance_minor,20000);assert.equal((await f.db.first('SELECT COUNT(*) n FROM pb_orders')).n,0);embargo=false;assert.equal((await f.service.checkTravel(f.user.uuid,'caladan','lobby')).destination,'lobby');
 }finally{f.db.close();}
});
import {createGuildQuestReceipts} from '../node/game-guild.mjs';
import {systemCharacterFixture} from './system-character-fixture.mjs';import {initializeProgression} from '../node/progression-schema.mjs';import {ensureProgressionPolicy} from '../node/progression-policy.mjs';import {initializePersonalActivityEvents} from '../node/personal-activity-events.mjs';import {initializePOLProgression,ensurePOLProgressionPolicy} from '../node/progression-pol.mjs';import {initializePOLActivityEvents} from '../node/pol-activity-events.mjs';
test('one arrived Guild bank receipt supplies Personal travel and Reputation route evidence once',async()=>{
 const f=await systemCharacterFixture(),bank=new BankFixture();try{await f.characters.provision(f.people.Owner,'guild_navigator');await initializeProgression(f.db);await ensureProgressionPolicy(f.db,f.keys,{clock:()=>1000});await initializePersonalActivityEvents(f.db);await initializePOLProgression(f.db);await ensurePOLProgressionPolicy(f.db,f.keys,{clock:()=>1000});await initializePOLActivityEvents(f.db);f.db.polActivityEventsEnabled=true;await bank.query(GUILD_SCHEMA.replace(/,INDEX guild_pending\([^)]*\)/,'').replace(' ENGINE=InnoDB DEFAULT CHARSET=utf8mb4',''));
 await bank.query(SMUGGLER_PASSAGE_SCHEMA.replace(" ENGINE=InnoDB DEFAULT CHARSET=utf8mb4",""));const player=f.people.Member,uuid=randomUUID(),row={id:randomUUID(),actor_id:player.id,minecraft_uuid:uuid,arrived_at:2000};await f.db.query('UPDATE site_game_links SET minecraft_uuid=? WHERE user_id=?',[uuid,player.id]);const record=createGuildQuestReceipts(f.db,bank,f.keys,{clock:()=>2000});await assert.rejects(record(player,row),/producer/);
 await bank.query("INSERT INTO pb_guild_passages(id,actor_id,minecraft_uuid,house_key,house_version,destination,fare_minor,source_id,target_id,fingerprint,state,created_at,expires_at,arrived_at) VALUES(?,?,?,?,1,'caladan',10000,1,2,'test','arrived',1000,3000,2000)",[row.id,player.id,uuid,randomUUID()]);await record(player,row);await record(player,row);
 assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_personal_activity_events')).n,1);assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_pol_activity_events')).n,1);assert.equal((await f.db.first('SELECT metric FROM jarvis_pol_activity_events')).metric,'pol-verified-route');assert.equal((await bank.first('SELECT COUNT(*) n FROM pb_orders')).n,0);
 }finally{f.db.close();bank.close();}
});

test('personal smuggler fare is separate from lawful Guild travel and requires current bound one-hour permission',async()=>{
 let permit=null;const f=await fixture(async()=>false,undefined,undefined,{allowSmuggling:async()=>permit,smugglerFareMinor:12000});try{
  f.setTime(1500000);assert.equal((await f.service.quoteSmuggler(f.user.uuid)).allowed,false);
  const input={...f.input(),destination:'arrakis',sourceWorld:'lobby',fareMinor:12000};
  await assert.rejects(f.service.board(input,true),/current personal/);
  permit={keyId:randomUUID(),expiresAt:5100000};assert.equal((await f.service.quoteSmuggler(f.user.uuid)).fareMinor,12000);
  await assert.rejects(f.service.board({...input,fareMinor:10000},true),/fare changed/);
  const booking=await f.service.board(input,true);assert.equal(booking.smuggler,true);assert.equal((await f.account()).reserved_minor,12000);
  await assert.rejects(f.service.board(input,false),/Imperial passage/);
  const receipt=await f.service.arrive(f.user.uuid,'arrakis');assert.equal(receipt.passage.smuggler,true);
  assert.equal(f.arrivals(),0);assert.equal((await f.account()).balance_minor,8000);
  assert.equal((await f.service.smugglerReturn(f.user.uuid,'arrakis')).destination,'lobby');
  permit=null;assert.equal((await f.service.quoteSmuggler(f.user.uuid)).allowed,false);
 }finally{f.db.close();}
});