import {STAFF_LEVELS,STAFF_PROMOTIONS,validateStaffPosition,canReviewPromotion} from './staff-bureau-policy.mjs';
export const DAY_MS=86400000;
// Pure shadow evaluator: returns a decision only; never changes account roles.
export function assessPromotion({actor,target,proposed,now=Date.now(),activeRestriction=false}){
 if(!validateStaffPosition(actor)||!validateStaffPosition(target))return {eligible:false,reason:'Invalid staff position'};
 const rule=STAFF_PROMOTIONS[target.level];
 if(!rule||rule.to!==proposed)return {eligible:false,reason:'Promotion must follow the fixed ladder'};
 if(!canReviewPromotion(actor,target,proposed))return {eligible:false,reason:'Approver lacks authority or is the target'};
 if(target.status==='suspended'||target.status==='removed'||activeRestriction)return {eligible:false,reason:'Target is restricted'};
 if(!Number.isSafeInteger(target.appointedAt)||target.appointedAt>now)return {eligible:false,reason:'Missing valid appointment date'};
 const minimum=rule.days*DAY_MS;
 if(now-target.appointedAt<minimum)return {eligible:false,reason:'Minimum time in rank not met',eligibleAt:target.appointedAt+minimum};
 return {eligible:true,from:target.level,to:proposed,approver:rule.approver};
}
export function assessTransfer({actor,target,department}){
 if(!validateStaffPosition(actor)||!validateStaffPosition(target))return {allowed:false,reason:'Invalid position'};
 if(actor.accountId===target.accountId)return {allowed:false,reason:'Self-transfer prohibited'};
 if(actor.status==='suspended'||actor.status==='removed'||target.status==='suspended'||target.status==='removed')return {allowed:false,reason:'Staff position is restricted'};
 if(!['owner','director'].includes(actor.level))return {allowed:false,reason:'Director approval required'};
 if(!['development','operations','community_moderation','administration'].includes(department))return {allowed:false,reason:'Unknown department'};
 if(STAFF_LEVELS[target.level]>=STAFF_LEVELS.director)return {allowed:false,reason:'Network appointments cannot be transferred'};
 return {allowed:true,department};
}
