import test from 'node:test';
import assert from 'node:assert/strict';
import {publicWelcomeContext} from '../node/welcome-context.mjs';
test('public navigation reveals only a staff-menu hint from current canonical access',async()=>{
 const user={id:'actor',username:'Citizen'};
 for(const access of [{rank:'player',nodes:[]},{rank:'owners',nodes:[]},{rank:'player',nodes:['web.tickets.staff']},{rank:'player',nodes:['web.items.manage']}]){
  const context=await publicWelcomeContext(null,user,{resolveAccess:async()=>access});assert.deepEqual(Object.keys(context).sort(),['staffAccess','username']);assert.equal(context.staffAccess,access.rank==='owners'||access.nodes.length>0);
 }
 assert.deepEqual(await publicWelcomeContext(null,null,{resolveAccess:()=>{throw Error('Must not resolve an anonymous actor');}}),{username:null,staffAccess:false});
 assert.deepEqual(await publicWelcomeContext(null,user,{resolveAccess:async()=>{throw Error('Permissions unavailable');}}),{username:'Citizen',staffAccess:false});
});
