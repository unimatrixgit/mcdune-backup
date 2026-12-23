import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {companyFixture} from './company-deed-fixture.mjs';import {initializeProgression} from '../node/progression-schema.mjs';import {createQuestProgression} from '../node/progression-quests.mjs';
const definitions=[
 {id:'S1-TEST-01',title:'First objective',branch:'a',season:'S01',metric:'first',target:1,requires:[],requiresAny:[],revision:1,optional:false},
 {id:'S1-TEST-02',title:'Hard objective',branch:'a',season:'S01',metric:'hard',target:1000,requires:['S1-TEST-01'],requiresAny:[],revision:1,optional:false},
 {id:'S1-TEST-03',title:'Side objective',branch:'i',season:'S01',metric:'side',target:1,requires:[],requiresAny:[],revision:1,optional:true},
 {id:'S1-TEST-04',title:'Unfinished side objective',branch:'i',season:'S01',metric:'other',target:100,requires:[],requiresAny:[],revision:1,optional:true}
];
async function fixture({questDefinitions=definitions}={}){const f=await companyFixture();await initializeProgression(f.db);
 await f.db.query("INSERT INTO jarvis_progression_seasons(season_id,starts_at,ends_at,level_cap,curve_base,state) VALUES('S01',0,5000,3,25,'active')");
 for(const [i,d]of questDefinitions.entries())await f.db.query('INSERT INTO jarvis_quest_config(definition_id,revision,xp,reward_json,updated_by,updated_at) VALUES(?,1,?,NULL,?,0)',[d.id,i===0?50:25,f.people.Owner.id]);
 let failStarts=false;const keys={...f.keys,issue:async input=>{if(failStarts&&input.scopeId.endsWith(':S1-TEST-02'))throw Error('Temporary next-key failure');return f.keys.issue(input);}};
 const token={},service=createQuestProgression(f.db,keys,{definitions:questDefinitions,clock:()=>2000,authorizePlayer:async actor=>actor.id===f.people.Member.id,authorizeObservation:async actor=>actor===token,verifyAcquisition:async actor=>actor===token,resolvePlayer:async id=>id===f.people.Member.id?f.people.Member:null});
 const observe=(metric,value,eventId=randomUUID())=>service.observe(token,{accountId:f.people.Member.id,seasonId:'S01',metric,value,eventId,source:'verified-test'});
 return {...f,service,observe,failNextStarts:value=>{failStarts=value;}};
}
test('verified quest counters are idempotent, prerequisite-bound and cannot be supplied by players',async()=>{
 const f=await fixture();try{
 await assert.rejects(f.service.start(f.people.Member,{definitionId:'S1-TEST-02'}),/prerequisites/);
 await assert.rejects(f.service.observe(f.people.Member,{accountId:f.people.Member.id,seasonId:'S01',metric:'first',value:1,eventId:'forged',source:'browser'}),/authority/);
 const eventId=randomUUID();await f.observe('first',1,eventId);assert.equal((await f.observe('first',1,eventId)).replayed,true);
 await assert.rejects(f.observe('first',2,eventId),/conflict/);
 const claim={definitionId:'S1-TEST-01',revision:1,requestId:randomUUID()};await f.service.claim(f.people.Member,claim);assert.equal((await f.service.claim(f.people.Member,claim)).replayed,true);
 assert.equal((await f.db.first('SELECT total_xp FROM jarvis_progression_accounts WHERE account_id=?',[f.people.Member.id])).total_xp,50);
 assert.equal((await f.service.list(f.people.Member)).quests.find(q=>q.id==='S1-TEST-02').canStart,true);
 }finally{f.db.close();}
});
test('optional double XP can trigger every remaining mandatory reward without completing optionals or inventing gameplay facts',async()=>{
 const f=await fixture();try{
 await f.observe('side',1);await f.service.claim(f.people.Member,{definitionId:'S1-TEST-03',revision:1,requestId:randomUUID()});
 await f.observe('first',1);await f.service.claim(f.people.Member,{definitionId:'S1-TEST-01',revision:1,requestId:randomUUID()});
 assert.deepEqual(await f.service.processCompletions(),{completed:1,failed:0});
 const view=await f.service.list(f.people.Member);assert.equal(view.quests.find(q=>q.id==='S1-TEST-02').state,'claimed');assert.equal(view.quests.find(q=>q.id==='S1-TEST-04').state,'not-started');
 assert.equal(view.profile.totalXP,125);assert.equal(view.profile.effectiveXP,75);assert.equal(view.profile.reserveXP,50);
 assert.equal(await f.db.first("SELECT quantity FROM jarvis_progression_facts WHERE metric='hard'"),null);
 assert.deepEqual(await f.service.processCompletions(),{completed:0,failed:0});
 assert.equal((await f.db.query('SELECT key_id FROM jarvis_quest_claims')).length,3);
 }finally{f.db.close();}
});
test('changed reward revisions fail before XP or reward delivery is committed',async()=>{
 const f=await fixture();try{await f.observe('first',1);
 await assert.rejects(f.service.claim(f.people.Member,{definitionId:'S1-TEST-01',revision:2,requestId:randomUUID()}),/changed/);
 assert.equal((await f.db.query('SELECT key_id FROM jarvis_quest_claims')).length,0);assert.equal((await f.db.query('SELECT key_id FROM jarvis_quest_reward_jobs')).length,0);
 assert.equal((await f.db.first('SELECT total_xp FROM jarvis_progression_accounts WHERE account_id=?',[f.people.Member.id])).total_xp,0);
 }finally{f.db.close();}
});


