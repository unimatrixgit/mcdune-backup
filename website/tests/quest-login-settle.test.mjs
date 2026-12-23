import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {companyFixture} from './company-deed-fixture.mjs';import {initializeProgression} from '../node/progression-schema.mjs';import {createQuestProgression} from '../node/progression-quests.mjs';
const definitions=[
 {id:'S1-TEST-01',title:'First objective',branch:'a',season:'S01',metric:'first',target:1,requires:[],requiresAny:[],revision:1,optional:false},
 {id:'S1-TEST-02',title:'Hard objective',branch:'a',season:'S01',metric:'hard',target:1000,requires:['S1-TEST-01'],requiresAny:[],revision:1,optional:false},
 {id:'S1-TEST-03',title:'Side objective',branch:'i',season:'S01',metric:'side',target:1,requires:[],requiresAny:[],revision:1,optional:true},
 {id:'S1-TEST-04',title:'Repeatable chore',branch:'i',season:'S01',metric:'chore',target:1,requires:[],requiresAny:[],revision:1,optional:true,repeatable:true,cooldownMs:1000,cooldownGroup:'CHORE'}
];
async function fixture(){const f=await companyFixture();await initializeProgression(f.db);
 await f.db.query("INSERT INTO jarvis_progression_seasons(season_id,starts_at,ends_at,level_cap,curve_base,state) VALUES('S01',0,5000,3,25,'active')");
 for(const [i,d] of definitions.entries())await f.db.query('INSERT INTO jarvis_quest_config(definition_id,revision,xp,reward_json,updated_by,updated_at) VALUES(?,1,?,NULL,?,0)',[d.id,i===0?50:25,f.people.Owner.id]);
 const token={},service=createQuestProgression(f.db,f.keys,{definitions,clock:()=>2000,authorizePlayer:async a=>a.id===f.people.Member.id,authorizeObservation:async a=>a===token,verifyAcquisition:async a=>a===token,resolvePlayer:async id=>id===f.people.Member.id?f.people.Member:null});
 const observe=(metric,value)=>service.observe(token,{accountId:f.people.Member.id,seasonId:'S01',metric,value,eventId:randomUUID(),source:'verified-test'});
 return {...f,service,observe,me:f.people.Member};
}
const xp=async f=>Number((await f.db.first('SELECT total_xp FROM jarvis_progression_accounts WHERE account_id=?',[f.me.id]))?.total_xp||0);
test('quests finished while offline are paid once on the next login and a repeat sweep pays nothing',async()=>{
 const f=await fixture();try{
  await f.observe('first',1);await f.observe('side',1);
  const result=await f.service.settleCompleted(f.me);
  assert.deepEqual(result.settled.map(q=>q.id).sort(),['S1-TEST-01','S1-TEST-03']);assert.equal(result.failed,0);assert.equal(await xp(f),100);
  const again=await f.service.settleCompleted(f.me);assert.deepEqual(again.settled,[]);assert.equal(await xp(f),100);
  assert.equal((await f.db.query('SELECT key_id FROM jarvis_quest_claims')).length,2);
 }finally{f.db.close();}
});
test('a finished quest chain is settled in one sweep and the unfinished successor is never paid',async()=>{
 const f=await fixture();try{
  await f.observe('first',1);await f.observe('hard',1000);
  assert.deepEqual((await f.service.settleCompleted(f.me)).settled.map(q=>q.id),['S1-TEST-01','S1-TEST-02']);
  assert.equal(await xp(f),75);
 }finally{f.db.close();}
});
test('the XP-cap bypass never pays a quest whose objective was not met',async()=>{
 const f=await fixture();try{
  await f.observe('side',1);await f.service.claim(f.me,{definitionId:'S1-TEST-03',revision:1,requestId:randomUUID()});
  await f.observe('first',1);await f.service.claim(f.me,{definitionId:'S1-TEST-01',revision:1,requestId:randomUUID()});
  const before=await xp(f),view=await f.service.list(f.me),hard=view.quests.find(q=>q.id==='S1-TEST-02');
  assert.equal(hard.canClaim,true);assert.equal(hard.progress,0);
  assert.deepEqual((await f.service.settleCompleted(f.me)).settled,[]);assert.equal(await xp(f),before);
  assert.equal(view.quests.find(q=>q.id==='S1-TEST-02').state==='claimed',false);
 }finally{f.db.close();}
});
test('repeatable quests stay manual and an unlinked caller is rejected',async()=>{
 const f=await fixture();try{
  await f.observe('chore',1);assert.deepEqual((await f.service.settleCompleted(f.me)).settled,[]);
  await assert.rejects(f.service.settleCompleted({id:randomUUID()}),/identity/);
 }finally{f.db.close();}
});
