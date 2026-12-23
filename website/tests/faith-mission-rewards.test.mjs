import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {clanFaithFixture} from './clan-faith-fixture.mjs';
import {initializeSystemCharacters,createSystemCharacters} from '../node/system-characters.mjs';
import {initializeProgression} from '../node/progression-schema.mjs';
import {ensureProgressionPolicy} from '../node/progression-policy.mjs';
import {ensurePOLProgressionPolicy,ensureFaithQuestPolicy} from '../node/progression-pol.mjs';
import {initializePOLActivityEvents} from '../node/pol-activity-events.mjs';
import {createPOLProgressionRuntime} from '../node/progression-pol-runtime.mjs';
import {createOrganisationFundedRewards} from '../node/organisation-quest-rewards.mjs';
import {PostbankService} from '../node/postbank-service.mjs';import {BANK_VERSION} from '../node/postbank-catalogue.mjs';import {OFFICIAL_ACCOUNT} from '../node/official-account.mjs';
test('one consenting faith community pays Reputation, small Personal XP and P&O office DM once through the existing quest claim',async()=>{
 const f=await clanFaithFixture();try{
  f.db.sqlite.exec("ALTER TABLE site_accounts ADD COLUMN password_salt TEXT;ALTER TABLE site_accounts ADD COLUMN created_at BIGINT;ALTER TABLE site_game_links ADD COLUMN minecraft_name TEXT;ALTER TABLE site_game_links ADD COLUMN linked_at BIGINT;CREATE TABLE site_game_identities(minecraft_uuid TEXT PRIMARY KEY,first_linked_at BIGINT,last_name TEXT);CREATE TABLE account_audit(id TEXT PRIMARY KEY,actor_id TEXT,action TEXT,details TEXT,created_at BIGINT);");
  await initializeSystemCharacters(f.db);await createSystemCharacters(f.db,f.keys,{clock:f.clock,authorizeOperator:async()=>true}).provision(f.people.Owner,'stilgar');
  await initializeProgression(f.db);await ensureProgressionPolicy(f.db,f.keys,{clock:f.clock});await ensurePOLProgressionPolicy(f.db,f.keys,{clock:f.clock});await ensureFaithQuestPolicy(f.db,f.keys,{clock:f.clock});await initializePOLActivityEvents(f.db);f.db.polActivityEventsEnabled=true;
  await f.db.query('UPDATE site_game_links SET minecraft_uuid=? WHERE user_id=?',[randomUUID(),f.people.Owner.id]);
  const runtime=createPOLProgressionRuntime(f.db,f.keys,{clock:f.clock}),id='POL-FAITH-CHURCH-01',offer=f.offer();await f.service.offer(f.people.Owner,offer);await runtime.collect(f.people.Owner);
  assert.equal((await runtime.quests.list(f.people.Owner)).quests.find(q=>q.id===id).canClaim,false);
  await f.service.reply(f.people.Other,f.reply(offer.requestId));await runtime.collect(f.people.Owner);const quest=(await runtime.quests.list(f.people.Owner)).quests.find(q=>q.id===id);assert.equal(quest.canClaim,true);
  const before=(await f.pol.first('SELECT total_xp FROM jarvis_progression_accounts WHERE account_id=?',[f.people.Owner.id])).total_xp,claim={definitionId:id,revision:quest.revision,requestId:randomUUID()};await runtime.quests.claim(f.people.Owner,claim);assert.equal((await runtime.quests.claim(f.people.Owner,claim)).replayed,true);
  assert.equal((await f.pol.first('SELECT total_xp FROM jarvis_progression_accounts WHERE account_id=?',[f.people.Owner.id])).total_xp,before+150);assert.equal((await f.db.first('SELECT total_xp FROM jarvis_progression_accounts WHERE account_id=?',[f.people.Owner.id])).total_xp,20);
  await f.db.query("INSERT INTO site_accounts(id,username,display_name,role,password_hash) VALUES(?,?,?,'official_account','hash')",[OFFICIAL_ACCOUNT.id,OFFICIAL_ACCOUNT.username,'DuneRealms']);
  const entity={id:randomUUID(),kind:'office',key:'leader:muad_dib',name:'Church of Muad’Dib',canView:true,canActivate:true,canPay:false};await new PostbankService(f.db,async()=>({entities:[entity],readAdmin:false,manageAdmin:false})).activate(f.people.Owner,{entityId:entity.id,packageKey:'pb_civic',termsVersion:BANK_VERSION,accepted:true,requestId:randomUUID()});
  await f.db.query("INSERT INTO pb_accounts(system_key,type_code,display_name,balance_minor,reserved_minor,state,created_at) VALUES('sys_payroll_po','979','P&O',0,0,'active',1)");
  const worker=createOrganisationFundedRewards(f.db,f.db,f.keys,{clock:f.clock,verifyStorage:async()=>null});assert.equal((await worker.drain()).results[0].state,'paid');assert.equal((await worker.drain()).attempted,0);assert.equal((await f.db.first('SELECT amount_minor FROM pb_orders')).amount_minor,12500);assert.equal((await f.db.first('SELECT recipient_key FROM pb_organisation_quest_rewards')).recipient_key,'leader:muad_dib');
 }finally{f.db.close();}
});
