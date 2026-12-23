import {accessFor,rankFor} from './permissions.mjs';
const tiers=new Set(['user','vip','patron_caravan','patron_guild','patron_grand','council_member','memorial']);
export function citizenRankVisible(rank){return ['house','office','path','order'].includes(rank.kind)||tiers.has(rank.key);}
// Read the existing owners of memberships; never create a second authority ledger.
export async function citizenMemberships(db,id){
 const target=await db.prepare('SELECT id,username,role FROM site_accounts WHERE id=?').bind(id).first();
 if(!target)return [];
 const access=await accessFor(db,target),items=[];
 for(const key of access.ranks){if(key.startsWith('org_'))continue;const rank=await rankFor(db,key);if(citizenRankVisible(rank))items.push({key:'rank:'+key,label:rank.label,kind:rank.kind==='access'?'Account tier':rank.kind,source:'Central membership register'});}
 const {results}=await db.prepare('SELECT c.id,c.name,c.tag,m.clan_role FROM site_clan_members m JOIN site_clans c ON c.id=m.clan_id WHERE m.user_id=? AND c.active=1').bind(id).all();
 for(const c of results)items.push({key:'clan:'+c.id,label:c.name+(c.tag?' ['+c.tag+']':''),kind:{leader:'Clan Leader',officer:'Clan Officer',member:'Clan Member'}[c.clan_role]||'Clan Member',source:'Clan Center'});
 return items;
}
