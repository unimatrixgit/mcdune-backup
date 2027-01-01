// Explicit legacy service-desk roles mapped to the four Staff Bureau departments.
// Roles are advisory until Owner-approved migration; seal awards remain separate.
export const STAFF_SERVICE_ROLES=Object.freeze({
 support:Object.freeze({label:'Support Officer',department:'community_moderation',legacyDepartment:'support',legacyRole:'web_support'}),
 ban_appeals:Object.freeze({label:'Appeals Officer',department:'community_moderation',legacyDepartment:'ban-appeals',legacyRole:'web_appeal'}),
 forum_support:Object.freeze({label:'Forum Support Officer',department:'community_moderation',legacyDepartment:'forum-support',legacyRole:'web_forum'}),
 legal:Object.freeze({label:'Legal Officer',department:'administration',legacyDepartment:'legal',legacyRole:'web_legal'}),
 sales:Object.freeze({label:'Sales Officer',department:'administration',legacyDepartment:'sales',legacyRole:'web_sales'}),
 network_staff:Object.freeze({label:'Network Operations Officer',department:'operations',legacyDepartment:'network-staff',legacyRole:'game_admin'}),
 dev_team:Object.freeze({label:'Development Officer',department:'development',legacyDepartment:'dev',legacyRole:'web_dev'})
});
export function serviceRoleForLegacyDepartment(key){return Object.values(STAFF_SERVICE_ROLES).find(r=>r.legacyDepartment===key)||null;}
export function serviceRolesForDepartment(department){return Object.entries(STAFF_SERVICE_ROLES).filter(([,role])=>role.department===department).map(([key,role])=>({key,...role}));}
