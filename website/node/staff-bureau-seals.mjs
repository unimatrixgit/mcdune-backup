// Department identity seals are organizational, never authorization credentials.
// Award seals are earned from verified ticket closure statistics, not editable profile counts.
import {PERSONAL_DEPARTMENT_THRESHOLD,departmentAwardEarned} from './staff-closure-stats.mjs';
export const STAFF_DEPARTMENT_SEALS=Object.freeze({
 development:{label:'Development',seal:'/assets/seals/team-dev-150.png'},
 operations:{label:'Operations',seal:'/assets/seals/department-network-staff-150.png'},
 community_moderation:{label:'Community & Moderation',seal:'/assets/seals/department-ban-appeals-150.png'},
 administration:{label:'Administration',seal:'/assets/seals/department-legal-v2-150.png'}
});
export const TICKET_CLOSURE_SEALS=Object.freeze({
 support:{label:'Support Service',seal:'/assets/seals/department-support-150.png'},
 'ban-appeals':{label:'Appeals Service',seal:'/assets/seals/department-ban-appeals-150.png'},
 'forum-support':{label:'Forum Service',seal:'/assets/seals/department-forum-support-150.png'},
 legal:{label:'Legal Service',seal:'/assets/seals/department-legal-v2-150.png'},
 sales:{label:'Sales Service',seal:'/assets/seals/department-sales-150.png'},
 'network-staff':{label:'Network Service',seal:'/assets/seals/department-network-staff-150.png'},
 dev:{label:'Development Service',seal:'/assets/seals/team-dev-150.png'}
});
export function departmentSealFor(position){if(!position||position.status==='suspended'||position.status==='removed')return null;return STAFF_DEPARTMENT_SEALS[position.department]||null;}
export function ticketClosureAwards(stats){if(!stats||!stats.departments)return [];return Object.entries(TICKET_CLOSURE_SEALS).filter(([key])=>departmentAwardEarned(stats,key)).map(([key,award])=>({key,...award,threshold:PERSONAL_DEPARTMENT_THRESHOLD,earned:true}));}
