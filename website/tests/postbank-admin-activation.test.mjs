import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {BankFixture} from './postbank-fixture.mjs';import {PostbankService} from '../node/postbank-service.mjs';import {BANK_VERSION} from '../node/postbank-catalogue.mjs';
test('current bank management activates a visible protected entity without impersonating its fixed leader',async()=>{
 const db=new BankFixture();try{const user={id:randomUUID()},e={id:randomUUID(),kind:'company',key:randomUUID(),name:'Protected Order',canView:true,canActivate:false,canPay:false};let manage=true;
 const authority=async()=>({entities:[e],readAdmin:true,manageAdmin:manage}),service=new PostbankService(db,authority),input={entityId:e.id,packageKey:'pb_connect',termsVersion:BANK_VERSION,accepted:true,requestId:randomUUID()};
 await assert.rejects(service.activate(user,input,{revalidate:async()=>{manage=false;return user;}}),/authority changed/);assert.equal((await db.first('SELECT COUNT(*) n FROM pb_clients')).n,0);manage=true;
 const result=await service.activate(user,input);assert.equal(result.ok,true);assert.equal((await service.activate(user,input)).replayed,true);
 const packageRow=await db.first('SELECT * FROM pb_packages');assert.equal(packageRow.monthly_minor,1000);assert.equal(packageRow.accepted_by,user.id);
 const account=await db.first('SELECT * FROM pb_accounts');assert.equal(account.balance_minor,0);assert.equal(account.type_code,'105');
 const audit=await db.first('SELECT * FROM pb_audit');assert.equal(audit.actor_id,user.id);assert.equal((await service.overview(user)).entities[0].accounts[0].canPay,false);
 }finally{db.close();}
});
test('bank viewing alone cannot activate, and administration cannot bypass charter or personal authority',async()=>{
 const db=new BankFixture();try{const user={id:randomUUID()},e={id:randomUUID(),kind:'company',key:randomUUID(),name:'Order',canView:true,canActivate:false,canPay:false};let manage=false;
 const service=new PostbankService(db,async()=>({entities:[e],readAdmin:true,manageAdmin:manage})),input={entityId:e.id,packageKey:'pb_connect',termsVersion:BANK_VERSION,accepted:true,requestId:randomUUID()};
 await assert.rejects(service.activate(user,input),/not authorised/);manage=true;e.bankingRequirement='company_key';await assert.rejects(service.activate(user,input),/not authorised/);delete e.bankingRequirement;e.kind='person';await assert.rejects(service.activate(user,{...input,packageKey:'pb_start'}),/not authorised/);
 }finally{db.close();}
});
