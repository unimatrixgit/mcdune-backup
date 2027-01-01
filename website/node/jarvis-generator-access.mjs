import {accessFor} from './permissions.mjs';
// Reuse verified existing bureau authority during rollout; no account-name bypass.
export async function jarvisGeneratorCan(db,user,node,{readAccess=accessFor}={}){
 if(!user)return false;const access=await readAccess(db,user);if(!access)return false;
 const nodes=new Set(access.nodes||[]);if(nodes.has(node))return true;
 if(node==='web.jarvis.keys.view')return ['web.items.manage','cp.items.manage','web.ranks.manage','cp.ranks.manage'].some(n=>nodes.has(n));
 if(['web.jarvis.clans.reset','web.jarvis.accounts.test-identity'].includes(node))return access.organisation?.mode==='active'&&access.rank==='org_owner_ceo'&&(nodes.has('web.ranks.manage')||nodes.has('cp.ranks.manage'));
 return false;
}
