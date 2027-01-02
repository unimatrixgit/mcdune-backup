import {accessFor} from './permissions.mjs';
import {isStaffMailAccess} from './staff-mail-policy.mjs';
// A menu hint, never an authority grant. Destination services check permissions.
export async function publicWelcomeContext(db,user,{resolveAccess=accessFor}={}){
 let staffAccess=false;
 if(user)try{staffAccess=isStaffMailAccess(await resolveAccess(db,user));}catch{}
 return {username:user?.username||null,staffAccess};
}
