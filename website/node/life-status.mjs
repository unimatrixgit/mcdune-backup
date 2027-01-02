import {randomUUID} from 'node:crypto';
import {identity} from './auth.mjs';
import {can} from './permissions.mjs';
import {organisationSubject,OFFICIAL_ACCOUNT} from './official-account.mjs';
export async function initializeLifeStatus(db){await db.prepare(`CREATE TABLE IF NOT EXISTS site_life_status (
 user_id CHAR(36) PRIMARY KEY, status VARCHAR(16) NOT NULL, version INTEGER NOT NULL,
 updated_by CHAR(36) NOT NULL, updated_at BIGINT NOT NULL,
 FOREIGN KEY(user_id) REFERENCES site_accounts(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`).run();}
const reply=(body,status=200)=>Response.json(body,{status,headers:{'Cache-Control':'no-store'}});
const fail=(message,status=409)=>Object.assign(Error(message),{status});
const uuid=v=>typeof v==='string'&&/^[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(v);
async function authority(tx,id){
 const actor=await tx.first("SELECT id FROM site_accounts WHERE id=? AND password_hash NOT LIKE '!%' FOR SHARE",[id]);
 if(!actor)return false;
 const subject=await organisationSubject(tx,id,{lock:true});
 const principal=await tx.first('SELECT principal_kind FROM org_control_principals WHERE user_id=? FOR SHARE',[subject.userId]);
 return ['owner','executive','service'].includes(principal?.principal_kind);
}
export function createLifeStatus(db,{origin,authenticate=identity,authorize=can,clock=Date.now}={}){return async request=>{
 const actor=await authenticate(request,db);if(!actor)return reply({message:'Sign in first.'},401);
 if(!await authorize(db,actor,'web.accounts.view'))return reply({message:'Account directory permission required.'},403);
 const url=new URL(request.url);
 if(request.method==='GET'){
  const id=url.searchParams.get('userId');if(!uuid(id))return reply({message:'Select a citizen.'},400);
  return db.transaction(async tx=>{
   if(!await authority(tx,actor.id))return reply({canEdit:false});
   const row=await tx.first('SELECT status,version FROM site_life_status WHERE user_id=?',[id]);
   const memorial=await tx.first('SELECT slug FROM site_memorials WHERE user_id=?',[id]);
   return reply({canEdit:true,status:row?.status||'not_recorded',version:Number(row?.version||0),memorial:memorial?'/memorial/'+memorial.slug:null});
  });
 }
 if(request.method!=='POST')return reply({message:'Method not allowed.'},405);
 if(request.headers.get('origin')!==origin)return reply({message:'Origin rejected.'},403);
 let body;try{body=await request.json();}catch{return reply({message:'Invalid JSON.'},400);}
 if(!body||!uuid(body.userId)||!['deceased','living'].includes(body.status)||!Number.isSafeInteger(body.version)||body.version<0||typeof body.confirm!=='string'||typeof body.reason!=='string'||body.reason.trim().length<3||body.reason.length>500)return reply({message:'Status, confirmation, version and reason required.'},400);
 try{return await db.transaction(async tx=>{
  if(!await authority(tx,actor.id))throw fail('Only the Big Four may change this field.',403);
  const target=await tx.first("SELECT a.id,a.username,a.display_name,p.game_link_exempt FROM site_accounts a LEFT JOIN site_account_policies p ON p.user_id=a.id WHERE a.id=? FOR UPDATE",[body.userId]);
  if(!target)throw fail('Account not found.',404);
  if(target.id===OFFICIAL_ACCOUNT.id||target.game_link_exempt)throw fail('This field is only for human community members.',403);
  if(body.confirm!==target.username)throw fail('Type the exact username to confirm.',400);
  const before=await tx.first('SELECT status,version FROM site_life_status WHERE user_id=? FOR UPDATE',[target.id]);
  if(before?.status===body.status)return reply({ok:true,changed:false});
  if(Number(before?.version||0)!==body.version)throw fail('The record changed. Refresh before saving.');
  let memorial=await tx.first('SELECT slug FROM site_memorials WHERE user_id=?',[target.id]);
  if(body.status==='deceased'&&!memorial){
   const slug=target.username.toLowerCase().replaceAll('_','-')+'-'+target.id.slice(0,8);
   await tx.query('INSERT INTO site_memorials(slug,user_id,title,summary) VALUES(?,?,?,?)',[slug,target.id,target.display_name+' — Community Memorial','A community remembrance maintained by DuneRealms. Share a respectful memory or message below.']);
   memorial={slug};
  }
  await tx.query('INSERT INTO site_life_status(user_id,status,version,updated_by,updated_at) VALUES(?,?,?,?,?) ON DUPLICATE KEY UPDATE status=VALUES(status),version=VALUES(version),updated_by=VALUES(updated_by),updated_at=VALUES(updated_at)',[target.id,body.status,Number(before?.version||0)+1,actor.id,clock()]);
  await tx.query('INSERT INTO account_audit(id,actor_id,action,details,created_at) VALUES(?,?,?,?,?)',[randomUUID(),actor.id,'citizen-life-status',JSON.stringify({targetId:target.id,before:before?.status||null,status:body.status,reason:body.reason.trim(),memorial:memorial?.slug||null}),clock()]);
  return reply({ok:true,changed:true,memorial:body.status==='deceased'&&memorial?'/memorial/'+memorial.slug:null});
 });}catch(e){if(e.status)return reply({message:e.message},e.status);throw e;}
};}
