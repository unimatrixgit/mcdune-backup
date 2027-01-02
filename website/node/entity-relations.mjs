import {randomUUID} from 'node:crypto';import {PUBLIC_OFFICES} from './public-government.mjs';
export const ENTITY_RELATION_SCHEMA=`CREATE TABLE IF NOT EXISTS jarvis_entity_relations(child_kind VARCHAR(12) NOT NULL,child_id CHAR(36) NOT NULL,parent_kind VARCHAR(12) NOT NULL,parent_id VARCHAR(36) NOT NULL,relation_origin VARCHAR(16) NOT NULL,key_id CHAR(36) NOT NULL,request_id CHAR(36) NOT NULL UNIQUE,actor_id CHAR(36) NOT NULL,created_at BIGINT NOT NULL,PRIMARY KEY(child_kind,child_id))`;
export const ENTITY_RELATION_GUARD_SCHEMA='CREATE TABLE IF NOT EXISTS jarvis_entity_relation_guard(id INTEGER PRIMARY KEY)';
const first=(db,sql,args=[])=>db.first?db.first(sql,args):db.prepare(sql).bind(...args).first();
const uuid=v=>typeof v==='string'&&/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(v);
export async function currentOfficeController(db,key,now=Date.now()){
 const o=PUBLIC_OFFICES.find(o=>o.key===key);if(!o)return null;
 const kinds=o.kind==='bene'?['bene','house']:o.kind==='guild'?['guild','court']:[o.kind];
 const args=[o.faction,o.office,now,now,...kinds],sql="SELECT t.id,t.user_id FROM political_office_terms t JOIN site_accounts a ON a.id=t.user_id AND a.password_hash NOT LIKE '!%' WHERE t.faction=? AND t.office=? AND t.outcome='winner' AND t.starts_at<=? AND t.expires_at>? AND t.kind IN ("+kinds.map(()=>'?').join(',')+")";
 const rows=db.query?await db.query(sql,args):(await db.prepare(sql).bind(...args).all()).results;return rows.length===1?{userId:rows[0].user_id,termId:rows[0].id}:null;
}
export async function entityParent(db,kind,id){return first(db,'SELECT * FROM jarvis_entity_relations WHERE child_kind=? AND child_id=?',[kind,id]);}
export async function entityControllers(db,kind,id,{clock=Date.now}={}){
 const users=new Set(),seen=new Set();let current={kind,id};
 for(let n=0;n<32;n++){
  const identity=current.kind+':'+current.id;if(seen.has(identity))throw Error('Entity hierarchy cycle');seen.add(identity);
  if(current.kind==='politics'){const office=await currentOfficeController(db,current.id,clock());if(office)users.add(office.userId);return [...users];}
  let parent=await entityParent(db,current.kind,current.id);
  if(!parent&&current.kind==='company'){const old=await first(db,'SELECT parent_company_id FROM site_company_relations WHERE company_id=?',[current.id]);if(old)parent={parent_kind:'company',parent_id:old.parent_company_id};}
  if(!parent&&current.kind==='clan'){const old=await first(db,'SELECT parent_clan_id FROM site_clan_deeds WHERE clan_id=?',[current.id]);if(old?.parent_clan_id)parent={parent_kind:'clan',parent_id:old.parent_clan_id};}
  if(!parent)return [...users];current={kind:parent.parent_kind,id:parent.parent_id};
  if(current.kind==='company'){const owner=await first(db,"SELECT d.owner_account_id,c.status,d.charter_kind FROM corrino_companies c JOIN site_company_deeds d ON d.company_id=c.id WHERE c.id=?",[current.id]);if(!owner||owner.status!=='active'||!['original','royal'].includes(owner.charter_kind))return [...users];if(!await first(db,"SELECT m.user_id FROM site_company_members m JOIN site_accounts a ON a.id=m.user_id AND a.password_hash NOT LIKE '!%' WHERE m.company_id=? AND m.user_id=?",[current.id,owner.owner_account_id]))throw Error('Parent company deed requires review');users.add(owner.owner_account_id);}
  else if(current.kind==='clan'){const owner=await first(db,"SELECT c.owner_id FROM site_clans c JOIN site_clan_members m ON m.clan_id=c.id AND m.user_id=c.owner_id JOIN site_game_links l ON l.user_id=m.user_id AND l.minecraft_uuid=m.minecraft_uuid JOIN site_accounts a ON a.id=m.user_id AND a.password_hash NOT LIKE '!%' WHERE c.id=? AND c.active=1",[current.id]);if(!owner)return [...users];users.add(owner.owner_id);}
 }
 throw Error('Entity hierarchy exceeds supported depth');
}
// Internal transaction primitive: the caller must validate its deed/key and both parties.
export async function setEntityParent(tx,{childKind,childId,parentKind,parentId,origin,keyId,requestId,actorId,now=Date.now()}){
 if(!['company','clan'].includes(childKind)||!['company','clan','politics'].includes(parentKind)||!uuid(childId)||!uuid(keyId)||!uuid(requestId)||!uuid(actorId)||!['created','purchase','submission','conquest','staff','war'].includes(origin)||parentKind!=='politics'&&!uuid(parentId)||parentKind==='politics'&&!PUBLIC_OFFICES.some(o=>o.key===parentId))throw TypeError('Invalid parent deed instruction');
 if(!await tx.first('SELECT id FROM jarvis_entity_relation_guard WHERE id=1 FOR UPDATE'))throw Error('Entity relation guard unavailable');
 const lock=await tx.first(childKind==='company'?'SELECT owner_account_id FROM site_company_deeds WHERE company_id=? FOR UPDATE':'SELECT owner_id FROM site_clans WHERE id=? AND active=1 FOR UPDATE',[childId]);if(!lock)throw Error('Child deed unavailable');
 let next={kind:parentKind,id:parentId};const seen=new Set([childKind+':'+childId]);
 for(let n=0;n<32;n++){const node=next.kind+':'+next.id;if(seen.has(node))throw Error('Parent deed would create a cycle');seen.add(node);if(next.kind==='politics')break;const valid=await tx.first(next.kind==='company'?"SELECT c.id FROM corrino_companies c JOIN site_company_deeds d ON d.company_id=c.id WHERE c.id=? AND c.status='active' AND d.charter_kind IN ('original','royal') FOR UPDATE":"SELECT c.id FROM site_clans c JOIN site_clan_charters d ON d.clan_id=c.id WHERE c.id=? AND c.active=1 AND d.charter_kind IN ('original','royal') FOR UPDATE",[next.id]);if(!valid)throw Error('Parent deed unavailable');let p=await tx.first('SELECT * FROM jarvis_entity_relations WHERE child_kind=? AND child_id=? FOR UPDATE',[next.kind,next.id]);if(!p&&next.kind==='company'){const old=await tx.first('SELECT parent_company_id FROM site_company_relations WHERE company_id=?',[next.id]);if(old)p={parent_kind:'company',parent_id:old.parent_company_id};}if(!p&&next.kind==='clan'){const old=await tx.first('SELECT parent_clan_id FROM site_clan_deeds WHERE clan_id=?',[next.id]);if(old?.parent_clan_id)p={parent_kind:'clan',parent_id:old.parent_clan_id};}if(!p)break;if(n===31)throw Error('Parent hierarchy too deep');next={kind:p.parent_kind,id:p.parent_id};}
 const old=await entityParent(tx,childKind,childId);if(old?.request_id===requestId){if(old.parent_kind!==parentKind||old.parent_id!==parentId||old.key_id!==keyId)throw Error('Parent instruction reference conflict');return {replayed:true};}
 await tx.query('INSERT INTO jarvis_entity_relations(child_kind,child_id,parent_kind,parent_id,relation_origin,key_id,request_id,actor_id,created_at) VALUES(?,?,?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE parent_kind=VALUES(parent_kind),parent_id=VALUES(parent_id),relation_origin=VALUES(relation_origin),key_id=VALUES(key_id),request_id=VALUES(request_id),actor_id=VALUES(actor_id),created_at=VALUES(created_at)',[childKind,childId,parentKind,parentId,origin,keyId,requestId,actorId,now]);
 if(childKind==='company'){await tx.query('DELETE FROM site_company_relations WHERE company_id=?',[childId]);if(parentKind==='company')await tx.query('INSERT INTO site_company_relations(company_id,parent_company_id,relation_origin,updated_at) VALUES(?,?,?,?)',[childId,parentId,origin,now]);await tx.query('UPDATE site_company_deeds SET version=version+1,updated_at=? WHERE company_id=?',[now,childId]);}
 else await tx.query('UPDATE site_clan_deeds SET parent_clan_id=?,version=version+1,updated_at=? WHERE clan_id=?',[parentKind==='clan'?parentId:null,now,childId]);
 await tx.query('INSERT INTO account_audit(id,actor_id,action,details,created_at) VALUES(?,?,?,?,?)',[randomUUID(),actorId,'entity-parent-changed',JSON.stringify({childKind,childId,parentKind,parentId,origin,keyId,requestId}),now]);return {replayed:false};
}
