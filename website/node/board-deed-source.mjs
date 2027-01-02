import {readClanDeed} from './clan-deeds.mjs';
import {readCompanyDeed} from './company-deeds.mjs';
import {readPassiveOrder} from './political-passive-orders.mjs';
import {currentOfficeController} from './entity-relations.mjs';
import {officeDeedFor,activePoliticalAppointments} from './political-appointments.mjs';
import {PUBLIC_OFFICES} from './public-government.mjs';
import {politicalOfficeId} from './political-office-charters.mjs';
import {STAFF_OFFICE_ACCOUNT_ID} from './organisation-keys.mjs';
import {naibSeats} from './naib-membership.mjs';
// Preserve existing full deed resolvers inside the caller's transaction. The
// adapter adds the prepared-read interface; it never opens another connection.
export function boardReadStore(store,base){
 const reader={...base,...store,query:store.query.bind(store),first:store.first?store.first.bind(store):async(sql,args=[])=>(await store.query(sql,args))[0]||null};
 reader.prepare=sql=>{let args=[];return {bind(...values){args=values;return this;},first:()=>reader.first(sql,args),all:async()=>({results:await reader.query(sql,args)})};};return reader;
}
const template={id:'private-organisation',version:1};
const joinedBinding=(value,fallback=null)=>value!==null&&value!==undefined&&Number.isSafeInteger(Number(value))?'joined:'+Number(value):fallback;
const memberMap=members=>[...new Map(members.map(m=>[m.id,m])).values()];
export function createBoardDeedResolver(base,{clock=Date.now,readOnly=false}={}){
 return async(store,kind,id)=>{
  const db=boardReadStore(store,base);
  async function archive(name){const previous=await db.first('SELECT desired_json FROM jarvis_board_states WHERE organisation_kind=? AND organisation_id=?',[kind,id]);if(!previous)throw Error('No resolved board deed exists to archive');const desired=JSON.parse(previous.desired_json);desired.organisation={kind,id,name,lifecycle:'archived'};return desired;}
  if(kind==='clan'){
   const row=await db.first('SELECT id,name,active FROM site_clans WHERE id=?',[id]);if(!row)throw Error('Board clan is not registered');if(Number(row.active)!==1)return archive(row.name);
   const deed=await readClanDeed(db,id);if(!deed.owner)throw Error('Board clan owner requires a current resolved deed');
   const charter=await db.first('SELECT key_id FROM site_clan_charters WHERE clan_id=?',[id]);
   return {organisation:{kind,id,name:deed.clan.name,lifecycle:'active'},source:{kind:'clan-deed',id,version:deed.version,ownerId:deed.owner.id,refs:{charterKeyId:charter?.key_id||null,heirId:deed.heir?.id||null,consortId:deed.consort?.id||null,envoyId:deed.envoy?.id||null,armsId:deed.arms?.id||null}},template,policy:{members:deed.candidates.filter(m=>m.clan_id===id).map(m=>({id:m.id,role:m.clan_role,binding:joinedBinding(m.joined_at)})),managers:[deed.owner.id]}};
  }
  if(kind==='company'){
   const row=await db.first('SELECT id,name,status FROM corrino_companies WHERE id=?',[id]);if(!row)throw Error('Board company is not registered');
   if(row.status==='converted-order'){
    const binding=await db.first('SELECT id FROM political_passive_orders WHERE legacy_company_id=?',[id]),order=binding&&await readPassiveOrder(db,binding.id);if(!order||order.legacy_company_id!==id)throw Error('Legacy board requires its resolved passive Order deed');
    const members=await db.query('SELECT user_id,joined_at FROM political_passive_order_members WHERE order_id=?',[order.id]),parent=await currentOfficeController(db,order.parent_office,clock());
    return {organisation:{kind,id,name:order.name,lifecycle:'active'},source:{kind:'passive-order-deed',id:order.id,version:Number(order.version),ownerId:order.leader_account_id,refs:{legacyCompanyId:id,charterKeyId:order.staff_key_id,parentTermId:parent?.termId||null}},template,policy:{members:memberMap([{id:order.leader_account_id,role:'owner',binding:'charter:'+order.staff_key_id},...members.filter(m=>m.user_id!==order.leader_account_id).map(m=>({id:m.user_id,role:'member',binding:joinedBinding(m.joined_at)})),...(parent&&parent.userId!==order.leader_account_id?[{id:parent.userId,role:'officer',binding:'term:'+parent.termId}]:[])]),managers:[...new Set([order.leader_account_id,...(parent?[parent.userId]:[])])]}};
   }
   if(row.status!=='active')return archive(row.name);
   const deed=await readCompanyDeed(db,id),charter=await db.first('SELECT original_key_id FROM site_company_deeds WHERE company_id=?',[id]);
   return {organisation:{kind,id,name:deed.company.name,lifecycle:'active'},source:{kind:'company-deed',id,version:deed.version,ownerId:deed.company.owner_account_id,refs:{charterKeyId:charter?.original_key_id||null,ceoId:deed.company.ceo_account_id||null}},template,policy:{members:deed.members.map(m=>({id:m.id,role:m.role,binding:joinedBinding(m.joined_at,m.id===deed.company.ceo_account_id?'ceo:'+deed.version:null)})),managers:[...new Set([deed.company.owner_account_id,...(deed.company.ceo_account_id?[deed.company.ceo_account_id]:[])])]}};
  }
  if(kind==='politics'){
   const office=PUBLIC_OFFICES.find(o=>politicalOfficeId(o.key)===id);if(!office)throw Error('Board office is not registered');
   const charter=await db.first("SELECT c.staff_key_id FROM political_office_charters c JOIN organisation_keys k ON k.id=c.staff_key_id WHERE c.office_key=? AND c.organisation_id=? AND c.charter_kind='royal' AND k.account_id=? AND k.key_type='staff-office-royal' AND k.scope_id=? AND k.target_id=? AND k.used_at IS NOT NULL AND k.revoked_at IS NULL",[office.key,id,STAFF_OFFICE_ACCOUNT_ID,'office:'+office.key,id]);if(!charter)throw Error('Board office Royal charter requires review');
   const active=await db.query("SELECT id FROM political_office_terms WHERE kind=? AND faction=? AND office=? AND outcome='winner' AND starts_at<=? AND expires_at>?",[office.kind,office.faction,office.office,clock(),clock()]);
   const naibs=office.kind==='naib_chair'?await naibSeats(db):[];
   if(!active.length&&!naibs.length)return archive(office.scope);if(active.length>1)throw Error('Board office deed is ambiguous');
   const term=active.length?await officeDeedFor(db,office.key,clock(),{lock:!readOnly}):null,appointments=(await activePoliticalAppointments(db,{clock})).filter(a=>a.office_key===office.key&&a.appointment_type!=='imperial-steward');
   const seatRows=naibs.length?await db.query('SELECT clan_id,user_id,joined_at FROM site_clan_members WHERE clan_id IN ('+naibs.map(()=>'?').join(',')+')',naibs.map(n=>n.clan_id)):[],seatBindings=new Map(seatRows.map(r=>[r.clan_id+':'+r.user_id,joinedBinding(r.joined_at)]));
   return {organisation:{kind,id,name:office.scope,lifecycle:'active'},source:{kind:'office-deed',id:term?.id||id,version:1,ownerId:term?.user_id||null,expiresAt:term?Number(term.expires_at):null,refs:{charterKeyId:charter.staff_key_id,officeId:id,termId:term?.id||null}},template,policy:{members:memberMap([...(term?[{id:term.user_id,role:'officeholder',binding:'term:'+term.id}]:[]),...appointments.filter(a=>a.user_id!==term?.user_id).map(a=>({id:a.user_id,role:'appointee',binding:'appointment:'+a.id})),...naibs.filter(n=>n.user_id!==term?.user_id).map(n=>({id:n.user_id,role:'member',binding:seatBindings.get(n.clan_id+':'+n.user_id)?'seat:'+n.clan_id+':'+seatBindings.get(n.clan_id+':'+n.user_id):null}))]),managers:term?[term.user_id]:[]}};
  }
  throw TypeError('Unsupported board organisation');
 };
}
