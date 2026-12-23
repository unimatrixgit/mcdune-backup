// Canonical four departments with historical ticket teams as subordinate units.
// Read-only classification: never changes live account roles or awards.
export const STAFF_SUBTEAMS=Object.freeze({
 development:Object.freeze([{key:'dev',name:'Dev Team',legacyDepartment:'Dev team'},{key:'build',name:'Build Team',legacyDepartment:null}]),
 operations:Object.freeze([{key:'network-staff',name:'Network Staff',legacyDepartment:'Network staff'}]),
 community_moderation:Object.freeze([{key:'support',name:'Support',legacyDepartment:'Support'},{key:'ban-appeals',name:'Ban Appeals',legacyDepartment:'Ban appeals'},{key:'forum-support',name:'Forum Support',legacyDepartment:'Forum support'}]),
 administration:Object.freeze([{key:'legal',name:'Legal',legacyDepartment:'Legal'},{key:'sales',name:'Sales',legacyDepartment:'Sales'}])
});
const SUBTEAM_PARENT=new Map(Object.entries(STAFF_SUBTEAMS).flatMap(([department,teams])=>teams.map(team=>[team.key,department])));
export function departmentForSubteam(key){return SUBTEAM_PARENT.get(key)??null;}
export function validateStaffSubteam(department,key){return typeof key==='string'&&departmentForSubteam(key)===department;}
export function staffSubteamProjection(position,subteamKey){if(!position||!validateStaffSubteam(position.department,subteamKey))return null;const team=STAFF_SUBTEAMS[position.department].find(x=>x.key===subteamKey);return {department:position.department,subteam:team.key,subteamName:team.name,level:position.level};}
