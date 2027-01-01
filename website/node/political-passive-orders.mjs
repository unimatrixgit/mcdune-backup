import {randomUUID} from 'node:crypto';
import {STAFF_OFFICE_ACCOUNT_ID} from './organisation-keys.mjs';
import {currentOfficeController} from './entity-relations.mjs';
import {passiveOrderCapabilities,CRYSKNIFE_DEED_POLICY} from './passive-order-policy.mjs';
import {CRYSKNIFE_COMPANY_ID} from './crysknife-company.mjs';
export const PASSIVE_ORDER_SCHEMA=[
 `CREATE TABLE IF NOT EXISTS political_passive_orders(id CHAR(36) PRIMARY KEY,order_key VARCHAR(32) NOT NULL UNIQUE,name VARCHAR(120) NOT NULL,description VARCHAR(1000) NOT NULL,leader_account_id CHAR(36) NOT NULL,parent_office VARCHAR(32) NOT NULL,home_world VARCHAR(32) NULL,legacy_company_id CHAR(36) NULL UNIQUE,staff_key_id CHAR(36) NOT NULL UNIQUE,version INTEGER NOT NULL DEFAULT 1,created_at BIGINT NOT NULL)`,
 `CREATE TABLE IF NOT EXISTS political_passive_order_members(order_id CHAR(36) NOT NULL,user_id CHAR(36) NOT NULL,source VARCHAR(32) NOT NULL,joined_at BIGINT NOT NULL,PRIMARY KEY(order_id,user_id))`
];
const first=(db,sql,args=[])=>db.prepare?db.prepare(sql).bind(...args).first():db.first(sql,args);
const rows=async(db,sql,args=[])=>db.prepare?(await db.prepare(sql).bind(...args).all()).results:db.query(sql,args);
export async function initializePassiveOrders(db){for(const sql of PASSIVE_ORDER_SCHEMA)await db.query(sql);db.passiveOrdersEnabled=true;}
export async function readPassiveOrder(db,key){
 if(!db.passiveOrdersEnabled)return null;
 const row=await first(db,"SELECT o.*,k.scope_id charter_scope FROM political_passive_orders o JOIN organisation_keys k ON k.id=o.staff_key_id AND k.account_id=? AND k.key_type='staff-parent-link' AND k.target_id=o.id AND k.used_at IS NOT NULL AND k.revoked_at IS NULL WHERE o.order_key=? OR o.id=?",[STAFF_OFFICE_ACCOUNT_ID,key,key]);
 if(row&&row.charter_scope!=='passive-order:'+row.order_key+':v1')throw Error('Passive Order charter requires review');
 return row;
}
export async function passiveOrderAuthority(db,actor,key,{clock=Date.now}={}){
 const order=await readPassiveOrder(db,key);if(!order)return null;
 const member=await first(db,"SELECT a.id FROM site_accounts a WHERE a.id=? AND (a.id=? OR a.role='crysknife' OR EXISTS(SELECT 1 FROM cp_account_ranks r WHERE r.user_id=a.id AND r.rank_key='crysknife'))",[actor.id,order.leader_account_id]);
 const parent=await currentOfficeController(db,order.parent_office,clock());
 return {order,member:!!member,localLeader:order.leader_account_id===actor.id,parentOfficeholder:parent?.userId===actor.id,parentTermId:parent?.termId||null,capabilities:passiveOrderCapabilities({member:!!member,localLeader:order.leader_account_id===actor.id,parentOfficeholder:parent?.userId===actor.id})};
}
// Reconcile honours membership independently of personal clan/company membership.
export async function reconcilePassiveOrderMembers(db,{clock=Date.now}={}){
 const order=await readPassiveOrder(db,'crysknife');if(!order)return {state:'awaiting-charter'};
 return db.transaction(async tx=>{
  const current=await tx.first('SELECT leader_account_id FROM political_passive_orders WHERE id=? FOR UPDATE',[order.id]);
  const memorial=await tx.first("SELECT user_id FROM site_memorials WHERE slug='patrick-stewart'");if(!memorial||current?.leader_account_id!==memorial.user_id)throw Error('Fixed Order leadership requires review');
  const holders=await tx.query("SELECT id FROM site_accounts a WHERE a.role='crysknife' OR EXISTS(SELECT 1 FROM cp_account_ranks r WHERE r.user_id=a.id AND r.rank_key='crysknife')");
  const members=[...new Set([current.leader_account_id,...holders.map(a=>a.id)])];
  for(const id of members)await tx.query('INSERT INTO political_passive_order_members(order_id,user_id,source,joined_at) VALUES(?,?,?,?) ON DUPLICATE KEY UPDATE source=VALUES(source)',[order.id,id,id===current.leader_account_id?'fixed-leader':'crysknife-honour',clock()]);
  await tx.query('DELETE FROM political_passive_order_members WHERE order_id=? AND user_id NOT IN ('+members.map(()=>'?').join(',')+')',[order.id,...members]);
  return{state:'ready',members:members.length};
 });
}
export async function ensureCrysknifePassiveOrder(db,keys,{clock=Date.now}={}){
 const requestId='67004656-bbe1-47ba-8ffb-17debb033119',scope='passive-order:crysknife:v1';
 const verify=async tx=>{
  if(!await tx.first('SELECT id FROM jarvis_entity_relation_guard WHERE id=1 FOR UPDATE'))throw Error('Protected Order relation guard unavailable');
  const source=await tx.first("SELECT c.id,c.name,c.description,c.created_at,d.owner_account_id,m.user_id FROM corrino_companies c JOIN site_company_deeds d ON d.company_id=c.id JOIN site_company_institutions i ON i.company_id=c.id AND i.institution_key='order-crysknife' JOIN site_memorials m ON m.user_id=d.owner_account_id AND m.slug='patrick-stewart' WHERE c.id=? AND c.status IN ('active','converted-order') FOR UPDATE",[CRYSKNIFE_COMPANY_ID]);
  if(!source)throw Error('Protected Crysknife source deed requires review');
  if(await tx.first('SELECT company_id FROM site_company_relations WHERE parent_company_id=? LIMIT 1 FOR UPDATE',[source.id])||await tx.first("SELECT child_id FROM jarvis_entity_relations WHERE parent_kind='company' AND parent_id=? LIMIT 1 FOR UPDATE",[source.id]))throw Error('Protected Order has dependent companies; review required');
  return source;
 };
 const grant=await keys.issue({accountId:STAFF_OFFICE_ACCOUNT_ID,keyType:'staff-parent-link',scopeId:scope,authorize:verify});
 const key=(await keys.list(STAFF_OFFICE_ACCOUNT_ID)).find(k=>k.id===grant.id);
 if(key?.status==='available')await keys.consume({accountId:STAFF_OFFICE_ACCOUNT_ID,keyType:'staff-parent-link',code:key.code,targetId:CRYSKNIFE_COMPANY_ID,requestId,apply:async(tx,{keyId,scopeId})=>{
  if(scopeId!==scope)throw Error('Passive Order charter scope mismatch');const source=await verify(tx);
  const prior=await tx.first('SELECT id FROM political_passive_orders WHERE id=? OR order_key=? FOR UPDATE',[CRYSKNIFE_COMPANY_ID,'crysknife']);if(prior)throw Error('Passive Order charter already registered');
  await tx.query("INSERT INTO political_passive_orders(id,order_key,name,description,leader_account_id,parent_office,legacy_company_id,staff_key_id,created_at) VALUES(?,'crysknife',?,?,?,'emperor',?,?,?)",[CRYSKNIFE_COMPANY_ID,source.name,'Protected passive Order of the Crysknife. Fixed memorial leadership; honours membership, private boards and civic estates.',source.owner_account_id,source.id,keyId,Number(source.created_at)]);
  // Preserve legacy records, account identity and image bytes; retire company behaviour.
  await tx.query("UPDATE corrino_companies SET status='converted-order',ceo_account_id=NULL,updated_at=? WHERE id=?",[clock(),source.id]);
  await tx.query('DELETE FROM site_company_relations WHERE company_id=?',[source.id]);
  await tx.query("DELETE FROM jarvis_entity_relations WHERE child_kind='company' AND child_id=?",[source.id]);
  const motd=await tx.first("SELECT message,updated_by,updated_at FROM organisation_motd WHERE organisation_kind='company' AND organisation_id=?",[source.id]);
  if(motd)await tx.query("INSERT INTO organisation_motd(organisation_kind,organisation_id,message,updated_by,updated_at) VALUES('politics','crysknife',?,?,?) ON DUPLICATE KEY UPDATE organisation_id=VALUES(organisation_id)",[motd.message,motd.updated_by,motd.updated_at]);
  await tx.query('INSERT INTO account_audit(id,actor_id,action,details,created_at) VALUES(?,?,?,?,?)',[randomUUID(),STAFF_OFFICE_ACCOUNT_ID,'passive-order-chartered',JSON.stringify({orderId:source.id,keyId,parent:'emperor',leader:source.owner_account_id,policy:'passive-order-v1',companyRetired:true}),clock()]);
 }});
 const order=await readPassiveOrder(db,'crysknife');if(!order||order.staff_key_id!==grant.id||order.parent_office!=='emperor')throw Error('Passive Order charter requires review');
 await reconcilePassiveOrderMembers(db,{clock});return{state:'ready',orderId:order.id};
}
export async function passiveOrderRecords(db,{actor=null,clock=Date.now}={}){
 if(!db.passiveOrdersEnabled)return [];
 const candidates=await rows(db,'SELECT order_key FROM political_passive_orders ORDER BY name'),orders=[];
 for(const candidate of candidates){const o=await readPassiveOrder(db,candidate.order_key);if(o){const leader=await first(db,'SELECT a.username,a.display_name,(SELECT m.slug FROM site_memorials m WHERE m.user_id=a.id) AS memorial FROM site_accounts a WHERE a.id=?',[o.leader_account_id]);orders.push({...o,leader_username:leader.username,leader_name:leader.display_name,leader_memorial:leader.memorial});}}
 // The honours source is authoritative on every read; cached rows never retain a removed rank.
 const members=await rows(db,"SELECT o.id order_id,a.id user_id,a.username,a.display_name,(SELECT m.slug FROM site_memorials m WHERE m.user_id=a.id) AS memorial FROM political_passive_orders o JOIN site_accounts a ON a.id=o.leader_account_id OR a.role='crysknife' OR EXISTS(SELECT 1 FROM cp_account_ranks r WHERE r.user_id=a.id AND r.rank_key='crysknife') ORDER BY a.username");
 const records=[];for(const o of orders){const authority=actor?await passiveOrderAuthority(db,actor,o.id,{clock}):null;records.push({id:o.order_key,organisationId:o.id,claimOrganisationId:o.id,name:o.name,description:o.description,tag:o.order_key.toUpperCase(),kind:'politics',organisationType:'passive-order',protected:true,charterKind:'royal',parentOffice:o.parent_office,fixedLeader:true,passive:true,pvp:false,decisions:false,elections:false,emblem:'https://cp.dunerealms.com/api/company-emblems/'+o.legacy_company_id,legacyBoardId:o.legacy_company_id,bankLegacyId:o.legacy_company_id,leader:{username:o.leader_username,name:o.leader_name||o.leader_username,memorial:o.leader_memorial||null},role:authority?.localLeader?'fixed-leader':authority?.member?'member':authority?.parentOfficeholder?'mother-controller':'visitor',membership:authority?.member?{source:'honours-order-deed'}:null,capabilities:authority?.capabilities||passiveOrderCapabilities(),memberCount:members.filter(m=>m.order_id===o.id).length,members:members.filter(m=>m.order_id===o.id).map(m=>({id:m.user_id,username:m.username,name:m.display_name||m.username,memorial:m.memorial||null,role:m.user_id===o.leader_account_id?'fixed-leader':'member',title:m.user_id===o.leader_account_id?'Fixed memorial leader':'Order member'})),deedPolicy:CRYSKNIFE_DEED_POLICY});}return records;
}
