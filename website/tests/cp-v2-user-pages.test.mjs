import test from 'node:test';
import assert from 'node:assert/strict';
import {passportIdentity} from '../control-panel/public/cp-v2/cp-v2-passport.mjs';
import {profilePayload} from '../control-panel/public/cp-v2/cp-v2-personal-records.mjs';
import {passwordPayload,contactPayload} from '../control-panel/public/cp-v2/cp-v2-security.mjs';
import {questRows} from '../control-panel/public/cp-v2/cp-v2-user-pages.mjs';
import {createUserAPI} from '../control-panel/public/cp-v2/cp-v2-user-api.mjs';
import {normalizeSocials} from '../node/profile.mjs';
import {normalizeContactEmail} from '../node/contact-email.mjs';
import {nativeServiceAccess,NATIVE_SERVICES} from '../control-panel/public/cp-v2/cp-v2-native-services.mjs';

test('passport confirms its signed-in identity and never presents the Dev service exemption as a player link',()=>{
 assert.throws(()=>passportIdentity({username:'other'},{username:'user'},{}));
 const model=passportIdentity({username:'user',display_name:'A Citizen'},{username:'user',rankLabel:'Member'},{linked:true,link:{minecraft_name:'Player',minecraft_uuid:'uuid'}});
 assert.equal(model.name,'A Citizen');assert.equal(model.game,'Player');assert.equal(model.uuid,'uuid');
 const service=passportIdentity({username:'dev'},{username:'dev'},{linked:true,link:{minecraft_name:'Dev',minecraft_uuid:'exemption'}});
 assert.equal(service.service,true);assert.equal(service.uuid,null);assert.match(service.game,/not a player link/);
});
test('profile edits match the existing backend social contract and reject spoofed social domains',()=>{
 const input={displayName:'Citizen',bio:'My story',publicInfo:'Public information',birthday:'2000-02-29',publicBirthday:false,socials:{discord:'https://discord.gg/community',github:'https://github.com/citizen',website:'https://example.com'}};
 const payload=profilePayload(input);assert.deepEqual(normalizeSocials(payload.socials),payload.socials);assert.equal(payload.publicBirthday,false);
 for(const socials of [{discord:'https://discord.gg.evil.example/a'},{github:'http://github.com/user'},{website:'https://user:password@example.com'}])assert.throws(()=>profilePayload({...input,socials}));
 for(const birthday of ['2000-02-30','2999-01-01'])assert.throws(()=>profilePayload({...input,birthday}));
});
test('website password form preserves current-password verification and explicit consent',()=>{
 assert.deepEqual(passwordPayload('current','a',true),{currentPassword:'current',newPassword:'a'});
 assert.deepEqual(passwordPayload('current value','new password of adequate length',true),{currentPassword:'current value',newPassword:'new password of adequate length'});
 for(const values of [['','long enough password',true],['current','long enough password',false]])assert.throws(()=>passwordPayload(...values));
});
test('notification email uses the real request/confirm/remove/sync contract',()=>{
 const payload=contactPayload('request',{email:'citizen@example.com',confirmed:true});assert.equal(normalizeContactEmail(payload.email),payload.email);assert.equal(payload.confirmed,true);
 assert.deepEqual(contactPayload('confirm',{code:'a'.repeat(36)}),{action:'confirm',code:'a'.repeat(36)});
 assert.deepEqual(contactPayload('remove',{confirmed:true}),{action:'remove',confirmed:true});assert.deepEqual(contactPayload('sync'),{action:'sync'});
 assert.throws(()=>contactPayload('remove'));assert.throws(()=>contactPayload('confirm',{code:'short'}));
});
test('quest journal filters and pages real engine records without changing the source or inventing assignments',()=>{
 const data={linked:true,quests:Array.from({length:28},(_,i)=>({title:'Quest '+i,description:'Survive the desert',status:i%2?'completed':'assigned',assignedAt:i}))};
 const first=questRows(data,{status:'assigned'});assert.equal(first.rows.length,12);assert.equal(first.rows[0].assignedAt,26);assert.equal(first.pages,2);
 const next=questRows(data,{status:'assigned',page:99});assert.equal(next.page,2);assert.equal(next.rows.length,2);assert.equal(data.quests[0].assignedAt,0);
 assert.equal(questRows({linked:false,quests:[]}).total,0);assert.throws(()=>questRows({quests:[]}));
});
test('user ticket access does not inherit staff privileges',()=>{
 assert.equal(nativeServiceAccess({permissions:['web.menu.tickets']},NATIVE_SERVICES.tickets),true);
 assert.equal(nativeServiceAccess({permissions:['web.menu.tickets']},NATIVE_SERVICES['staff-tickets']),false);
 assert.equal(NATIVE_SERVICES.tickets.url,'https://support.dunerealms.com/dune-sso.php');
});
test('user API binds requests to page lifecycle and never retries uncertain writes',async()=>{
 const calls=[],controller=new AbortController();const api=createUserAPI(async(path,options)=>{calls.push({path,...options});return Response.json({message:'Unavailable'},{status:503});},controller.signal);
 await assert.rejects(api.request('/api/account/email',{action:'sync'}),error=>error.uncertain===true&&error.status===503);assert.equal(calls.length,1);assert.equal(calls[0].credentials,'same-origin');assert.equal(calls[0].cache,'no-store');
 controller.abort();assert.equal(calls[0].signal.aborted,true);
 const read=createUserAPI(async()=>Response.json({message:'Forbidden'},{status:403}));await assert.rejects(read.request('/api/quests'),error=>error.uncertain===false&&error.status===403);
});
