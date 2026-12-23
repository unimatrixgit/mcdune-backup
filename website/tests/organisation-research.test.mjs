import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {companyFixture} from './company-deed-fixture.mjs';
import {initializeProgression} from '../node/progression-schema.mjs';
import {initializePOLProgression,createPOLProgression} from '../node/progression-pol.mjs';
import {GAME_ORGANISATION_SCHEMA} from '../node/game-organisations.mjs';
import {createGameResearch,researchDefinitions,researchEvidence,researchAuthority,researchClaims,authorizeResearchClaim,validateResearchDesign} from '../node/organisation-research.mjs';
import {awardResearch,researchRecipient,createResearchFundedRewards} from '../node/organisation-research-rewards.mjs';
import {BankFixture} from './postbank-fixture.mjs';import {PostbankService} from '../node/postbank-service.mjs';import {BANK_VERSION} from '../node/postbank-catalogue.mjs';
import {createOrganisationFundedRewards} from '../node/organisation-quest-rewards.mjs';
import {OFFICIAL_ACCOUNT} from '../node/official-account.mjs';
import {researchNode,researchId,researchUnlocked} from '../control-panel/public/organisation-research-policy.mjs';
import {defaultItemDesign} from '../control-panel/public/item-design-model.mjs';
import {supplyDefinition,researchSupplyDefinitions} from '../node/research-supplies.mjs';
import {createGameRefits} from '../node/organisation-refits.mjs';
async function fixture({supplies=false}={}){
 const f=await companyFixture(),company=await f.create(),actor=f.people.Owner,owner={kind:'company',id:company,label:'Test Enterprise'};let now=2000;
 await initializeProgression(f.db);await initializePOLProgression(f.db);await f.db.query(GAME_ORGANISATION_SCHEMA);f.db.organisationResearchEnabled=true;
 f.db.researchSuppliesEnabled=supplies;
 await f.db.query('ALTER TABLE political_office_terms ADD COLUMN id TEXT');await f.db.query('ALTER TABLE political_office_terms ADD COLUMN kind TEXT');
 for(const prefix of ['jarvis_','jarvis_pol_'])await f.db.query(`INSERT INTO ${prefix}progression_seasons(season_id,starts_at,ends_at,level_cap,curve_base,state) VALUES('S01',0,99999999,0,25,'active')`);
 const uuid=randomUUID();await f.db.query('UPDATE site_game_links SET minecraft_uuid=? WHERE user_id=?',[uuid,actor.id]);
 const definitions=[...researchDefinitions(owner),...(supplies?['TM','TQ'].map(type=>supplyDefinition(owner,type,1)):[])],observer={},clock=()=>now,issuer={keyId:randomUUID(),username:'gurney_halleck',id:actor.id};
 const engine=createPOLProgression(f.db,f.keys,{definitions,clock,authorizePlayer:async a=>a.id===actor.id,resolvePlayer:async()=>actor,authorizeObservation:async a=>a===observer,verifyAcquisition:async()=>false,authorizeIssuer:async()=>issuer,authorizeClaim:(a,d,tx)=>authorizeResearchClaim(f.db,tx,a,d,{clock}),resolveAward:(a,d,tx,award)=>awardResearch(tx,a,d,award,{clock})});
 const native=createGameResearch(f.db,f.keys,{clock}),input=d=>({uuid,definitionId:d.id,requestId:randomUUID(),npcUuid:randomUUID(),server:'caladan'});
 async function submit(d){const permit=await native.prepare(actor,input(d));await native.record({eventId:permit.requestId,uuid,server:'caladan',kind:'research_submitted',occurredAt:now});await engine.observe(observer,{accountId:actor.id,seasonId:'S01',metric:d.metric,value:1,eventId:permit.requestId,source:'verified-native-research'});return permit;}
 return{...f,company,actor,owner,uuid,definitions,engine,native,input,submit,clock,advance:ms=>now+=ms};
}
test('research has all fifteen marks and five ordinary qualities, exact prerequisites and bounded samples',()=>{
 const owner={kind:'clan',id:randomUUID(),label:'Clan'},d=researchDefinitions(owner);assert.equal(d.length,20);assert.equal(d.filter(n=>n.kind==='mark').length,15);
 assert.equal(d.filter(n=>n.kind==='quality').length,5);assert(d.every(n=>n.id.length<=64&&n.verifiedOnly&&n.samples.every(s=>s.quantity>=8&&s.quantity<=64)));assert.equal(d.find(n=>n.kind==='mark'&&n.tier===14).reputationLevel,28);
 const claimed=new Set(d.map(n=>n.id));assert(researchUnlocked({quality:'legendary',equipmentMark:14},claimed,owner));assert(!researchUnlocked({quality:'mythic',equipmentMark:14},claimed,owner));assert(!researchUnlocked({quality:'common',equipmentMark:0},new Set(),owner));
 assert(!researchUnlocked({quality:'common',equipmentMark:0},claimed,{...owner,id:randomUUID()}));assert.equal(researchRecipient({kind:'politics',id:'atreides'}).id,'leader:atreides');
});

