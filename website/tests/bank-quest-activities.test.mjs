import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';import {DatabaseSync} from 'node:sqlite';
import {systemCharacterFixture} from './system-character-fixture.mjs';import {initializeProgression} from '../node/progression-schema.mjs';import {ensureProgressionPolicy} from '../node/progression-policy.mjs';import {initializePersonalActivityEvents,verifiedPersonalActivities} from '../node/personal-activity-events.mjs';import {createBankQuestActivities,bankQuestIncome} from '../node/bank-quest-activities.mjs';
test('only posted purchases across customers feed the existing purchase quest, with replay-safe order evidence',async()=>{
 const f=await systemCharacterFixture(),sql=new DatabaseSync(':memory:');try{
  const clock=()=>2000;await initializeProgression(f.db);await ensureProgressionPolicy(f.db,f.keys,{clock:()=>1000});await initializePersonalActivityEvents(f.db);const uuid=randomUUID();await f.db.query('UPDATE site_game_links SET minecraft_uuid=? WHERE user_id=?',[uuid,f.people.Member.id]);
  sql.exec('CREATE TABLE pb_orders(id TEXT PRIMARY KEY,actor_id TEXT,source_id INT,target_id INT,state TEXT,mode TEXT,posted_at INT);CREATE TABLE pb_accounts(id INT PRIMARY KEY,client_number INT);CREATE TABLE pb_clients(client_number INT PRIMARY KEY,entity_id TEXT);CREATE TABLE pb_entities(id TEXT PRIMARY KEY,kind TEXT,external_key TEXT);CREATE TABLE pb_exchange_levies(payment_id TEXT PRIMARY KEY);');
  sql.prepare('INSERT INTO pb_entities VALUES(?,?,?)').run('owner','person',f.people.Member.id);sql.exec("INSERT INTO pb_clients VALUES(1,'owner'),(2,'other');INSERT INTO pb_accounts VALUES(1,1),(2,1),(3,2)");
  const insert=(state,mode,target,actor=f.people.Member.id)=>{const id=randomUUID();sql.prepare('INSERT INTO pb_orders VALUES(?,?,1,?,?,?,1500)').run(id,actor,target,state,mode);return id;};
  insert('queued','exchange',3);insert('posted','exchange',2);insert('posted','standard',3);insert('posted','exchange',3,f.people.Other.id);
  const tax=insert('posted','exchange',3);sql.prepare('INSERT INTO pb_exchange_levies VALUES(?)').run(tax);
  const bank={query:async(text,args)=>sql.prepare(text).all(...args)},collect=createBankQuestActivities(f.db,bank,f.keys,{clock}),season={season_id:'S01',starts_at:1000};
  await collect(f.people.Member,season);assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_personal_activity_events')).n,0);
  const id=insert('posted','exchange',3);await collect(f.people.Member,season);await collect(f.people.Member,season);
  assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_personal_activity_events')).n,1);
  const proof=await verifiedPersonalActivities(f.db,f.keys,{accountId:f.people.Member.id,minecraftUuid:uuid,seasonId:'S01',startsAt:1000,endsAt:100000,now:2000});assert.equal(proof.totals.get('shop-purchase'),1);assert.equal((await f.db.first('SELECT event_id FROM jarvis_personal_activity_events')).event_id,id);
 }finally{sql.close();f.db.close();}
});
test('earned DM is cumulative settled income across personal accounts, including incoming transfers and quest rewards, excluding refunds or self transfers',async()=>{
 const db=new DatabaseSync(':memory:');try{
  db.exec('CREATE TABLE pb_organisation_quest_rewards(order_id INT,key_id INT,target_id INT)');
  db.exec("CREATE TABLE pb_orders(id INT,source_id INT,target_id INT,amount_minor INT,state TEXT,mode TEXT,posted_at INT,memo TEXT);CREATE TABLE pb_accounts(id INT,client_number INT,balance_minor INT,system_key TEXT);CREATE TABLE pb_clients(client_number INT,entity_id TEXT);CREATE TABLE pb_entities(id TEXT,kind TEXT,external_key TEXT);INSERT INTO pb_accounts VALUES(1,1,9999999,NULL),(2,1,0,NULL),(3,2,0,NULL),(4,NULL,0,'sys_web_treasury'),(5,3,0,NULL);INSERT INTO pb_clients VALUES(1,'p'),(2,'other'),(3,'org');INSERT INTO pb_entities VALUES('p','person','player'),('other','person','someone'),('org','company','player');");
  const insert=(id,from,to,amount,state,mode,at=1500)=>db.prepare('INSERT INTO pb_orders VALUES(?,?,?,?,?,?,?,NULL)').run(id,from,to,amount,state,mode,at);
  insert(1,4,1,100000,'posted','payroll');insert(2,3,2,80000,'posted','exchange');
  insert(3,1,2,9999999,'posted','exchange');insert(4,3,1,9999999,'queued','payroll');insert(5,3,1,40000,'posted','standard');insert(6,3,1,9999999,'posted','refund');insert(7,3,1,9999999,'posted','exchange',500);insert(8,3,1,9999999,'posted','exchange',3000);insert(9,3,5,9999999,'posted','exchange');
  insert(10,3,1,20000,'posted','instant');insert(11,4,1,30000,'posted','system');db.prepare('UPDATE pb_orders SET memo=? WHERE id=11').run('Reputation reward 11');insert(12,4,1,9999999,'posted','system');
  db.exec("INSERT INTO pb_accounts VALUES(6,NULL,0,'sys_payroll_po')");insert(13,6,1,10000,'posted','spice');insert(14,3,1,9999999,'posted','spice');insert(15,6,1,9999999,'queued','spice');insert(16,6,5,9999999,'posted','spice');
  const bank={query:async(text,args)=>db.prepare(text).all(...args)};
  assert.deepEqual(await bankQuestIncome(bank,'player',1000,2000),{wages:1,earned:280000});
  db.exec('UPDATE pb_accounts SET balance_minor=0');assert.deepEqual(await bankQuestIncome(bank,'player',1000,2000),{wages:1,earned:280000});
  insert(17,6,1,12000,'posted','system');assert.equal((await bankQuestIncome(bank,'player',1000,2000)).earned,280000);
  db.exec('INSERT INTO pb_organisation_quest_rewards VALUES(17,17,1)');assert.equal((await bankQuestIncome(bank,'player',1000,2000)).earned,292000);
  assert.deepEqual(await bankQuestIncome(bank,'unknown',1000,2000),{wages:0,earned:0});
 }finally{db.close();}
});
test('the first completed bank voucher redemption counts once for the current linked player',async()=>{
 const {createBankDepositQuestActivity}=await import('../node/bank-quest-activities.mjs');
 const f=await systemCharacterFixture(),sql=new DatabaseSync(':memory:');
 try{
  await initializeProgression(f.db);
  await ensureProgressionPolicy(f.db,f.keys,{clock:()=>1000});
  await initializePersonalActivityEvents(f.db);
  const player=f.people.Member,uuid=randomUUID(),clock=()=>2000,season={season_id:'S01',starts_at:1000};
  await f.db.query('UPDATE site_game_links SET minecraft_uuid=? WHERE user_id=?',[uuid,player.id]);
  sql.exec('CREATE TABLE ria_cash_redemptions(id TEXT PRIMARY KEY,owner_id TEXT,player_uuid TEXT,mode TEXT,state TEXT,amount_minor TEXT,created_at INT)');
  const insert=(mode,state,amount,at=1500,owner=player.id,link=uuid)=>{
   const id=randomUUID();
   sql.prepare('INSERT INTO ria_cash_redemptions VALUES(?,?,?,?,?,?,?)').run(id,owner,link,mode,state,amount,at);
   return id;
  };
  insert('cash','redeemed','100');
  insert('bank','prepared','100');
  insert('bank','redeemed','0');
  insert('bank','redeemed','100',999);
  insert('bank','redeemed','100',2001);
  insert('bank','redeemed','100',1500,f.people.Other.id);
  insert('bank','redeemed','100',1500,player.id,randomUUID());
  const bank={query:async(text,args)=>sql.prepare(text).all(...args)};
  const collect=createBankDepositQuestActivity(f.db,bank,f.keys,{clock});
  assert.deepEqual(await collect(player,season),{pendingMetrics:['bank-deposit']});
  const id=insert('bank','redeemed','100');
  assert.deepEqual(await collect(player,season),{pendingMetrics:[]});
  await collect(player,season);
  const proof=await verifiedPersonalActivities(f.db,f.keys,{accountId:player.id,minecraftUuid:uuid,seasonId:'S01',startsAt:1000,endsAt:100000,now:2000});
  assert.equal(proof.totals.get('bank-deposit'),1);
  assert.deepEqual((await f.db.query('SELECT event_id FROM jarvis_personal_activity_events')).map(row=>row.event_id),[id]);
 }finally{sql.close();f.db.close();}
});
