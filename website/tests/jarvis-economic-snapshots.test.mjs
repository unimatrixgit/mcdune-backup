import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {companyFixture} from './company-deed-fixture.mjs';
import {ECONOMIC_SNAPSHOT_SCHEMA,createEconomicSnapshots} from '../node/jarvis-economic-snapshots.mjs';
import {STAFF_OFFICE_ACCOUNT_ID} from '../node/organisation-keys.mjs';
test('economic rod stores a sealed observation atomically and rejects edits and redemption',async()=>{
 const {db,keys}=await companyFixture();try{
 await db.query(ECONOMIC_SNAPSHOT_SCHEMA);let allowed=true;
 const service=createEconomicSnapshots(db,keys,{authorize:async()=>allowed,clock:()=>10000});
 const input={id:randomUUID(),baselineId:'new-alpha-budget',observedAt:9000,policyVersion:1,circulatingMinor:10000,referenceMinor:10000,indexMicros:1000000};
 const result=await service.capture({id:'collector'},input);assert.equal(result.sealed,true);assert(!Object.hasOwn(result,'code'));
 assert.equal((await service.capture({id:'collector'},input)).created,false);
 await assert.rejects(service.capture({id:'collector'},{...input,circulatingMinor:20000}),/sealed/);
 const rows=await service.history({baselineId:input.baselineId});assert.equal(rows.length,1);assert.equal(rows[0].savingsBps,null);assert(!Object.hasOwn(rows[0],'code'));
 const key=(await keys.list(STAFF_OFFICE_ACCOUNT_ID))[0];
 await assert.rejects(keys.consume({accountId:STAFF_OFFICE_ACCOUNT_ID,keyType:'economy-snapshot',code:key.code,targetId:randomUUID(),requestId:randomUUID(),apply:async()=>{throw Error('Must not execute');}}),/cannot be redeemed/);
 allowed=false;await assert.rejects(service.capture({id:'collector'},{...input,id:randomUUID(),observedAt:9500}),/authority/);
 assert.equal((await service.history({baselineId:input.baselineId})).length,1);
 }finally{db.close();}
});
