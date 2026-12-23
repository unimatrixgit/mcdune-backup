// DuneRealms Staff Bureau policy. Shadow-only: never changes live account permissions.
export const STAFF_DEPARTMENTS=Object.freeze({development:'Development',operations:'Operations',community_moderation:'Community & Moderation',administration:'Administration'});
export const STAFF_LEVELS=Object.freeze({player:0,trainee:10,staff:30,senior:50,head:70,director:90,owner:100});
export const STAFF_PROMOTIONS=Object.freeze({trainee:{to:'staff',days:14,approver:'head'},staff:{to:'senior',days:30,approver:'head'},senior:{to:'head',days:60,approver:'director'},head:{to:'director',days:0,approver:'owner'}});
const DEPARTMENT_PERMISSIONS=Object.freeze({
 development:['web.menu.posts','web.posts.edit','web.git.admin'],
 operations:['web.servers.view','web.servers.logs','web.menu.servers'],
 community_moderation:['web.menu.bans','web.bans.view','web.tickets.staff','web.menu.tickets','web.forum.moderate'],
 administration:['web.accounts.view','web.community.manage','web.menu.posts','web.bank.staff.view']
});
const ELEVATED=Object.freeze({
 development:['web.git.admin'],operations:['web.servers.power'],
 community_moderation:['web.bans.manage','web.bans.tickets','web.tickets.appeals'],
 administration:['web.accounts.assign','web.posts.edit']
});
const TRAINEE_READ_PERMISSIONS=Object.freeze({development:['web.menu.posts'],operations:['web.servers.view'],community_moderation:['web.menu.bans','web.bans.view'],administration:['web.menu.posts']});
const DUTY_ALLOWLIST=new Set(Object.values(DEPARTMENT_PERMISSIONS).flat().concat(Object.values(ELEVATED).flat()));
export function validateStaffPosition(position){if(!position||typeof position!=='object'||!Object.hasOwn(STAFF_LEVELS,position.level))return false;if(['owner','director','player'].includes(position.level))return position.department==null;return Object.hasOwn(STAFF_DEPARTMENTS,position.department);}
export function shadowStaffAccess(position,grants=[],now=Date.now()){
 if(!validateStaffPosition(position)||position.status==='suspended'||position.status==='removed')return {valid:false,nodes:[],level:0};
 const level=STAFF_LEVELS[position.level];
 const nodes=new Set();
 if(level>=10&&position.department)for(const node of DEPARTMENT_PERMISSIONS[position.department]||[]){
  // Trainees may only view explicitly safe departmental data.
  if(level<30&&!TRAINEE_READ_PERMISSIONS[position.department]?.includes(node))continue;
  // Ordinary staff may not inherit department-head operations.
  if(level<70&&ELEVATED[position.department]?.includes(node))continue;
  nodes.add(node);
 }
 if(level>=70&&position.department)for(const node of ELEVATED[position.department]||[])nodes.add(node);
 for(const grant of (level>=30?grants:[])){if(!grant||typeof grant.node!=='string'||!DUTY_ALLOWLIST.has(grant.node)||!Number.isSafeInteger(grant.expiresAt)||grant.expiresAt<=now||grant.revokedAt!=null)continue;nodes.add(grant.node);}
 return {valid:true,level,nodes:[...nodes]};
}
export function canReviewPromotion(actor,target,proposed){if(!validateStaffPosition(actor)||!validateStaffPosition(target)||actor.status==='suspended'||actor.status==='removed'||target.status==='suspended'||target.status==='removed'||actor.accountId===target.accountId)return false;const rule=STAFF_PROMOTIONS[target.level];if(!rule||rule.to!==proposed)return false;if(rule.approver==='owner')return actor.level==='owner';if(rule.approver==='director')return ['director','owner'].includes(actor.level);return ['head','director','owner'].includes(actor.level)&&(actor.level!=='head'||actor.department===target.department);}
