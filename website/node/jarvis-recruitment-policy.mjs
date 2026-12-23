import {clanMemberLimit} from './clan-membership-policy.mjs';
export const RECRUITMENT_PRICE_VERSION='recruitment-1.0.1.0-v1';
// Quote only; a publishing handler must recheck authority, capacity and price and reserve payment.
export function clanRecruitmentQuote({charterKind,memberCount,protectedInstitution=false,institutionLimit=null}){
 if(!['basic','original','royal'].includes(charterKind)||!Number.isSafeInteger(memberCount)||memberCount<0)throw TypeError('Invalid recruitment quote');
 const memberLimit=clanMemberLimit(charterKind,protectedInstitution?institutionLimit:null),availablePlaces=Math.max(0,memberLimit-memberCount);
 const unitPriceMinor=protectedInstitution?null:charterKind==='basic'?0:1000+25*memberCount;
 if(unitPriceMinor!==null&&!Number.isSafeInteger(unitPriceMinor))throw TypeError('Invalid recruitment amount');
 return {policyVersion:RECRUITMENT_PRICE_VERSION,currency:'DM',occupiedMembers:memberCount,memberLimit,availablePlaces:protectedInstitution?0:availablePlaces,unitPriceMinor,recruitmentOpen:!protectedInstitution&&availablePlaces>0};
}
