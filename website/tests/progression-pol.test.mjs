import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {companyFixture} from './company-deed-fixture.mjs';
import {initializeProgression} from '../node/progression-schema.mjs';
import {createQuestProgression} from '../node/progression-quests.mjs';
import {createPOLProgression,initializePOLProgression,polQuestKeys,polProgressionSQL,ensurePOLProgressionPolicy} from '../node/progression-pol.mjs';
import {POL_QUEST_DEFINITIONS} from '../control-panel/public/cp-v2/cp-v2-pol-quest-catalogue.mjs';
async function fixture(){const f=await companyFixture();await initializeProgression(f.db);await initializePOLProgression(f.db);const d=POL_QUEST_DEFINITIONS[0];
 for(const prefix of ['jarvis_','jarvis_pol_']){
 await f.db.query(`INSERT INTO ${prefix}progression_seasons(season_id,starts_at,ends_at,level_cap,curve_base,state) VALUES('S01',0,5000,70,25,'active')`);
 await f.db.query(`INSERT INTO ${prefix}quest_config(definition_id,revision,xp,reward_json,updated_by,updated_at) VALUES(?,1,150,NULL,?,0)`,[d.id,f.people.Owner.id]);
 }
 const observer={},issuerKey=randomUUID(),adapters={authorizeIssuer:async(tx,d)=>({keyId:issuerKey,username:d.issuer}),clock:()=>2000,authorizePlayer:async actor=>actor.id===f.people.Member.id,authorizeObservation:async actor=>actor===observer,verifyAcquisition:async()=>false,resolvePlayer:async id=>id===f.people.Member.id?f.people.Member:null};
 return {...f,d,observer,personal:createQuestProgression(f.db,f.keys,{...adapters,definitions:[d]}),pol:createPOLProgression(f.db,f.keys,adapters)};
}
test('POL reuses the quest engine while preserving personal XP, observations and QST identities',async()=>{const f=await fixture();try{
 const personal=await f.personal.start(f.people.Member,{definitionId:f.d.id}),pol=await f.pol.start(f.people.Member,{definitionId:f.d.id});assert.notEqual(personal.id,pol.id);
 await f.pol.observe(f.observer,{accountId:f.people.Member.id,seasonId:'S01',metric:f.d.metric,value:1,eventId:randomUUID(),source:'verified-test'});
 const request={definitionId:f.d.id,revision:1,requestId:randomUUID()};await f.pol.claim(f.people.Member,request);assert.equal((await f.pol.claim(f.people.Member,request)).replayed,true);
 assert.equal((await f.db.first('SELECT total_xp FROM jarvis_pol_progression_accounts WHERE account_id=?',[f.people.Member.id])).total_xp,150);
 assert.equal((await f.db.first('SELECT total_xp FROM jarvis_progression_accounts WHERE account_id=?',[f.people.Member.id])).total_xp,0);
 assert.equal((await f.db.query('SELECT * FROM jarvis_progression_observations')).length,0);
 assert.equal((await f.db.query('SELECT * FROM jarvis_pol_quest_claims')).length,1);
 await assert.rejects(f.personal.claim(f.people.Member,{...request,requestId:randomUUID()}),/not complete/);
 const raw=(await f.keys.list(f.people.Member.id)).find(k=>k.id===personal.id);
 await assert.rejects(polQuestKeys(f.keys).consume({accountId:f.people.Member.id,keyType:'quest',code:raw.code,targetId:f.people.Member.id,requestId:randomUUID(),apply:async()=>{throw Error('must not execute');}}),/unavailable/);
 }finally{f.db.close();}});
test('namespace mapping is restricted to known progression tables and leaves identity/key stores intact',()=>{
 assert.equal(polProgressionSQL('SELECT * FROM jarvis_progression_accounts JOIN organisation_keys JOIN site_accounts JOIN jarvis_entity_state_events'),'SELECT * FROM jarvis_pol_progression_accounts JOIN organisation_keys JOIN site_accounts JOIN jarvis_entity_state_events');
 assert.ok(POL_QUEST_DEFINITIONS.every(d=>d.verifiedOnly&&d.xpType==='pol'));
});

