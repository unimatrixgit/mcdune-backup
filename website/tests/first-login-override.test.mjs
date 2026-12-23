import test from 'node:test';import assert from 'node:assert/strict';import {createHash} from 'node:crypto';
import {LocalD1} from './d1-adapter.mjs';
import {firstLoginState,firstLoginGate,initializeFirstLogin,TERMS_VERSION} from '../node/first-login.mjs';
test('no_reply explicitly waives email onboarding without claiming verified email or waiving password and terms',async()=>{
 const db=new LocalD1('CREATE TABLE site_contact_emails(user_id TEXT,address TEXT,verified_at INTEGER)');
 try{await initializeFirstLogin(db);db.sqlite.prepare('INSERT INTO site_first_login VALUES(?,?,?)').run('user',0,Date.now());db.sqlite.prepare('INSERT INTO site_contact_emails VALUES(?,?,NULL)').run('user','no_reply@dunerealms.com');
  assert.deepEqual(await firstLoginState(db,{id:'user'}),{passwordRequired:true,emailRequired:false,termsRequired:true});
  db.sqlite.prepare('UPDATE site_first_login SET password_changed=1 WHERE user_id=?').run('user');
  db.sqlite.prepare('INSERT INTO site_terms_acceptances VALUES(?,?,?)').run('user',TERMS_VERSION,Date.now());
  assert.equal(await firstLoginState(db,{id:'user'}),null);assert.equal(db.sqlite.prepare('SELECT verified_at FROM site_contact_emails').get().verified_at,null);
  db.sqlite.prepare('UPDATE site_contact_emails SET address=?').run('NO_REPLY@DUNEREALMS.COM');assert.equal(await firstLoginState(db,{id:'user'}),null);
  db.sqlite.prepare('UPDATE site_contact_emails SET address=?').run('person@example.test');assert.deepEqual(await firstLoginState(db,{id:'user'}),{passwordRequired:false,emailRequired:true,termsRequired:false});
  db.sqlite.prepare('UPDATE site_contact_emails SET verified_at=?').run(Date.now());assert.equal(await firstLoginState(db,{id:'user'}),null);
 }finally{db.close();}
});
test('the live gate describes only unfinished steps and opens normal APIs after no-reply onboarding',async()=>{
 const db=new LocalD1('CREATE TABLE site_accounts(id TEXT,username TEXT,display_name TEXT,role TEXT);CREATE TABLE site_sessions(token_hash TEXT,user_id TEXT,expires_at INTEGER);CREATE TABLE site_contact_emails(user_id TEXT,address TEXT,verified_at INTEGER)');
 try{await initializeFirstLogin(db);const token='x'.repeat(43);db.sqlite.prepare('INSERT INTO site_accounts VALUES(?,?,?,?)').run('user','test_citizen','Test Citizen','user');db.sqlite.prepare('INSERT INTO site_sessions VALUES(?,?,?)').run(createHash('sha256').update(token).digest('hex'),'user',Date.now()+60000);db.sqlite.prepare('INSERT INTO site_contact_emails VALUES(?,?,NULL)').run('user','no_reply@dunerealms.com');db.sqlite.prepare('INSERT INTO site_first_login VALUES(?,?,?)').run('user',1,Date.now());
  const request=new Request('https://cp.dunerealms.com/api/game',{headers:{cookie:'__Host-dune_session='+token}}),pending=await firstLoginGate(request,db);assert.equal(pending.status,428);const body=await pending.json();assert.equal(body.message,'Complete your first sign-in: accept the terms.');assert.deepEqual(body.firstLogin,{passwordRequired:false,emailRequired:false,termsRequired:true});
  db.sqlite.prepare('INSERT INTO site_terms_acceptances VALUES(?,?,?)').run('user',TERMS_VERSION,Date.now());assert.equal(await firstLoginGate(request,db),null);
 }finally{db.close();}
});
