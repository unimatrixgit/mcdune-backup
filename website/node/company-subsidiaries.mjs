import {createHash} from 'node:crypto';
import {companyId,readCompanyDeed,recordInitialCompanyDeed} from './company-deeds.mjs';
import {validateCompanyInput} from './company-registry.mjs';
const fault=(message,status=409)=>Object.assign(Error(message),{status});
export async function createCompanySubsidiary(db,keys,user,parentId,input,{clock=Date.now}={}){
 if(!keys)throw fault('Subsidiary keys are unavailable.',503);
 if(!companyId(parentId)||!companyId(input?.requestId)||input.confirmed!==true||!Number.isSafeInteger(input.version)||input.version<1||Object.keys(input).some(k=>!['action','slug','name','description','version','requestId','confirmed'].includes(k)))throw fault('Review and confirm the subsidiary instruction.',400);
 const details=validateCompanyInput(input);if(/[\x00-\x1f\x7f]/.test(details.name)||/[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]/.test(details.description))throw fault('Remove control characters from the company details.',400);
 const parent=await readCompanyDeed(db,parentId);if(parent.company.owner_account_id!==user.id||parent.company.status!=='active'||!['original','royal'].includes(parent.company.charter_kind))throw fault('The current owner of a Keyed or Royal parent company must found the subsidiary.',403);
 const fingerprint=createHash('sha256').update(JSON.stringify([parentId,user.id,details])).digest('hex'),childId=input.requestId;
 const prior=await db.prepare('SELECT company_id,actor_id,action,details_json FROM corrino_company_events WHERE id=?').bind(input.requestId).first();
 if(prior){if(prior.actor_id!==user.id||prior.action!=='subsidiary-registration'||JSON.parse(prior.details_json).fingerprint!==fingerprint)throw fault('Instruction reference already used.');return{ok:true,companyId:prior.company_id,replayed:true};}
 const authorize=async tx=>{const current=await tx.first("SELECT c.status,d.owner_account_id,d.charter_kind,d.version FROM corrino_companies c JOIN site_company_deeds d ON d.company_id=c.id WHERE c.id=? FOR UPDATE",[parentId]);if(!current||current.status!=='active'||current.owner_account_id!==user.id||!['original','royal'].includes(current.charter_kind)||Number(current.version)!==input.version)throw fault('The parent deed changed. Refresh before creating a subsidiary.');if(!await tx.first("SELECT id FROM site_accounts WHERE id=? AND password_hash NOT LIKE '!%'",[user.id])||!await tx.first('SELECT minecraft_uuid FROM site_game_links WHERE user_id=?',[user.id]))throw fault('Current linked owner access is required.',403);};
 const grant=await keys.issue({accountId:user.id,keyType:'company-subsidiary',scopeId:'parent:'+parentId+':'+childId,authorize});
 const key=(await keys.list(user.id)).find(k=>k.id===grant.id);if(!key?.code||key.status!=='available')throw fault('The subsidiary key requires review.');
 const result=await keys.consume({accountId:user.id,keyType:'company-subsidiary',code:key.code,targetId:childId,requestId:input.requestId,apply:async(tx,context)=>{
  if(context.scopeId!=='parent:'+parentId+':'+childId)throw fault('Subsidiary key does not match this parent.');await authorize(tx);const now=clock();
  await tx.query("INSERT INTO corrino_companies(id,slug,name,description,founded_by,ceo_account_id,status,created_at,updated_at) VALUES(?,?,?,?,?,NULL,'active',?,?)",[childId,details.slug,details.name,details.description,user.id,now,now]);
  await recordInitialCompanyDeed(tx,{id:childId,founded_by:user.id},now);
  await tx.query("INSERT INTO site_company_relations(company_id,parent_company_id,relation_origin,updated_at) VALUES(?,?,'created',?)",[childId,parentId,now]);
  await tx.query('INSERT INTO corrino_company_events(id,company_id,action,actor_id,details_json,created_at) VALUES(?,?,?,?,?,?)',[input.requestId,childId,'subsidiary-registration',user.id,JSON.stringify({fingerprint,parentId,keyId:context.keyId}),now]);
 }});return{ok:true,companyId:childId,replayed:result.replayed};
}
