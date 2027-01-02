import test from 'node:test';import assert from 'node:assert/strict';
import {buildAlphaResetReview} from '../node/alpha-reset-review.mjs';
import {collectAlphaResetInventory} from '../ops/prepare-alpha-reset.mjs';
function input(){return Object.fromEntries(['clans','companies','relations','clanInstitutions','companyInstitutions','claims','foundingKeys','accounts','orders','auctionHolds','auctions','deedPurchases','loans','creditActions','creditInstalments','questRewards','polRewards','listings','kitListings','projectJobs','payrollItems','additionalPayrollItems'].map(k=>[k,[]]));}
const options={ownerId:'owner',release:'verified-release',observedAt:123};
test('current reset review retains protected institutions, archived clans and acquired owner-network descendants without widening mutation scope',()=>{
 const i=input();i.clans=[{id:'owned',owner_id:'owner',active:1},{id:'acquired',owner_id:'another',active:1},{id:'archived',active:0},{id:'protected',active:1}];i.companies=[{id:'unicorp',owner_account_id:'owner'},{id:'subsidiary',owner_account_id:'other'}];
 i.relations=[{child_kind:'clan',child_id:'acquired',parent_kind:'clan',parent_id:'owned'},{child_kind:'company',child_id:'subsidiary',parent_kind:'company',parent_id:'unicorp'}];i.clanInstitutions=[{clan_id:'protected',institution_key:'verified-registry'}];
 const before=JSON.stringify(i),r=buildAlphaResetReview(i,options);assert.equal(r.executable,false);assert.equal(r.executionAuthorized,false);assert.equal(JSON.stringify(i),before);assert.deepEqual(r.proposed.ownerNetwork,['clan:acquired','clan:owned','company:subsidiary','company:unicorp']);assert.deepEqual(r.proposed.protectedObjects,['clan:protected']);assert.deepEqual(r.proposed.alreadyArchivedClanIds,['archived']);
 for(const key of ['archiveClanIds','deleteCompanyIds','charterChanges','rosterChanges','homeBlockChanges','claimChanges','closeListingIds','foundingEntitlementChanges','stagingDeletionIds'])assert.deepEqual(r.proposed[key],[]);
 assert.equal(r.proposed.newBudget,null);assert.equal(r.proposed.newEconomicReference,null);
});
test('review inventories reservations and outstanding obligations precisely, including system balances without numeric truncation',()=>{
 const i=input();i.accounts=[{id:'9007199254740993',system_key:'sys_web_treasury',balance_minor:'9223372036854775807',reserved_minor:'5'}];i.orders=[{id:'pending',state:'queued'},{id:'old',state:'posted'}];i.polRewards=[{key_id:'claim',state:'awaiting_funding'}];i.foundingKeys=[{id:'used',used_at:123}];i.listings=[{id:'live',state:'open'},{id:'historic',state:'closed'}];i.kitListings=[{id:'kit',active:1}];
 const r=buildAlphaResetReview(i,options);assert.equal(r.obligations.orders.count,1);assert.equal(r.obligations.reservations.count,1);assert.equal(r.obligations.polRewards.count,1);assert.deepEqual(r.proposed.balanceZeroAccountIds,['9007199254740993']);assert.deepEqual(r.proposed.retainKitListingIds,['kit']);assert.deepEqual(r.proposed.nonKitListingIdsForReview,['live']);assert.equal(r.inventory.foundingKeys[0].used_at,123);assert.equal(r.proposed.preserveAllHistoricalKeys,true);
 assert.notEqual(buildAlphaResetReview({...i,accounts:[]},options).inventoryHash,r.inventoryHash);
 assert.equal(buildAlphaResetReview(i,options).proposedManifestHash,r.proposedManifestHash);
 assert.throws(()=>buildAlphaResetReview({...i,orders:null},options),/Incomplete/);
});
test('collector uses SELECT only, authoritative relations before legacy fallback, and removes raw claim snapshots',async()=>{
 const sqls=[],reader={async query(sql){sqls.push(sql);assert.match(sql,/^SELECT /);if(sql.includes('FROM jarvis_entity_relations'))return [{child_kind:'clan',child_id:'child',parent_kind:'clan',parent_id:'current'}];if(sql.includes('FROM site_clan_deeds'))return [{clan_id:'child',parent_clan_id:'stale'},{clan_id:'legacy',parent_clan_id:'parent'}];if(sql.includes('FROM site_claim_registry'))return [{organisation_id:'child',snapshot_json:JSON.stringify({homeBlock:{id:'home',worldUuid:'world'},privateExtra:'not-in-report'})}];return [];}};
 const i=await collectAlphaResetInventory(reader,reader);assert.ok(sqls.length>20);assert.equal(i.relations.length,2);assert.equal(i.relations[0].parent_id,'current');assert.equal(i.relations[1].parent_id,'parent');assert.equal(i.claims[0].snapshot_json,undefined);assert.equal(i.claims[0].snapshotHash.length,64);assert.deepEqual(i.claims[0].homeBlock,{id:'home',worldUuid:'world'});
});