test('upgrade templates reuse verified research, remain organisation-bound and advance only after claim',async()=>{
 const f=await fixture({supplies:true});try{
  const token=f.definitions.find(d=>d.tokenId==='dr_mark_upgrade');
  await assert.rejects(f.native.prepare(f.actor,f.input(token)),/preceding/);
  for(const tier of [0,1]){const d=f.definitions.find(d=>d.kind==='mark'&&d.tier===tier);await f.engine.start(f.actor,{definitionId:d.id});await f.submit(d);await f.engine.claim(f.actor,{definitionId:d.id,revision:1,requestId:randomUUID()});f.advance(3600001);}
  await f.engine.start(f.actor,{definitionId:token.id});const a=await f.native.prepare(f.actor,f.input(token)),b=await f.native.prepare(f.actor,f.input(token));
  assert.equal(a.requestId,b.requestId);assert.equal(a.tokenId,'dr_mark_upgrade');assert.equal(a.tokenDefinition.design.itemClass,'resource');assert.deepEqual(a.samples,[{material:'iron_ingot',quantity:8}]);
  assert.equal((await researchSupplyDefinitions(f.db,f.actor,f.owner)).find(d=>d.tokenId===a.tokenId).tier,1);
  await f.submit(token);const claim={definitionId:token.id,revision:1,requestId:randomUUID()};await f.engine.claim(f.actor,claim);assert.equal((await f.engine.claim(f.actor,claim)).replayed,true);
  const current=await researchSupplyDefinitions(f.db,f.actor,f.owner,{requestedDefinitionId:token.id});assert(current.some(d=>d.id===token.id));assert(current.some(d=>d.tokenId===a.tokenId&&d.tier===2));
  const changed=await researchSupplyDefinitions(f.db,f.people.Other,{...f.owner,id:randomUUID()});assert(changed.every(d=>d.tier===1));
  assert.equal((await f.native.prepare(f.actor,f.input(token))).requestId,a.requestId);
 }finally{f.db.close();}
});

