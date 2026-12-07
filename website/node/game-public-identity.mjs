import {accessFor} from './permissions.mjs';
import {currentStaffRanks} from './game-staff-seals.mjs';
import {PUBLIC_OFFICES} from './public-government.mjs';
import {currentOfficeController,entityParent} from './entity-relations.mjs';
import {politicalOfficeId} from './political-office-charters.mjs';
import {isClandestineInstitution} from './clandestine-identity.mjs';

const donorRanks=new Set(['vip','patron_caravan','patron_guild','patron_grand','council_member']);
const clean=value=>String(value||'').replace(/[&§%<>\x00-\x1f\x7f]/g,'').trim().slice(0,64);
export function publicIdentity({ranks=[],roots=[],positions=[]}={}){
 const unique=kind=>[...new Map(roots.filter(r=>r.kind===kind&&!r.hidden).map(r=>[r.id,{name:clean(r.name),...(kind==='clan'?{tag:clean(r.tag).slice(0,6)}:{})}])).values()].filter(r=>r.name).slice(0,5);
 const titles=[...new Set(positions.map(clean).filter(Boolean))];
 const titleNames=new Set(titles.map(name=>name.toLowerCase()));
 return {staff:currentStaffRanks(ranks),vip:ranks.some(r=>donorRanks.has(r)),positions:titles,clans:unique('clan'),companies:unique('company'),pols:unique('politics').filter(({name})=>!titleNames.has(name.toLowerCase()))};
}
// Public labels only. Deed relations are reused without changing rosters or authority.
export async function readGamePublicIdentity(db,actor,{clock=Date.now}={}){
 const store={query:(sql,args=[])=>db.query(sql,args),first:async(sql,args=[])=>(await db.query(sql,args))[0]||null};
 const roots=[],positions=[],memo=new Map();
 async function root(kind,id,seen=new Set()){
  const key=kind+':'+id;if(seen.has(key)||seen.size>=32)throw Error('Public identity hierarchy requires review');if(memo.has(key))return memo.get(key);seen.add(key);
  if(kind==='politics'){
   const office=PUBLIC_OFFICES.find(o=>o.key===id||politicalOfficeId(o.key)===id);if(!office)return null;
   const charter=await store.first('SELECT c.staff_key_id FROM political_office_charters c JOIN organisation_keys k ON k.id=c.staff_key_id WHERE c.office_key=? AND k.revoked_at IS NULL',[office.key]);
   const value=charter?{kind,id:office.key,name:office.scope}:null;memo.set(key,value);return value;
  }
  if(!['clan','company'].includes(kind))return null;
  const row=kind==='clan'?await store.first('SELECT id,name,tag FROM site_clans WHERE id=? AND active=1',[id]):await store.first("SELECT id,name FROM corrino_companies WHERE id=? AND status IN ('active','converted-order')",[id]);if(!row)return null;
  if(isClandestineInstitution(kind,id)){const value={kind,id,name:row.name,hidden:true};memo.set(key,value);return value;}
  let parent=await entityParent(store,kind,id);
  if(!parent){const legacy=kind==='clan'?await store.first('SELECT parent_clan_id parent_id FROM site_clan_deeds WHERE clan_id=?',[id]):await store.first('SELECT parent_company_id parent_id FROM site_company_relations WHERE company_id=?',[id]);if(legacy?.parent_id)parent={parent_kind:kind,parent_id:legacy.parent_id};}
  if(!parent&&kind==='company'){const order=await store.first('SELECT parent_office FROM political_passive_orders WHERE legacy_company_id=?',[id]);if(order)parent={parent_kind:'politics',parent_id:order.parent_office};}
  const value=parent?await root(parent.parent_kind,parent.parent_id,seen):{kind,id,name:row.name,tag:row.tag};memo.set(key,value);return value;
 }
 const clans=await store.query('SELECT DISTINCT c.id FROM site_clans c JOIN site_clan_members m ON m.clan_id=c.id JOIN site_game_links l ON l.user_id=m.user_id AND l.minecraft_uuid=m.minecraft_uuid WHERE m.user_id=? AND c.active=1 ORDER BY c.id LIMIT 21',[actor.id]);
 const companies=await store.query("SELECT id,name,status,direct_member FROM (SELECT c.id,c.name,c.status,c.ceo_account_id,EXISTS(SELECT 1 FROM site_company_members m WHERE m.company_id=c.id AND m.user_id=?) AS direct_member FROM corrino_companies c WHERE c.status IN ('active','converted-order')) AS companies WHERE direct_member=1 OR ceo_account_id=? ORDER BY id LIMIT 21",[actor.id,actor.id]);
 if(clans.length>20||companies.length>20)throw Error('Public membership registry requires review');
 for(const [kind,rows]of [['clan',clans],['company',companies]])for(const row of rows){
  const value=await root(kind,row.id);
  if(value)roots.push(value);
  if(kind==='company'&&row.status==='active'&&Number(row.direct_member)===1&&value?.kind==='politics'&&!value.hidden){
   roots.push({kind,id:row.id,name:row.name});
  }
 }
 for(const order of await store.query('SELECT DISTINCT o.parent_office FROM political_passive_orders o LEFT JOIN political_passive_order_members m ON m.order_id=o.id WHERE m.user_id=? OR o.leader_account_id=?',[actor.id,actor.id])){const value=await root('politics',order.parent_office);if(value)roots.push(value);}
 for(const office of PUBLIC_OFFICES){const holder=await currentOfficeController(store,office.key,clock());if(holder?.userId===actor.id){positions.push(office.name);const value=await root('politics',office.key);if(value)roots.push(value);}}
 const access=await accessFor(db,actor);return publicIdentity({ranks:access?.ranks||[],roots,positions});
}
