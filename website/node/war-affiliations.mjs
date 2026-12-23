import {randomUUID} from 'node:crypto';
import {entityParent,setEntityParent} from './entity-relations.mjs';

export const WAR_AFFILIATION_SCHEMA=`CREATE TABLE IF NOT EXISTS jarvis_war_affiliations(operation_id CHAR(36) NOT NULL,child_kind VARCHAR(12) NOT NULL,child_id CHAR(36) NOT NULL,parent_kind VARCHAR(12) NOT NULL,parent_id VARCHAR(36) NOT NULL,key_id CHAR(36) NOT NULL,installed_request_id CHAR(36) NOT NULL UNIQUE,previous_json TEXT NOT NULL,state VARCHAR(16) NOT NULL,created_at BIGINT NOT NULL,ended_at BIGINT NULL,PRIMARY KEY(operation_id,child_kind,child_id))`;
const uuid=v=>typeof v==='string'&&/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(v);
const invalid=message=>{throw Object.assign(Error(message),{status:409});};
async function guard(tx){if(!await tx.first('SELECT id FROM jarvis_entity_relation_guard WHERE id=1 FOR UPDATE'))throw Error('Entity relation guard unavailable');}
async function previousParent(tx,kind,id){
 const current=await entityParent(tx,kind,id);if(current)return current;
 if(kind==='company'){const old=await tx.first('SELECT parent_company_id,relation_origin FROM site_company_relations WHERE company_id=?',[id]);return old?{parent_kind:'company',parent_id:old.parent_company_id,relation_origin:old.relation_origin}:null;}
 const old=await tx.first('SELECT parent_clan_id FROM site_clan_deeds WHERE clan_id=?',[id]);return old?.parent_clan_id?{parent_kind:'clan',parent_id:old.parent_clan_id,relation_origin:'created'}:null;
}

// Transaction primitives, not web actions. The campaign/office adapter must
// validate the live MILCLAN deed and authority before calling either function.
// Attach the existing mother only; every original nested child link stays intact.
export async function attachWarSupermother(tx,{operationId,childKind,childId,parentKind,parentId,keyId,requestId,actorId,now=Date.now()}){
 if(!uuid(operationId)||!['clan','company'].includes(childKind)||childKind!==parentKind&&parentKind!=='politics')invalid('A military affiliation requires a matching mother or political office.');
 await guard(tx);
 const prior=await tx.first('SELECT * FROM jarvis_war_affiliations WHERE operation_id=? AND child_kind=? AND child_id=? FOR UPDATE',[operationId,childKind,childId]);
 if(prior){if(prior.parent_kind!==parentKind||prior.parent_id!==parentId||prior.key_id!==keyId||prior.installed_request_id!==requestId)invalid('Military affiliation reference conflict.');return {state:prior.state,replayed:true};}
 const previous=await previousParent(tx,childKind,childId);
 if(previous?.parent_kind===parentKind&&previous.parent_id===parentId)invalid('The organisation already belongs to that mother.');
 if(previous?.relation_origin==='war')invalid('End the existing military affiliation first.');
 await setEntityParent(tx,{childKind,childId,parentKind,parentId,origin:'war',keyId,requestId,actorId,now});
 await tx.query("INSERT INTO jarvis_war_affiliations VALUES(?,?,?,?,?,?,?,?,'active',?,NULL)",[operationId,childKind,childId,parentKind,parentId,keyId,requestId,JSON.stringify(previous),now]);
 return {state:'active',replayed:false};
}

export async function endWarSupermother(tx,{operationId,childKind,childId,actorId,now=Date.now()}){
 if(!uuid(operationId)||!uuid(actorId)||!['clan','company'].includes(childKind)||!uuid(childId))invalid('Invalid military affiliation.');
 await guard(tx);
 const row=await tx.first('SELECT * FROM jarvis_war_affiliations WHERE operation_id=? AND child_kind=? AND child_id=? FOR UPDATE',[operationId,childKind,childId]);
 if(!row)invalid('Military affiliation not found.');
 if(row.state!=='active')return {state:row.state,replayed:true};
 const current=await entityParent(tx,childKind,childId);
 const owned=current?.request_id===row.installed_request_id&&current.key_id===row.key_id&&current.relation_origin==='war'&&current.parent_kind===row.parent_kind&&current.parent_id===row.parent_id;
 if(!owned){await tx.query("UPDATE jarvis_war_affiliations SET state='superseded',ended_at=? WHERE operation_id=? AND child_kind=? AND child_id=?",[now,operationId,childKind,childId]);return {state:'superseded',replayed:false};}
 const previous=JSON.parse(row.previous_json);
 if(previous){
  await setEntityParent(tx,{childKind,childId,parentKind:previous.parent_kind,parentId:previous.parent_id,origin:previous.relation_origin||'created',keyId:previous.key_id||row.key_id,requestId:randomUUID(),actorId,now});
 }else{
  await tx.query('DELETE FROM jarvis_entity_relations WHERE child_kind=? AND child_id=?',[childKind,childId]);
  if(childKind==='company'){await tx.query('DELETE FROM site_company_relations WHERE company_id=?',[childId]);await tx.query('UPDATE site_company_deeds SET version=version+1,updated_at=? WHERE company_id=?',[now,childId]);}
  else await tx.query('UPDATE site_clan_deeds SET parent_clan_id=NULL,version=version+1,updated_at=? WHERE clan_id=?',[now,childId]);
 }
 await tx.query('INSERT INTO account_audit(id,actor_id,action,details,created_at) VALUES(?,?,?,?,?)',[randomUUID(),actorId,'war-affiliation-ended',JSON.stringify({operationId,childKind,childId,keyId:row.key_id,restored:previous?{kind:previous.parent_kind,id:previous.parent_id}:null}),now]);
 await tx.query("UPDATE jarvis_war_affiliations SET state='restored',ended_at=? WHERE operation_id=? AND child_kind=? AND child_id=?",[now,operationId,childKind,childId]);
 return {state:'restored',replayed:false};
}
