import test from 'node:test';import assert from 'node:assert/strict';
import {randomUUID,scryptSync} from 'node:crypto';
import {BankFixture} from './postbank-fixture.mjs';
import {PostbankTransferSecurity} from '../node/postbank-transfer-security.mjs';
const websitePassword='Current website password 123',secret='Separate payment secret 456';
function fixture(){const db=new BankFixture(),user={id:randomUUID()},salt='test-login-salt';let now=1000000;
 const central={prepare(){return{bind(){return this;},async first(){return{password_salt:salt,password_hash:scryptSync(websitePassword,salt,64).toString('hex')};}};}};
 const security=new PostbankTransferSecurity(db,central,{clock:()=>now});
 const save=(body={})=>security.save(user,{websitePassword,currentSecret:secret,newSecret:'',threshold:'5000.00',enabled:true,version:0,confirmed:true,...body});
 return{db,user,security,save,advance:()=>{now+=16*60000;}};
}
test('Default threshold protects large instant payments while standard and smaller payments remain available',async()=>{
 const f=fixture();try{assert.deepEqual(await f.security.settings(f.user),{configured:false,enabled:true,threshold:'5000.00',version:0,blockedUntil:0});
 assert.equal(await f.security.preflight(f.user,{mode:'standard',amount:1000000n}),null);
 assert.deepEqual(await f.security.preflight(f.user,{mode:'instant',amount:500000n}),{version:0,verified:false});
 await assert.rejects(f.security.preflight(f.user,{mode:'instant',amount:500001n}),e=>e.status===403);
 }finally{f.db.close();}
});
test('Setup stores a separate hash and audit contains no passwords; old secret is required even to disable protection',async()=>{
 const f=fixture();try{await assert.rejects(f.save({newSecret:websitePassword}),/different/);await f.save({newSecret:secret});
 const stored=await f.db.first('SELECT * FROM pb_transfer_security');assert.notEqual(stored.secret_hash,secret);assert.equal(stored.version,1);
 const audit=JSON.stringify(await f.db.query('SELECT * FROM pb_audit'));assert(!audit.includes(secret));assert(!audit.includes(websitePassword));
 await assert.rejects(f.save({version:1,enabled:false,currentSecret:'wrong'}),e=>e.status===403);assert.equal((await f.security.settings(f.user)).enabled,true);
 await f.save({version:1,enabled:false});assert.equal((await f.security.settings(f.user)).enabled,false);
 }finally{f.db.close();}
});
test('Failed guesses commit their counter and lockout; the financial transaction cannot roll them back',async()=>{
 const f=fixture();try{await f.save({newSecret:secret});
 for(let i=0;i<5;i++)await assert.rejects(f.security.preflight(f.user,{mode:'instant',amount:600000n,paymentSecret:'wrong'}),e=>e.status===(i===4?429:403));
 assert((await f.security.settings(f.user)).blockedUntil>0);
 await assert.rejects(f.security.preflight(f.user,{mode:'instant',amount:600000n,paymentSecret:secret}),e=>e.status===429);
 f.advance();assert.deepEqual(await f.security.preflight(f.user,{mode:'instant',amount:600000n,paymentSecret:secret}),{version:1,verified:true});
 }finally{f.db.close();}
});
test('Changing a threshold invalidates an in-flight proof and cannot race a posting',async()=>{
 const f=fixture();try{await f.save({newSecret:secret});const proof=await f.security.preflight(f.user,{mode:'instant',amount:300000n});
 await f.save({version:1,threshold:'1000.00'});
 await assert.rejects(f.db.transaction(tx=>f.security.assertCurrent(tx,f.user,300000n,proof)),e=>e.status===409);
 const verified=await f.security.preflight(f.user,{mode:'instant',amount:300000n,paymentSecret:secret});await f.db.transaction(tx=>f.security.assertCurrent(tx,f.user,300000n,verified));
 }finally{f.db.close();}
});
test('A failed audit rolls back secret configuration',async()=>{
 const f=fixture();try{f.db.sqlite.exec("CREATE TRIGGER fail_security_audit BEFORE INSERT ON pb_audit BEGIN SELECT RAISE(ABORT,'audit failure'); END;");await assert.rejects(f.save({newSecret:secret}),/audit failure/);assert.equal((await f.security.settings(f.user)).configured,false);}finally{f.db.close();}
});