test('physical refit authorization requires current research, identity and role; a prepared key is not a completed item',async()=>{
 const f=await fixture();try{
  const service=createGameRefits(f.db,f.keys,{clock:f.clock}),input={uuid:f.uuid,requestId:randomUUID(),npcUuid:randomUUID(),server:'caladan',owner:{kind:'company',id:f.company},snapshot:{fingerprint:'a'.repeat(64),slot:0,instanceId:null,revision:1,amount:1,kind:'shovel',equipmentMark:1,quality:'uncommon',material:'wooden_shovel',enchantments:{}}};
  await assert.rejects(service.prepare(f.actor,input),/Reputation|research/);
  const wanted=f.definitions.filter(d=>d.kind==='mark'&&d.tier<=2||d.kind==='quality'&&d.tier<=1);
  for(const d of wanted){await f.engine.start(f.actor,{definitionId:d.id});await f.db.query('UPDATE jarvis_pol_progression_accounts SET level_no=100,total_xp=10000000 WHERE account_id=?',[f.actor.id]);await f.submit(d);await f.engine.claim(f.actor,{definitionId:d.id,revision:1,requestId:randomUUID()});f.advance(3600001);}
  const a=await service.prepare(f.actor,input),b=await service.prepare(f.actor,input);assert.deepEqual(b,a);assert.equal(a.plan.output.instanceId,input.requestId+':0');assert.equal(a.plan.output.equipmentMark,2);assert.equal(a.plan.output.organisationGear.id,f.company);assert.equal(a.plan.output.revision,2);assert.deepEqual(a.plan.consume.templates,[{id:'dr_mark_upgrade',amount:1}]);
  assert.equal((await f.db.first('SELECT state FROM jarvis_game_organisation_actions WHERE request_id=?',[input.requestId])).state,'prepared');
  await assert.rejects(service.prepare(f.actor,{...input,snapshot:{...input.snapshot,fingerprint:'b'.repeat(64)}}),/changed|expired/);
  f.advance(30001);await assert.rejects(service.prepare(f.actor,input),/expired/);
  await f.db.query('UPDATE site_company_deeds SET owner_account_id=? WHERE company_id=?',[f.people.Other.id,f.company]);await assert.rejects(service.prepare(f.actor,{...input,requestId:randomUUID()}),/authority/);
 }finally{f.db.close();}
});
test('prepared research is not progress; actual receipt, claim and both XP ledgers are once-only',async()=>{
 const f=await fixture();try{const d=f.definitions[0];await f.engine.start(f.actor,{definitionId:d.id});const a=await f.native.prepare(f.actor,f.input(d)),b=await f.native.prepare(f.actor,f.input(d));assert.equal(a.requestId,b.requestId);assert.equal((await researchEvidence(f.db,f.actor.id)).totals.size,0);
 await assert.rejects(f.engine.claim(f.actor,{definitionId:d.id,revision:1,requestId:randomUUID()}),/not complete/);
 await assert.rejects(f.native.record({eventId:a.requestId,uuid:randomUUID(),server:'caladan',kind:'research_submitted',occurredAt:f.clock()}),/instruction/);
 await f.submit(d);const request={definitionId:d.id,revision:1,requestId:randomUUID()};await f.engine.claim(f.actor,request);assert.equal((await f.engine.claim(f.actor,request)).replayed,true);
 assert.equal((await f.db.first('SELECT total_xp FROM jarvis_pol_progression_accounts WHERE account_id=?',[f.actor.id])).total_xp,25);assert.equal((await f.db.first('SELECT total_xp FROM jarvis_progression_accounts WHERE account_id=?',[f.actor.id])).total_xp,5);
 const job=await f.db.first('SELECT payload_json FROM jarvis_pol_quest_reward_jobs');assert.equal(JSON.parse(job.payload_json).owner.id,f.company);assert.equal(JSON.parse(job.payload_json).amountMinor,1000);
 assert.equal((await researchClaims(f.db,f.people.Other.id)).size,0);
 }finally{f.db.close();}
});
test('reputation, cooldown and live specialist authority cannot be replaced by level-cap completion',async()=>{
 const f=await fixture();try{const mark=f.definitions[0],quality=f.definitions.find(d=>d.kind==='quality');await f.engine.start(f.actor,{definitionId:mark.id});await f.submit(mark);await f.engine.claim(f.actor,{definitionId:mark.id,revision:1,requestId:randomUUID()});
 await assert.rejects(f.native.prepare(f.actor,f.input(f.definitions.find(d=>d.kind==='mark'&&d.tier===14))),/Reputation level/);
 await f.engine.start(f.actor,{definitionId:quality.id});await f.submit(quality);await assert.rejects(f.engine.claim(f.actor,{definitionId:quality.id,revision:1,requestId:randomUUID()}),/cooldown/);
 f.advance(3600001);await f.engine.claim(f.actor,{definitionId:quality.id,revision:1,requestId:randomUUID()});
 const kit={owner:f.owner,items:[{design:defaultItemDesign('dr_s1_common_mk0_helmet')}]};await validateResearchDesign(f.db,f.db,f.actor,kit);
 await assert.rejects(validateResearchDesign(f.db,f.db,f.actor,{...kit,items:[{design:defaultItemDesign('dr_s1_legendary_mk14_helmet')}]}),/research/);
 await f.db.query('INSERT INTO site_company_members(company_id,user_id,joined_at) VALUES(?,?,?)',[f.company,f.people.Other.id,2000]);await f.db.query('UPDATE site_company_deeds SET owner_account_id=? WHERE company_id=?',[f.people.Other.id,f.company]);assert.equal(await researchAuthority(f.db,f.db,f.actor,f.owner),false);await assert.rejects(validateResearchDesign(f.db,f.db,f.actor,kit),/authority/);
 }finally{f.db.close();}
});
test('legacy research DM retains its original organisation account and treasury settlement',async()=>{
 const f=await fixture(),bank=new BankFixture();try{const d=f.definitions[0];await f.engine.start(f.actor,{definitionId:d.id});await f.submit(d);await f.engine.claim(f.actor,{definitionId:d.id,revision:1,requestId:randomUUID()});
 const job=await f.db.first('SELECT key_id,payload_json FROM jarvis_pol_quest_reward_jobs'),legacy=JSON.stringify({...JSON.parse(job.payload_json),schema:'organisation-research-funded-v1'});await f.db.query('UPDATE jarvis_pol_quest_reward_jobs SET payload_json=? WHERE key_id=?',[legacy,job.key_id]);await f.db.query('UPDATE jarvis_pol_quest_claims SET reward_json=? WHERE key_id=?',[legacy,job.key_id]);
 const worker=createResearchFundedRewards(f.db,bank,{clock:f.clock});assert.equal((await worker.drain()).results[0].state,'awaiting-funding-or-review');assert.equal((await bank.first('SELECT COUNT(*) n FROM pb_orders')).n,0);
 const entity={id:randomUUID(),kind:'company',key:f.company,name:'Test Enterprise',canView:true,canActivate:true,canPay:false};await new PostbankService(bank,async()=>({entities:[entity],readAdmin:false,manageAdmin:false})).activate(f.actor,{entityId:entity.id,packageKey:'pb_connect',termsVersion:BANK_VERSION,accepted:true,requestId:randomUUID()});
 await bank.query("INSERT INTO pb_accounts(system_key,type_code,display_name,balance_minor,reserved_minor,state,created_at) VALUES('sys_web_treasury','979','Treasury',10000,0,'active',1)");
 assert.equal((await worker.drain()).results[0].state,'paid');assert.equal((await worker.drain()).attempted,0);const order=await bank.first("SELECT * FROM pb_orders WHERE memo LIKE 'Research reward %'");assert.equal(order.amount_minor,1000);const recipient=await bank.first('SELECT c.entity_id FROM pb_accounts a JOIN pb_clients c ON c.client_number=a.client_number WHERE a.id=?',[order.target_id]);assert.equal(recipient.entity_id,entity.id);
 }finally{f.db.close();bank.close();}
});