test('POL objectives never bypass verification when XP reaches the personal season threshold',async()=>{const f=await fixture();try{
 await f.pol.start(f.people.Member,{definitionId:f.d.id});
 await f.db.query('UPDATE jarvis_pol_progression_accounts SET total_xp=60375,effective_xp=60375,level_no=70 WHERE account_id=?',[f.people.Member.id]);
 const q=(await f.pol.list(f.people.Member)).quests.find(q=>q.id===f.d.id);assert.equal(q.canClaim,false);
 assert.equal((await f.db.query('SELECT * FROM jarvis_pol_quest_claims')).length,0);
 await assert.rejects(f.pol.observe(f.people.Member,{accountId:f.people.Member.id,seasonId:'S01',metric:f.d.metric,value:1,eventId:randomUUID(),source:'browser'}),/authority/);
 }finally{f.db.close();}});


test('POL policy is independently keyed, uncapped and preserves personal policy/configuration',async()=>{
 const f=await companyFixture();try{
 const {ensureProgressionPolicy}=await import('../node/progression-policy.mjs');
 await initializeProgression(f.db);await initializePOLProgression(f.db);
 await ensureProgressionPolicy(f.db,f.keys,{clock:()=>2000});await ensurePOLProgressionPolicy(f.db,f.keys,{clock:()=>2000});
 assert.equal((await f.db.first('SELECT level_cap FROM jarvis_progression_seasons')).level_cap,100);
 assert.equal((await f.db.first('SELECT level_cap FROM jarvis_pol_progression_seasons')).level_cap,0);
 assert.equal((await f.db.query('SELECT * FROM jarvis_pol_quest_config')).length,POL_QUEST_DEFINITIONS.filter(d=>!d.faction&&!['bounty-jobs','spice-upgrading','leto-search'].includes(d.branch)).length);
 assert.equal((await ensurePOLProgressionPolicy(f.db,f.keys)).replayed,true);
 assert.equal((await f.db.query("SELECT id FROM organisation_keys WHERE key_type='progression-policy'")).length,2);
 }finally{f.db.close();}
});

test('uncapped POL levels preserve exact integer boundaries and never auto-complete unverified quests',async()=>{
 const {levelForXP}=await import('../node/progression-definitions.mjs');
 for(const level of [1,70,1001,10000,1000000]){const threshold=25*level*(level-1)/2;assert.equal(levelForXP(threshold,{cap:null}),level);if(level>1)assert.equal(levelForXP(threshold-1,{cap:null}),level-1);}
 assert.ok(levelForXP(Number.MAX_SAFE_INTEGER,{base:1,cap:null})>1000000);
 assert.throws(()=>levelForXP(Number.MAX_SAFE_INTEGER+1,{cap:null}),/XP state/);
 const f=await fixture();try{
 await f.db.query('UPDATE jarvis_pol_progression_seasons SET level_cap=0');
 await f.pol.observe(f.observer,{accountId:f.people.Member.id,seasonId:'S01',metric:f.d.metric,value:1,eventId:randomUUID(),source:'verified-test'});
 await f.db.query('UPDATE jarvis_pol_progression_accounts SET total_xp=200000,effective_xp=200000,level_no=127 WHERE account_id=?',[f.people.Member.id]);
 await f.pol.claim(f.people.Member,{definitionId:f.d.id,revision:1,requestId:randomUUID()});
 const view=await f.pol.list(f.people.Member);assert.equal(view.season.levelCap,null);assert.ok(view.profile.level>70);assert.equal(view.profile.reserveXP,0);
 assert.equal((await f.db.query("SELECT * FROM jarvis_pol_progression_outbox WHERE purpose='mandatory-completion'")).length,0);
 assert.equal((await f.db.query('SELECT * FROM jarvis_pol_quest_claims')).length,1);
 }finally{f.db.close();}
});
