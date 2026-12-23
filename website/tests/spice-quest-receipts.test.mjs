import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {BankFixture} from './postbank-fixture.mjs';import {systemCharacterFixture} from './system-character-fixture.mjs';
import {initializeProgression} from '../node/progression-schema.mjs';import {ensureProgressionPolicy} from '../node/progression-policy.mjs';
import {initializePersonalActivityEvents} from '../node/personal-activity-events.mjs';import {initializePOLProgression,ensurePOLProgressionPolicy} from '../node/progression-pol.mjs';import {initializePOLActivityEvents} from '../node/pol-activity-events.mjs';
import {createSpiceQuestReceipts} from '../node/spice-quest-receipts.mjs';

test('only posted contraband sales issue idempotent quest keys; Guild sales are not harvesting',async()=>{
 const f=await systemCharacterFixture(),bank=new BankFixture();
 try{
  for(const name of ['stilgar','esmar_tuek'])await f.characters.provision(f.people.Owner,name);
  await initializeProgression(f.db);await ensureProgressionPolicy(f.db,f.keys,{clock:()=>1000});await initializePersonalActivityEvents(f.db);
  await initializePOLProgression(f.db);await ensurePOLProgressionPolicy(f.db,f.keys,{clock:()=>1000});await initializePOLActivityEvents(f.db);f.db.polActivityEventsEnabled=true;
  bank.sqlite.exec('CREATE TABLE pb_spice_sales(id TEXT PRIMARY KEY,actor_id TEXT,player_uuid TEXT,channel TEXT,quantity INT,fingerprint TEXT,created_at INT,expires_at INT)');
  await bank.query("INSERT INTO pb_accounts(system_key,type_code,display_name,balance_minor,state,created_at) VALUES('sys_payroll_po','979','P&O',0,'active',1)");
  await bank.query("INSERT INTO pb_accounts(system_key,type_code,display_name,balance_minor,state,created_at) VALUES('sys_tax_treasury','979','Test recipient',0,'active',1)");
  const source=await bank.first("SELECT id FROM pb_accounts WHERE system_key='sys_payroll_po'"),user=f.people.Member,uuid=randomUUID();
  await f.db.query('UPDATE site_game_links SET minecraft_uuid=? WHERE user_id=?',[uuid,user.id]);
  const record=createSpiceQuestReceipts(f.db,bank,f.keys,{clock:()=>2000});
  for(const channel of ['guild','smuggler']){
   const id=randomUUID();await bank.query('INSERT INTO pb_spice_sales VALUES(?,?,?,?,?,?,?,?)',[id,user.id,uuid,channel,64,'proof-'+id,1000,3000]);
   await assert.rejects(record(user,{requestId:id,uuid}),/posted native/);
   await bank.query("INSERT INTO pb_orders(id,actor_id,source_id,target_id,fingerprint,amount_minor,memo,mode,state,created_at,posted_at) VALUES(?,?,?,?,?,1000,'Spice sale','spice','posted',1000,2000)",[id,user.id,source.id,2,'proof-'+id]);
   await assert.rejects(record(user,{requestId:id,uuid:randomUUID()}),/posted native/);
   await record(user,{requestId:id,uuid});await record(user,{requestId:id,uuid});
  }
  assert.equal((await f.db.first('SELECT COUNT(*) n FROM jarvis_personal_activity_events')).n,0);
  const rows=await f.db.query('SELECT metric,quantity FROM jarvis_pol_activity_events ORDER BY metric');
  assert.deepEqual(rows.map(r=>[r.metric,Number(r.quantity)]),[['pol-repeat-smuggling',64]]);
  assert.equal(Number((await bank.first('SELECT COUNT(*) n FROM pb_orders')).n),2);
 }finally{f.db.close();bank.close();}
});