test('claim starts the unique direct successor without rewarding or inventing its objective',async()=>{
 const f=await fixture();try{
  await f.observe('first',1);const input={definitionId:'S1-TEST-01',revision:1,requestId:randomUUID()};
  const result=await f.service.claim(f.people.Member,input);assert.equal(result.autoNext.nextQuestId,'S1-TEST-02');assert.equal(result.autoNext.started,1);
  const next=(await f.service.list(f.people.Member)).quests.find(q=>q.id==='S1-TEST-02');assert.equal(next.state,'active');assert.ok(next.keyId);assert.equal(next.progress,0);
  assert.equal((await f.db.query('SELECT * FROM jarvis_quest_claims')).length,1);assert.equal((await f.db.first('SELECT total_xp FROM jarvis_progression_accounts WHERE account_id=?',[f.people.Member.id])).total_xp,50);
  await f.service.claim(f.people.Member,input);assert.equal((await f.db.query('SELECT * FROM jarvis_quest_states')).length,2);assert.equal((await f.db.query('SELECT * FROM jarvis_quest_claims')).length,1);
 }finally{f.db.close();}
});

test('quest forks remain choices and unrelated branches are not auto-started',async()=>{
 const fork={...definitions[1],id:'S1-TEST-05',metric:'fork'},other={...definitions[1],id:'S1-TEST-06',branch:'other',metric:'other-branch'};
 const f=await fixture({questDefinitions:[...definitions,fork,other]});try{
  await f.observe('first',1);const result=await f.service.claim(f.people.Member,{definitionId:'S1-TEST-01',revision:1,requestId:randomUUID()});
  assert.deepEqual(result.autoNext.choices,['S1-TEST-02','S1-TEST-05']);assert.equal(result.autoNext.started,0);
  for(const id of ['S1-TEST-02','S1-TEST-05','S1-TEST-06'])assert.equal((await f.service.list(f.people.Member)).quests.find(q=>q.id===id).keyId,null);
 }finally{f.db.close();}
});