test('new Basic research rewards use P&O and the current legal owner, atomically and once only',async()=>{
 const f=await fixture();try{
  await f.db.query("INSERT INTO site_accounts(id,username,display_name,role,password_hash) VALUES(?,?,?,'official_account','hash')",[OFFICIAL_ACCOUNT.id,OFFICIAL_ACCOUNT.username,'DuneRealms']);
  const d=f.definitions[0];await f.engine.start(f.actor,{definitionId:d.id});await f.submit(d);await f.engine.claim(f.actor,{definitionId:d.id,revision:1,requestId:randomUUID()});
  const worker=createOrganisationFundedRewards(f.db,f.db,f.keys,{clock:f.clock,verifyStorage:async()=>null});
  assert.equal((await worker.drain()).results[0].state,'awaiting-account-or-review');assert.equal((await f.db.first('SELECT COUNT(*) n FROM pb_orders')).n,0);
  await f.db.query('INSERT INTO site_company_members(company_id,user_id,joined_at) VALUES(?,?,?)',[f.company,f.people.Other.id,f.clock()]);await f.db.query('UPDATE site_company_deeds SET owner_account_id=? WHERE company_id=?',[f.people.Other.id,f.company]);
  const entity={id:randomUUID(),kind:'person',key:f.people.Other.id,name:'New legal owner',canView:true,canActivate:true,canPay:false};
  await new PostbankService(f.db,async()=>({entities:[entity],readAdmin:false,manageAdmin:false})).activate(f.people.Other,{entityId:entity.id,packageKey:'pb_start',termsVersion:BANK_VERSION,accepted:true,requestId:randomUUID()});
  await f.db.query("INSERT INTO pb_accounts(system_key,type_code,display_name,balance_minor,reserved_minor,state,created_at) VALUES('sys_payroll_po','979','P&O',0,0,'active',1)");
  f.db.sqlite.exec("CREATE TRIGGER reward_journal_failure BEFORE INSERT ON pb_organisation_quest_rewards BEGIN SELECT RAISE(ABORT,'journal failure');END");assert.equal((await worker.drain()).results[0].state,'awaiting-account-or-review');assert.equal((await f.db.first('SELECT COUNT(*) n FROM pb_orders')).n,0);assert.equal((await f.db.first("SELECT balance_minor FROM pb_accounts WHERE system_key='sys_payroll_po'")).balance_minor,0);f.db.sqlite.exec('DROP TRIGGER reward_journal_failure');
  assert.equal((await worker.drain()).results[0].state,'paid');assert.equal((await worker.drain()).attempted,0);
  const receipt=await f.db.first('SELECT * FROM pb_organisation_quest_rewards');assert.equal(receipt.recipient_kind,'person');assert.equal(receipt.recipient_key,f.people.Other.id);assert.equal(receipt.basic_fallback,1);
  assert.equal((await f.db.first("SELECT balance_minor FROM pb_accounts WHERE system_key='sys_payroll_po'")).balance_minor,-1000);assert.equal((await f.db.first('SELECT SUM(amount_minor) n FROM pb_entries')).n,0);
 }finally{f.db.close();}
});
