import {createHash} from 'node:crypto';
import {OFFICIAL_ACCOUNT} from './official-account.mjs';
import {createStaffHomeBlockKeys} from './staff-homeblock-keys.mjs';
const first=async(db,sql,args=[])=>db.first?db.first(sql,args):(await db.query(sql,args))[0]||null;
const digest=value=>createHash('sha256').update(value).digest('hex');
export async function ownerHomeBlockAuthority(db,clanId=null,kind='clan'){
 if(!['clan','company'].includes(kind))throw Error('Choose a clan or company Home Block');
 const actor=await first(db,"SELECT a.id,a.username FROM site_accounts a JOIN org_control_principals p ON p.user_id=a.id WHERE a.id=? AND a.username='unimatrix999' AND a.password_hash NOT LIKE '!%' AND p.principal_kind='owner'",[OFFICIAL_ACCOUNT.ownerId]);
 if(!actor)throw Error('Existing protected Owner authority required');
 const clans=kind==='clan'?await db.query('SELECT id,name FROM site_clans WHERE owner_id=? AND active=1',[actor.id]):await db.query("SELECT c.id,c.name FROM corrino_companies c JOIN site_company_deeds d ON d.company_id=c.id WHERE d.owner_account_id=? AND c.status='active' AND EXISTS(SELECT 1 FROM site_company_members m WHERE m.company_id=c.id AND m.user_id=d.owner_account_id)",[actor.id]);
 if(clans.length!==1||clanId&&clans[0].id!==clanId)throw Error('Exactly one matching active owned '+kind+' required');
 return {actor,clan:clans[0]};
}
export async function ownerHomeBlockPlan(db,kind='clan'){
 const {actor,clan}=await ownerHomeBlockAuthority(db,null,kind);
 const row=kind==='clan'?await first(db,"SELECT snapshot_json,revision FROM site_claim_registry WHERE organisation_kind='clan' AND organisation_id=?",[clan.id]):await first(db,"SELECT snapshot_json,revision FROM site_claim_registry WHERE organisation_kind='company' AND organisation_id=?",[clan.id]);
 if(!row||!JSON.parse(row.snapshot_json).homeBlock)throw Error('The '+kind+' has no Home Block to release');
 return {actorId:actor.id,...(kind==='clan'?{clanId:clan.id,clanName:clan.name}:{kind,companyId:clan.id,companyName:clan.name}),revision:Number(row.revision),snapshotHash:digest(row.snapshot_json),homeBlockId:JSON.parse(row.snapshot_json).homeBlock.id};
}
export async function applyOwnerHomeBlockRelease(db,keys,plan,{requestId}={}){
 const kind=plan.kind||'clan',id=kind==='company'?plan.companyId:plan.clanId;
 const {actor}=await ownerHomeBlockAuthority(db,id,kind);
 if(plan.actorId!==actor.id)throw Error('Owner release plan identity mismatch');
 const prior=await first(db,"SELECT fields_json,manifest_json,state FROM jarvis_generated_instructions WHERE request_id=? AND action_id='claims.remove-homeblock'",[requestId]);
 if(prior){const fields=JSON.parse(prior.fields_json),manifest=JSON.parse(prior.manifest_json);if(fields.kind!==kind||fields.id!==id||fields.expectedRevision!==plan.revision||manifest.actorId!==actor.id||manifest.snapshotHash!==plan.snapshotHash)throw Error('Release reference belongs to another instruction');}
 else{const current=await ownerHomeBlockPlan(db,kind);if(JSON.stringify(current)!==JSON.stringify(plan))throw Error('Home Block changed; review a fresh release plan');}
 const service=createStaffHomeBlockKeys(db,keys,{authorizeStaff:async(user,tx)=>{
  await tx.query('SELECT id FROM site_accounts WHERE id=? FOR UPDATE',[actor.id]);
  await tx.query('SELECT user_id FROM org_control_principals WHERE user_id=? FOR SHARE',[actor.id]);
  if(kind==='clan')await tx.query('SELECT id FROM site_clans WHERE id=? FOR UPDATE',[id]);
  else{await tx.query('SELECT id FROM corrino_companies WHERE id=? FOR UPDATE',[id]);await tx.query('SELECT company_id FROM site_company_deeds WHERE company_id=? FOR UPDATE',[id]);await tx.query('SELECT user_id FROM site_company_members WHERE company_id=? AND user_id=? FOR SHARE',[id,actor.id]);}
  if(!prior){const current=await first(tx,'SELECT snapshot_json,revision FROM site_claim_registry WHERE organisation_kind=? AND organisation_id=?',[kind,id]);if(!current||Number(current.revision)!==plan.revision||digest(current.snapshot_json)!==plan.snapshotHash)throw Error('Home Block changed; review a fresh release plan');}
  return user.id===(await ownerHomeBlockAuthority(tx,id,kind)).actor.id;
 }});
 const key=await service.issue(actor,{kind,id,expectedRevision:plan.revision,ticketId:'owner-home-reset',reason:'Owner requested a free Home Block reset',requestId});
 await service.apply(actor,{keyId:key.keyId,requestId});
 const saved=await first(db,'SELECT manifest_json FROM jarvis_generated_instructions WHERE key_id=?',[key.keyId]);
 return {released:true,...JSON.parse(saved.manifest_json).receipt};
}