test('all predecessors remain required and queued successors retry without replaying rewards',async()=>{
 const questDefinitions=definitions.map(d=>d.id==='S1-TEST-02'?{...d,requires:['S1-TEST-01','S1-TEST-03']}:d);
 const f=await fixture({questDefinitions});try{
  await f.db.query('UPDATE jarvis_progression_seasons SET level_cap=0');await f.observe('first',1);
  const result=await f.service.claim(f.people.Member,{definitionId:'S1-TEST-01',revision:1,requestId:randomUUID()});assert.equal(result.autoNext.pending,true);
  assert.equal((await f.service.list(f.people.Member)).quests.find(q=>q.id==='S1-TEST-02').keyId,null);
  await f.observe('side',1);await f.service.claim(f.people.Member,{definitionId:'S1-TEST-03',revision:1,requestId:randomUUID()});
  await f.service.processCompletions({accountId:f.people.Member.id});assert.equal((await f.service.list(f.people.Member)).quests.find(q=>q.id==='S1-TEST-02').state,'active');
  assert.equal((await f.db.query('SELECT * FROM jarvis_quest_claims')).length,2);
 }finally{f.db.close();}
});

test('next-key issuance failure preserves a successful reward and retries from durable outbox',async()=>{
 const f=await fixture();try{
  f.failNextStarts(true);await f.observe('first',1);const result=await f.service.claim(f.people.Member,{definitionId:'S1-TEST-01',revision:1,requestId:randomUUID()});assert.equal(result.autoNext.pending,true);
  assert.equal((await f.db.query('SELECT * FROM jarvis_quest_claims')).length,1);assert.equal((await f.db.first('SELECT total_xp FROM jarvis_progression_accounts WHERE account_id=?',[f.people.Member.id])).total_xp,50);
  f.failNextStarts(false);assert.deepEqual(await f.service.processCompletions({accountId:f.people.Member.id}),{completed:0,failed:0});
  assert.equal((await f.service.list(f.people.Member)).quests.find(q=>q.id==='S1-TEST-02').state,'active');await f.service.processCompletions({accountId:f.people.Member.id});
  assert.equal((await f.db.query('SELECT * FROM jarvis_quest_states')).length,2);assert.equal((await f.db.query('SELECT * FROM jarvis_quest_claims')).length,1);
 }finally{f.db.close();}
});

test('twenty blocked predecessor jobs cannot starve a later eligible retry',async()=>{
 const blocked=Array.from({length:20},(_,i)=>[
  {...definitions[0],id:`S1-BLOCK-${i}`,branch:`blocked-${i}`,metric:`blocked-${i}`,optional:true},
  {...definitions[1],id:`S1-CHILD-${i}`,branch:`blocked-${i}`,metric:`child-${i}`,requires:[`S1-BLOCK-${i}`,'S1-TEST-03'],optional:true}
 ]).flat();
 const f=await fixture({questDefinitions:[...definitions,...blocked]});try{
  await f.db.query('UPDATE jarvis_progression_seasons SET level_cap=0');
  for(let i=0;i<20;i++){
   await f.observe(`blocked-${i}`,1);
   await f.service.claim(f.people.Member,{definitionId:`S1-BLOCK-${i}`,revision:1,requestId:randomUUID()});
  }
  f.failNextStarts(true);await f.observe('first',1);
  await f.service.claim(f.people.Member,{definitionId:'S1-TEST-01',revision:1,requestId:randomUUID()});f.failNextStarts(false);
  const jobs=await f.db.query("SELECT * FROM jarvis_progression_outbox WHERE purpose LIKE 'quest-next:%'");assert.equal(jobs.length,21);
  for(const job of jobs)await f.db.query("UPDATE jarvis_progression_outbox SET state='queued',created_at=? WHERE id=?",[JSON.parse(job.payload_json).definitionId==='S1-TEST-01'?2:1,job.id]);
  await f.service.processCompletions();
  assert.equal((await f.service.list(f.people.Member)).quests.find(q=>q.id==='S1-TEST-02').keyId,null);
  assert.equal((await f.db.query("SELECT * FROM jarvis_progression_outbox WHERE state='deferred'")).length,20);
  await f.service.processCompletions();
  assert.equal((await f.service.list(f.people.Member)).quests.find(q=>q.id==='S1-TEST-02').state,'active');
  assert.equal((await f.db.query('SELECT * FROM jarvis_quest_claims')).length,21);
 }finally{f.db.close();}
});
