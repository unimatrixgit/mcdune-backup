import {issueClanSubhouseKey} from '../node/subhouse-keys.mjs';
import {identity} from '../node/auth.mjs';
import {accessFor} from '../node/permissions.mjs';
import {ensureOriginalKeys} from '../node/organisation-key-service.mjs';
import {upgradeOriginalClan} from '../node/clan-key-upgrade.mjs';
import {OrganisationKeyError} from '../node/organisation-keys.mjs';
import {privateKeyPresentation} from '../node/organisation-key-policy.mjs';
export function createClanKeyReceipts(db,{authenticate=r=>identity(r,db),access=u=>accessFor(db,u),keys=null,origin='https://cp.dunerealms.com'}={}){return async request=>{
 const reply=(data,status=200)=>Response.json(data,{status,headers:{'Cache-Control':'private, no-store',Vary:'Cookie'}});
 if(!['GET','POST'].includes(request.method))return reply({message:'Method not allowed.'},405);
 if(new URL(request.url).search)return reply({message:'Account overrides are not accepted.'},400);
 const user=await authenticate(request);if(!user)return reply({message:'Sign in to open your private register.'},401);
 if(request.method==='POST'){
  if(request.headers.get('origin')!==origin)return reply({message:'Request origin rejected.'},403);
  if(!(await access(user)).nodes.includes('web.menu.game'))return reply({message:'Game account access required.'},403);
  if(!keys)return reply({message:'Founding codes are temporarily unavailable.'},503);
  let body;try{body=await request.json();}catch{return reply({message:'Invalid request.'},400);}
  if(body?.action==='issue-subhouse'){if(body.confirmed!==true||Object.keys(body).some(k=>!['action','parentClanId','requestId','confirmed'].includes(k)))return reply({message:'Confirm the mother-deed key request.'},400);try{const result=await issueClanSubhouseKey(db,keys,user,body);return reply({ok:true,keyId:result.id,created:result.created});}catch(error){if(error instanceof TypeError)return reply({message:error.message},400);if(error instanceof OrganisationKeyError)return reply({message:error.message},409);throw error;}}
  if(!body||typeof body!=='object'||Object.keys(body).some(k=>!['code','clanId','version','requestId','confirmed'].includes(k)))return reply({message:'Invalid founding request.'},400);
  try{const result=await upgradeOriginalClan(db,keys,user,body);return reply({ok:true,charter:'original',clanId:result.targetId,replayed:result.replayed});}
  catch(error){if(error instanceof TypeError)return reply({message:error.message},400);if(error instanceof OrganisationKeyError)return reply({message:error.message},409);throw error;}
 }
 if(keys)await ensureOriginalKeys(keys,user.id);
 const secrets=keys?new Map((await keys.list(user.id)).map(r=>[r.id,r])):new Map();
 const {results}=await db.prepare("SELECT k.id,k.key_type,k.created_at,k.used_at,k.expires_at,k.revoked_at,k.target_id,c.name,c.tag,ch.charter_kind FROM organisation_keys k LEFT JOIN site_clans c ON c.id=k.target_id AND k.key_type IN ('clan-founding','clan-subhouse','political-appointment') LEFT JOIN site_clan_charters ch ON ch.clan_id=c.id WHERE k.account_id=? AND k.key_type IN ('clan-founding','company-founding','political-appointment','political-clan','clan-subhouse','company-subsidiary','xp-correction','xp-transfer') ORDER BY k.created_at,k.id LIMIT 100").bind(user.id).all();
 if(db.companyDeedsEnabled){const ids=[...new Set(results.filter(r=>['company-founding','company-subsidiary'].includes(r.key_type)&&r.target_id).map(r=>r.target_id))];if(ids.length){const {results:companies}=await db.prepare('SELECT c.id,c.name,d.charter_kind FROM corrino_companies c JOIN site_company_deeds d ON d.company_id=c.id WHERE c.id IN ('+ids.map(()=>'?').join(',')+')').bind(...ids).all();const map=new Map(companies.map(c=>[c.id,c]));for(const record of results)if(['company-founding','company-subsidiary'].includes(record.key_type)&&map.has(record.target_id))Object.assign(record,{name:map.get(record.target_id).name,charter_kind:map.get(record.target_id).charter_kind});}}
 return reply({keys:results.map(r=>({id:r.id,...privateKeyPresentation(r.key_type),type:r.key_type==='clan-founding'?'clan':r.key_type==='company-founding'?'company':r.key_type==='political-clan'?'politics-clan':r.key_type==='clan-subhouse'?'subhouse':r.key_type==='company-subsidiary'?'subsidiary':r.key_type==='xp-correction'?'xp-correction':r.key_type==='xp-transfer'?'xp-transfer':'politics',createdAt:Number(r.created_at),status:r.revoked_at!=null?'Revoked':r.used_at!=null?'Applied':r.expires_at!=null&&Number(r.expires_at)<=Date.now()?'Expired':keys?'Available':'Issued',clan:r.name||null,clanId:r.target_id,charter:r.charter_kind||null,code:privateKeyPresentation(r.key_type).showCode?(secrets.get(r.id)?.code||null):null,edition:secrets.get(r.id)?.edition||null}))});
};}
