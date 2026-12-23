import test from 'node:test';
import assert from 'node:assert/strict';
import {companyFixture} from './company-deed-fixture.mjs';
import {initializeProgression} from '../node/progression-schema.mjs';
import {ensureProgressionPolicy,sixMonthsAfter} from '../node/progression-policy.mjs';
import {QUEST_DEFINITIONS} from '../node/progression-definitions.mjs';

test('season installation is recorded once and preserves an existing reward configuration',async()=>{
 const f=await companyFixture();try{
  await initializeProgression(f.db);const definition=QUEST_DEFINITIONS[0];
  await f.db.query('INSERT INTO jarvis_quest_config(definition_id,revision,xp,reward_json,updated_by,updated_at) VALUES(?,8,777,NULL,?,0)',[definition.id,f.people.Owner.id]);
  await ensureProgressionPolicy(f.db,f.keys,{clock:()=>Date.UTC(2026,10,18)});
  const config=await f.db.first('SELECT revision,xp FROM jarvis_quest_config WHERE definition_id=?',[definition.id]);assert.deepEqual({...config},{revision:8,xp:777});
  assert.equal((await f.db.query('SELECT definition_id FROM jarvis_quest_config')).length,QUEST_DEFINITIONS.length);
  assert.equal((await ensureProgressionPolicy(f.db,f.keys)).replayed,true);
  assert.equal((await f.db.query("SELECT id FROM jarvis_progression_history WHERE action='policy-configured'")).length,1);
 }finally{f.db.close();}
});
test('six month seasons clamp month ends without overflowing into another month',()=>{
 assert.equal(new Date(sixMonthsAfter(Date.UTC(2026,7,31,15))).toISOString(),'2027-02-28T15:00:00.000Z');
 assert.equal(new Date(sixMonthsAfter(Date.UTC(2027,7,31))).toISOString(),'2028-02-29T00:00:00.000Z');
});
