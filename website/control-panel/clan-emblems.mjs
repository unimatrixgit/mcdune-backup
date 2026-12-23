import {clanDeedAuthority} from '../node/clan-deeds.mjs';
import {spawn} from 'node:child_process';import {fileURLToPath} from 'node:url';import {randomUUID} from 'node:crypto';import {identity} from '../node/auth.mjs';
export const CLAN_EMBLEM_SCHEMA=`CREATE TABLE IF NOT EXISTS site_clan_emblems (clan_id CHAR(36) PRIMARY KEY,image_blob MEDIUMBLOB NULL,version INT NOT NULL DEFAULT 0,updated_by CHAR(36) NOT NULL,updated_at BIGINT NOT NULL,FOREIGN KEY(clan_id) REFERENCES site_clans(id))`;
const placeholder='https://www.dunerealms.com/assets/nav-clan-v2.webp';
export const clanEmblemUrl=(id,version=0)=>'https://cp.dunerealms.com/api/clan-emblems/'+encodeURIComponent(id)+'?v='+Number(version);
export async function normalizeClanImage(bytes,{png=false}={}){return new Promise((resolve,reject)=>{
 const child=spawn('python3',[fileURLToPath(new URL('../node/clan-image.py',import.meta.url)),...(png?['png']:[])],{stdio:['pipe','pipe','ignore'],timeout:8000}),chunks=[];let size=0;
 child.stdout.on('data',chunk=>{size+=chunk.length;if(size>1048576){child.kill();return;}chunks.push(chunk);});child.on('error',reject);child.stdin.on('error',()=>{});
 child.on('close',code=>code===0&&size>0&&size<=1048576?resolve(Buffer.concat(chunks)):reject(Error('Use a still PNG, JPEG or WebP image, at most 2 MB and 4 million pixels.')));child.stdin.end(bytes);
});}
export function createClanEmblems(db,{origin='https://cp.dunerealms.com',authenticate=r=>identity(r,db),normalize=normalizeClanImage}={}){return async request=>{
 const url=new URL(request.url),member=url.pathname.match(/^\/api\/clan-emblems\/member\/([a-z0-9_]{3,32})$/i),clan=url.pathname.match(/^\/api\/clan-emblems\/([a-f0-9-]{36})$/i);
 if(!member&&!clan)return Response.json({message:'Not found.'},{status:404});
 if(request.method==='GET'){
  try{const row=member?await db.prepare('SELECT e.image_blob FROM site_clan_members m JOIN site_accounts a ON a.id=m.user_id JOIN site_clans c ON c.id=m.clan_id AND c.active=1 LEFT JOIN site_clan_emblems e ON e.clan_id=c.id WHERE a.username=?').bind(member[1]).first():await db.prepare('SELECT e.image_blob FROM site_clans c LEFT JOIN site_clan_emblems e ON e.clan_id=c.id WHERE c.id=? AND c.active=1').bind(clan[1]).first();
   if(!row?.image_blob)return Response.redirect(placeholder,302);return new Response(row.image_blob,{headers:{'Content-Type':'image/webp','Cache-Control':'public,max-age=60','X-Content-Type-Options':'nosniff'}});
  }catch{return new Response(null,{status:503,headers:{'Cache-Control':'no-store'}});}
 }
 if(member||!['POST','DELETE'].includes(request.method))return Response.json({message:'Method not allowed.'},{status:405});
 if(request.headers.get('origin')!==origin)return Response.json({message:'Origin rejected.'},{status:403});
 const user=await authenticate(request);if(!user)return Response.json({message:'Sign in to manage a clan emblem.'},{status:401});
 const expected=request.headers.get('if-match');if(!/^"\d{1,9}"$/.test(expected||''))return Response.json({message:'Reload the current clan image before editing.'},{status:400});
 const owned=await db.prepare("SELECT c.id FROM site_clans c JOIN site_clan_members m ON m.clan_id=c.id AND m.user_id=c.owner_id AND m.clan_role='owner' JOIN site_game_links l ON l.user_id=m.user_id AND l.minecraft_uuid=m.minecraft_uuid WHERE c.id=? AND c.owner_id=? AND c.active=1 AND NOT EXISTS (SELECT 1 FROM site_clan_institutions i WHERE i.clan_id=c.id)").bind(clan[1],user.id).first();const deedAllowed=!owned&&db.clanDeedsEnabled&&(await clanDeedAuthority(db,user.id,clan[1])).canManage;if(!owned&&!deedAllowed)return Response.json({message:'Only the linked clan owner can change this emblem.'},{status:403});
 let bytes=null;
 if(request.method==='POST'){
  if(!/^image\/(png|jpeg|webp)$/.test(request.headers.get('content-type')||''))return Response.json({message:'Upload a PNG, JPEG or WebP image.'},{status:415});
  const reader=request.body?.getReader();if(!reader)return Response.json({message:'Choose an image.'},{status:400});const chunks=[];let size=0;
  while(true){const {done,value}=await reader.read();if(done)break;size+=value.length;if(size>2097152){await reader.cancel();return Response.json({message:'Maximum image size is 2 MB.'},{status:413});}chunks.push(Buffer.from(value));}
  try{bytes=await normalize(Buffer.concat(chunks));}catch(e){return Response.json({message:e.message},{status:400});}
 }
 try{
  const result=await db.transaction(async tx=>{
   const current=await tx.first('SELECT owner_id,active FROM site_clans WHERE id=? FOR UPDATE',[clan[1]]),fresh=await authenticate(request);
   const reader={prepare(sql){let args=[];return{bind(...v){args=v;return this;},first:()=>tx.first(sql,args),all:async()=>({results:await tx.query(sql,args)})};}};const currentDeed=db.clanDeedsEnabled&&(await clanDeedAuthority(reader,user.id,clan[1])).canManage;
   if(!fresh||fresh.id!==user.id||current?.owner_id!==user.id&&!currentDeed||Number(current.active)!==1)throw Object.assign(Error('Clan ownership or session changed.'),{status:403});
   const linked=await tx.first("SELECT m.user_id FROM site_clan_members m JOIN site_game_links l ON l.user_id=m.user_id AND l.minecraft_uuid=m.minecraft_uuid WHERE m.clan_id=? AND m.user_id=? AND m.clan_role='owner' FOR SHARE",[clan[1],user.id]);if(!linked&&!currentDeed)throw Object.assign(Error('Linked clan ownership is required.'),{status:403});
   const institution=await tx.first('SELECT clan_id FROM site_clan_institutions WHERE clan_id=? FOR SHARE',[clan[1]]);if(institution)throw Object.assign(Error('Protected institution emblems are managed by their charter.'),{status:403});
   const previous=await tx.first('SELECT version FROM site_clan_emblems WHERE clan_id=? FOR UPDATE',[clan[1]]),version=Number(previous?.version||0);if(version!==Number(expected.slice(1,-1)))throw Object.assign(Error('The emblem changed. Reload before replacing it.'),{status:409});
   await tx.query('INSERT INTO site_clan_emblems(clan_id,image_blob,version,updated_by,updated_at) VALUES(?,?,?,?,?) ON DUPLICATE KEY UPDATE image_blob=VALUES(image_blob),version=VALUES(version),updated_by=VALUES(updated_by),updated_at=VALUES(updated_at)',[clan[1],bytes,version+1,user.id,Date.now()]);
   await tx.query('INSERT INTO account_audit(id,actor_id,action,details,created_at) VALUES(?,?,?,?,?)',[randomUUID(),user.id,bytes?'clan_emblem_uploaded':'clan_emblem_removed',JSON.stringify({clanId:clan[1],version:version+1}),Date.now()]);return {ok:true,version:version+1,url:clanEmblemUrl(clan[1],version+1)};
  });return Response.json(result,{headers:{'Cache-Control':'no-store'}});
 }catch(e){return Response.json({message:e.status?e.message:'The clan emblem could not be saved.'},{status:e.status||503});}
};}
