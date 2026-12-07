import test from 'node:test';import assert from 'node:assert/strict';import {createHash,randomUUID} from 'node:crypto';
import {systemCharacterFixture} from './system-character-fixture.mjs';
import {createPOLProgressionRuntime} from '../node/progression-pol-runtime.mjs';
import {initializePOLProgression,ensurePOLProgressionPolicy} from '../node/progression-pol.mjs';
import {POL_QUEST_DEFINITIONS} from '../control-panel/public/cp-v2/cp-v2-pol-quest-catalogue.mjs';
import {createMemberProfiles} from '../node/member-profiles.mjs';

test('POL issuance binds a current SYS-ID; only trusted observations permit claims',async()=>{
 const f=await systemCharacterFixture();try{
 const issuer=await f.characters.provision(f.people.Owner,'thufir_hawat');await initializePOLProgression(f.db);await ensurePOLProgressionPolicy(f.db,f.keys,{clock:()=>2000});
 const trusted={},runtime=createPOLProgressionRuntime(f.db,f.keys,{clock:()=>2000,verifyObservation:async actor=>actor===trusted}),d=POL_QUEST_DEFINITIONS[0];
 const grant=await runtime.quests.start(f.people.Member,{definitionId:d.id});
 const binding=await f.db.first('SELECT issuer_key_id,issuer_name FROM jarvis_pol_quest_issuers WHERE quest_key_id=?',[grant.id]);assert.equal(binding.issuer_key_id,issuer.keyId);assert.equal(binding.issuer_name,'thufir_hawat');
 const observation={accountId:f.people.Member.id,seasonId:'S01',metric:d.metric,value:1,eventId:randomUUID(),source:'verified-test'};
 await assert.rejects(runtime.quests.observe(f.people.Member,observation),/authority/);
 await runtime.quests.observe(trusted,observation);await runtime.quests.claim(f.people.Member,{definitionId:d.id,revision:1,requestId:randomUUID()});
 assert.equal((await runtime.quests.list(f.people.Member)).profile.totalXP,d.xp);
 await f.db.query('UPDATE organisation_keys SET revoked_at=1 WHERE id=?',[issuer.keyId]);await assert.rejects(runtime.quests.start(f.people.Member,{definitionId:POL_QUEST_DEFINITIONS[1].id}),/review/);
 const bindings=await f.db.query('SELECT * FROM jarvis_pol_quest_issuers');assert.equal(bindings.length,2);assert.ok(bindings.every(row=>row.issuer_key_id===issuer.keyId));
 }finally{f.db.close();}
});

test('system profiles use the shared atlas without exposing key/UUID data or ordinary account rights',async()=>{
 const f=await systemCharacterFixture();try{
 const identity=await f.characters.provision(f.people.Owner,'thufir_hawat');f.db.sqlite.exec('CREATE TABLE site_sessions(token_hash TEXT,user_id TEXT,expires_at BIGINT)');
 const token='a'.repeat(43);await f.db.query('INSERT INTO site_sessions VALUES(?,?,?)',[createHash('sha256').update(token).digest('hex'),f.people.Member.id,Date.now()+60000]);
 const api=createMemberProfiles(f.db),request=()=>new Request('https://cp.dunerealms.com/api/people/thufir_hawat',{headers:{cookie:'__Host-dune_session='+token}});
 const response=await api(request());assert.equal(response.status,200);const data=await response.json();assert.equal(data.profile.systemAccount,true);assert.equal(data.profile.avatarSprite.cell,0);assert.match(data.profile.avatarSprite.atlas,/mentat-portraits-atlas-v1.png$/);assert.deepEqual(data.profile.ranks,[{key:'system_account',label:'System account'}]);
 await f.characters.provision(f.people.Owner,'shadout_mapes');const mapes=await(await api(new Request('https://cp.dunerealms.com/api/people/shadout_mapes',{headers:{cookie:'__Host-dune_session='+token}}))).json();assert.deepEqual(mapes.profile.avatarSprite,{atlas:'https://cp.dunerealms.com/assets/mentat-portraits-atlas-v1.png',cell:7,columns:4,rows:2});assert.ok(!JSON.stringify(data).includes(identity.minecraftUuid));assert.ok(!JSON.stringify(data).includes(identity.keyId));
 await f.db.query('UPDATE organisation_keys SET revoked_at=1 WHERE id=?',[identity.keyId]);assert.equal((await api(request())).status,404);
 }finally{f.db.close();}
});
