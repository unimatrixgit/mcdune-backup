// Builds an explicit publication manifest; never performs deletion or writes.
// Official status must come from the protected-institution registry, not names.
export function alphaResetPlan({ownerId,clans,companies,listings}){
 if(typeof ownerId!=='string'||!ownerId.trim())throw TypeError('Reset requires an explicit owner');
 const unique=rows=>{const ids=rows.map(r=>r.id);if(ids.some(id=>typeof id!=='string'||!id)||new Set(ids).size!==ids.length)throw TypeError('Invalid reset inventory');};
 for(const rows of [clans,companies,listings]){if(!Array.isArray(rows))throw TypeError('Incomplete reset inventory');unique(rows);}
 const retainedClanIds=clans.filter(c=>c.official===true||c.ownerId===ownerId).map(c=>c.id);
 const preservedMemberships=[...clans.filter(c=>retainedClanIds.includes(c.id)).map(c=>({kind:'clan',id:c.id})),...companies.filter(c=>c.official===true||c.ownerId===ownerId).map(c=>({kind:'company',id:c.id}))];
 return {
  version:1,allDMBalances:'zero-including-system-reserves',
  retainClanIds:retainedClanIds,deleteClanIds:clans.filter(c=>!retainedClanIds.includes(c.id)).map(c=>c.id),
  deleteCompanyIds:[],basicClanIds:clans.filter(c=>retainedClanIds.includes(c.id)&&c.official!==true).map(c=>c.id),
  basicCompanyIds:companies.filter(c=>c.official!==true).map(c=>c.id),
  preserveMemberships:preservedMemberships,
  clearCompanyMembershipIds:companies.filter(c=>c.official!==true&&c.ownerId!==ownerId).map(c=>c.id),
  clearAllHomeBlocksAndClaims:true,
  usedKeyReset:{types:['clan-founding','company-founding'],preserveOldHistory:true,reissueOnlyWhenNoRetainedEntity:true,resetGenerationRequired:true},
  retainListingIds:listings.filter(l=>l.kind==='kit').map(l=>l.id),
  deleteListingIds:listings.filter(l=>l.kind!=='kit').map(l=>l.id),
  exchangeBackupRequested:false,financialAuditRequired:true,
  preconditions:['complete registry inventory','no unresolved payment or auction settlement','ledger-consistent balance reset','new economy baseline after budget funding'],
  state:'planned'
 };
}
