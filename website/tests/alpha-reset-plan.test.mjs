import test from 'node:test';import assert from 'node:assert/strict';
import {alphaResetPlan} from '../node/alpha-reset-plan.mjs';
test('reset preserves official entities and owner members, clears claims and keeps only kit listings',()=>{
 const plan=alphaResetPlan({ownerId:'uni',clans:[{id:'official',official:true},{id:'mine',ownerId:'uni'},{id:'other',ownerId:'else'}],companies:[{id:'order',official:true},{id:'unicorp',ownerId:'uni'},{id:'company',ownerId:'else'}],listings:[{id:'kit',kind:'kit'},{id:'diamond',kind:'item'},{id:'ad',kind:'recruitment'}]});
 assert.deepEqual(plan.deleteClanIds,['other']);assert.deepEqual(plan.basicClanIds,['mine']);
 assert.deepEqual(plan.basicCompanyIds,['unicorp','company']);assert.deepEqual(plan.deleteCompanyIds,[]);
 assert.deepEqual(plan.clearCompanyMembershipIds,['company']);assert.equal(plan.preserveMemberships.length,4);
 assert.deepEqual(plan.retainListingIds,['kit']);assert.deepEqual(plan.deleteListingIds,['diamond','ad']);
 assert.equal(plan.clearAllHomeBlocksAndClaims,true);assert.equal(plan.state,'planned');
});
test('reset rejects missing owner and ambiguous inventories',()=>{
 assert.throws(()=>alphaResetPlan({ownerId:'',clans:[],companies:[],listings:[]}));
 assert.throws(()=>alphaResetPlan({ownerId:'uni',clans:[{id:'same'},{id:'same'}],companies:[],listings:[]}));
});
