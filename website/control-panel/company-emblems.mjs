import {randomUUID} from 'node:crypto';
import {identity} from '../node/auth.mjs';
import {companyId,readCompanyDeed,companyDeedView} from '../node/company-deeds.mjs';
import {normalizeClanImage} from './clan-emblems.mjs';
export const COMPANY_EMBLEM_SCHEMA=`CREATE TABLE IF NOT EXISTS site_company_emblems (company_id CHAR(36) PRIMARY KEY,image_blob MEDIUMBLOB NULL,version INT NOT NULL DEFAULT 0,updated_by CHAR(36) NOT NULL,updated_at BIGINT NOT NULL,FOREIGN KEY(company_id) REFERENCES corrino_companies(id))`;
export const companyEmblemUrl=(id,version=0)=>'https://cp.dunerealms.com/api/company-emblems/'+encodeURIComponent(id)+'?v='+Number(version);
const fail=(message,status)=>Object.assign(Error(message),{status});
function reader(tx){return{prepare(sql){let args=[];return{bind(...values){args=values;return this;},first:()=>tx.first(sql,args),all:async()=>({results:await tx.query(sql,args)})};}};}
// Same raster normalizer, size limits and optimistic versioning as Clan emblems.
// Company authority stays in the Company deed adapter, never Clan SQL.
export function createCompanyEmblems(db,{origin='https://cp.dunerealms.com',authenticate=r=>identity(r,db),normalize=normalizeClanImage}={}){return async request=>{
 const id=new URL(request.url).pathname.split('/').at(-1),reply=(v,status=200)=>Response.json(v,{status,headers:{'Cache-Control':'no-store'}});
 if(!companyId(id))return reply({message:'Company not found.'},404);
 try{
  if(request.method==='GET'){
   const row=await db.prepare("SELECT e.image_blob FROM corrino_companies c LEFT JOIN site_company_emblems e ON e.company_id=c.id WHERE c.id=? AND c.status IN ('active','converted-order')").bind(id).first();
   if(!row)return reply({message:'Company not found.'},404);
   return row.image_blob?new Response(row.image_blob,{headers:{'Content-Type':'image/webp','Cache-Control':'public,max-age=60','X-Content-Type-Options':'nosniff'}}):Response.redirect('https://www.dunerealms.com/assets/guild.webp',302);
  }
  if(!['POST','DELETE'].includes(request.method))return reply({message:'Method not allowed.'},405);
  if(request.headers.get('origin')!==origin)throw fail('Origin rejected.',403);
  const user=await authenticate(request);if(!user)throw fail('Sign in to manage the company emblem.',401);
  const deed=await readCompanyDeed(db,id);if(!companyDeedView(deed,user.id).canManage||deed.company.status!=='active')throw fail('Current company management is required.',403);
  const expected=request.headers.get('if-match');if(!/^"\d{1,9}"$/.test(expected||''))throw fail('Reload the current company image before editing.',400);
  let bytes=null;
  if(request.method==='POST'){
   if(!/^image\/(png|jpeg|webp)$/.test(request.headers.get('content-type')||''))throw fail('Upload a PNG, JPEG or WebP image.',415);
   const stream=request.body?.getReader();if(!stream)throw fail('Choose an image.',400);const chunks=[];let size=0;
   while(true){const {done,value}=await stream.read();if(done)break;size+=value.length;if(size>2097152){await stream.cancel();throw fail('Maximum image size is 2 MB.',413);}chunks.push(Buffer.from(value));}
   try{bytes=await normalize(Buffer.concat(chunks));}catch(error){throw fail(error.message,400);}
  }
  return await db.transaction(async tx=>{
   await tx.first('SELECT id FROM corrino_companies WHERE id=? FOR UPDATE',[id]);await tx.first('SELECT company_id FROM site_company_deeds WHERE company_id=? FOR UPDATE',[id]);
   const fresh=await authenticate(request),current=await readCompanyDeed(reader(tx),id);
   if(fresh?.id!==user.id||!companyDeedView(current,user.id).canManage||current.company.status!=='active')throw fail('Company authority or session changed.',403);
   const prior=await tx.first('SELECT version FROM site_company_emblems WHERE company_id=? FOR UPDATE',[id]),version=Number(prior?.version||0);if(version!==Number(expected.slice(1,-1)))throw fail('The emblem changed. Reload before replacing it.',409);
   const now=Date.now();await tx.query('INSERT INTO site_company_emblems(company_id,image_blob,version,updated_by,updated_at) VALUES(?,?,?,?,?) ON DUPLICATE KEY UPDATE image_blob=VALUES(image_blob),version=VALUES(version),updated_by=VALUES(updated_by),updated_at=VALUES(updated_at)',[id,bytes,version+1,user.id,now]);
   await tx.query('INSERT INTO corrino_company_events(id,company_id,action,actor_id,details_json,created_at) VALUES(?,?,?,?,?,?)',[randomUUID(),id,bytes?'emblem-uploaded':'emblem-removed',user.id,JSON.stringify({version:version+1}),now]);
   return reply({ok:true,version:version+1,url:companyEmblemUrl(id,version+1)});
  });
 }catch(error){return reply({message:error.status?error.message:'The company emblem could not be saved.'},error.status||503);}
};}
