import {previewStaffMigration} from './staff-bureau-migration.mjs';
import {shadowStaffAccess} from './staff-bureau-policy.mjs';
// Offline comparison only. Does not write to DB or activate shadow policy.
export function compareStaffAccess(account,legacyPermissions=[]){
 const preview=previewStaffMigration(account);
 const current=[...new Set(legacyPermissions.filter(x=>typeof x==='string'))].sort();
 if(!preview.candidate)return {...preview,currentPermissions:current,proposedPermissions:[],added:[],removed:[],requiresManualReview:true};
 const proposed=shadowStaffAccess({...preview.candidate,status:'active'}).nodes.sort();
 const before=new Set(current),after=new Set(proposed);
 const added=proposed.filter(x=>!before.has(x));
 const removed=current.filter(x=>!after.has(x));
 return {...preview,currentPermissions:current,proposedPermissions:proposed,added,removed,requiresManualReview:preview.ambiguous||added.length>0||removed.length>0};
}
