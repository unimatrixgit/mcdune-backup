import {randomBytes,randomUUID,createHash,createCipheriv,createDecipheriv,scrypt as rawScrypt,timingSafeEqual} from 'node:crypto';
import {promisify} from 'node:util';
import {validUuid} from './game-link.mjs';
import {nativeSyncMutation} from './native-sync-outbox.mjs';
const scrypt=promisify(rawScrypt),digest=v=>createHash('sha256').update(v).digest('hex');
const fault=(message,status=409)=>Object.assign(Error(message),{status});
export const LOBBY_ACCOUNT_SCHEMA=`CREATE TABLE IF NOT EXISTS site_lobby_account_provisions (
 minecraft_uuid CHAR(36) PRIMARY KEY,request_id CHAR(36) NOT NULL UNIQUE,minecraft_name VARCHAR(32) NOT NULL,
 account_id CHAR(36) NOT NULL,credential_hash CHAR(64) NOT NULL,ciphertext TEXT,
 created_at BIGINT NOT NULL,expires_at BIGINT NOT NULL,delivered_at BIGINT,
 FOREIGN KEY(account_id) REFERENCES site_accounts(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`;
export const LOBBY_PLACEHOLDER_EMAIL='no_reply@dunerealms.com';
const ttl=7*86400000;
function seal(password,key,binding){
 const iv=randomBytes(12),cipher=createCipheriv('aes-256-gcm',key,iv);cipher.setAAD(Buffer.from(binding));
 const data=Buffer.concat([cipher.update(password,'utf8'),cipher.final()]);
 return [iv,cipher.getAuthTag(),data].map(x=>x.toString('base64url')).join('.');
}
function unseal(value,key,binding){
 const [iv,tag,data]=value.split('.').map(x=>Buffer.from(x,'base64url'));
 const cipher=createDecipheriv('aes-256-gcm',key,iv);cipher.setAAD(Buffer.from(binding));cipher.setAuthTag(tag);
 return Buffer.concat([cipher.update(data),cipher.final()]).toString('utf8');
}
export function createLobbyAccountService(db,{encryptionKey,clock=Date.now,onProvisioned=async()=>{}}={}){
 if(!/^[a-f0-9]{64}$/.test(encryptionKey||''))throw Error('Lobby account encryption key is unavailable');
 const key=Buffer.from(encryptionKey,'hex');
 async function complete(input){
  const {uuid,requestId,staff}=input;
  if(input.schema!==1||!validUuid(uuid)||!validUuid(requestId)||!(staff==='console'||validUuid(staff))||uuid===staff)throw fault('Invalid staff request',400);
  const now=clock(),password=randomBytes(24).toString('base64url'),salt=randomBytes(16).toString('hex');
  const hash=(await scrypt(password,salt,64)).toString('hex');
  return db.transaction(async tx=>{
   const prior=await tx.first('SELECT * FROM site_lobby_account_provisions WHERE minecraft_uuid=? FOR UPDATE',[uuid]);
   const a=await tx.first("SELECT a.id,a.username,a.password_hash,l.linked_at,f.password_changed FROM site_game_links l JOIN site_accounts a ON a.id=l.user_id JOIN site_character_choices c ON c.user_id=a.id AND c.minecraft_uuid=l.minecraft_uuid LEFT JOIN site_first_login f ON f.user_id=a.id WHERE l.minecraft_uuid=? AND a.role='user' AND a.password_hash NOT LIKE '!%' AND c.faction IN ('atreides','harkonnen','corrino','ordos','fremen') FOR UPDATE",[uuid]);
   if(!a)throw fault('A linked player with a House is required');
   const previous=await tx.first('SELECT completed_at FROM jarvis_staff_prologue WHERE account_id=? AND minecraft_uuid=? AND linked_at=? FOR UPDATE',[a.id,uuid,a.linked_at]);
   const base={ok:true,schema:1,action:'complete',uuid,requestId,username:a.username};
   if(previous)return {...base,state:'existing'};
   const issue=prior?.account_id===a.id&&prior.delivered_at!=null&&Number(a.password_changed)===0&&a.password_changed!=null&&prior.credential_hash===digest(a.password_hash);
   if(issue){
    await tx.query('UPDATE site_accounts SET password_salt=?,password_hash=? WHERE id=?',[salt,hash,a.id]);
    await tx.query('UPDATE site_lobby_account_provisions SET ciphertext=NULL WHERE minecraft_uuid=?',[uuid]);
   }
   await tx.query('DELETE FROM jarvis_staff_prologue WHERE account_id=? AND minecraft_uuid=?',[a.id,uuid]);
   await tx.query('INSERT INTO jarvis_staff_prologue(account_id,minecraft_uuid,linked_at,staff_id,completed_at) VALUES(?,?,?,?,?)',[a.id,uuid,a.linked_at,staff,now]);
   await tx.query('INSERT INTO account_audit(id,actor_id,action,details,created_at) VALUES(?,?,?,?,?)',[randomUUID(),a.id,'staff-prologue',JSON.stringify({staff,uuid,requestId,issue}),now]);
   return issue?{...base,state:'created',password}:{...base,state:'existing'};
  });
 }
 async function execute(input){
  if(input.action==='complete')return complete(input);
  if(input.schema!==1||!validUuid(input.uuid)||!validUuid(input.requestId)||!['provision','ack'].includes(input.action)||input.action==='provision'&&!/^[A-Za-z0-9_.-]{1,32}$/.test(input.name||''))throw fault('Invalid lobby account request',400);
  const {uuid,requestId,action}=input,now=clock(),binding=uuid+':'+requestId;
  const base={ok:true,schema:1,action,requestId,uuid};
  // Hash before entering the transaction; no password is logged or put in audit details.
  const password=action==='provision'?randomBytes(24).toString('base64url'):null;
  const salt=password?randomBytes(16).toString('hex'):null;
  const hash=password?(await scrypt(password,salt,64)).toString('hex'):null;
  let readyId;
  const result=await db.transaction(async tx=>{
   const prior=await tx.first('SELECT * FROM site_lobby_account_provisions WHERE minecraft_uuid=? FOR UPDATE',[uuid]);
   if(prior){
    if(prior.request_id!==requestId||action==='provision'&&prior.minecraft_name!==input.name)throw fault('The original provisioning reference is required');
    const account=await tx.first('SELECT a.id,a.username,a.password_hash,l.minecraft_uuid FROM site_accounts a LEFT JOIN site_game_links l ON l.user_id=a.id WHERE a.id=? FOR UPDATE',[prior.account_id]);
    if(!account||account.minecraft_uuid!==uuid)throw fault('The account link needs manual review');
    if(action==='ack'){
     await tx.query('UPDATE site_lobby_account_provisions SET ciphertext=NULL,delivered_at=COALESCE(delivered_at,?) WHERE minecraft_uuid=? AND request_id=?',[now,uuid,requestId]);
     return {...base,state:'delivered'};
    }
    if(prior.delivered_at!==null)return {...base,state:'delivered',username:account.username};
    if(digest(account.password_hash)!==prior.credential_hash||now>=Number(prior.expires_at)||!prior.ciphertext){
     await tx.query('UPDATE site_lobby_account_provisions SET ciphertext=NULL WHERE minecraft_uuid=?',[uuid]);
     return {...base,state:'recovery_required',username:account.username};
    }
    readyId=account.id;
    return {...base,state:'created',username:account.username,password:unseal(prior.ciphertext,key,binding)};
   }
   if(action==='ack')throw fault('No matching provisioning reference');
   const reused=await tx.first('SELECT minecraft_uuid FROM site_lobby_account_provisions WHERE request_id=? FOR UPDATE',[requestId]);
   if(reused)throw fault('Provisioning reference conflict');
   const linked=await tx.first('SELECT a.id,a.username,a.password_hash,a.role FROM site_game_links l JOIN site_accounts a ON a.id=l.user_id WHERE l.minecraft_uuid=? FOR UPDATE',[uuid]);
   if(linked)return {...base,state:'existing',username:linked.username};
   if(await tx.first('SELECT minecraft_uuid FROM site_game_identities WHERE minecraft_uuid=? FOR UPDATE',[uuid]))return {...base,state:'manual_link_required',username:''};
   let username=input.name.toLowerCase().replace(/[^a-z0-9_]/g,'_');if(username.length<3)username='mc_'+username;
   if(await tx.first('SELECT id FROM site_accounts WHERE username=? FOR UPDATE',[username]))username=username.slice(0,15)+'_'+uuid.replaceAll('-','').slice(0,16);
   if(await tx.first('SELECT id FROM site_accounts WHERE username=? FOR UPDATE',[username]))throw fault('Website username needs manual review');
   const id=randomUUID();
   await tx.query('INSERT INTO site_accounts(id,username,display_name,password_salt,password_hash,role,created_at) VALUES(?,?,?,?,?,?,?)',[id,username,input.name,salt,hash,'user',now]);
   await tx.query('INSERT INTO player_profiles(user_id,display_name,minecraft_name,discord_name,created_at,updated_at) VALUES(?,?,?,?,?,?)',[id,input.name,input.name,'',now,now]);
   await tx.query('INSERT INTO site_profiles(user_id,bio,public_info,socials_json,updated_at) VALUES(?,?,?,?,?)',[id,'DuneRealms player '+input.name+'.','','{}',now]);
   await tx.query('INSERT INTO site_game_links(user_id,minecraft_uuid,minecraft_name,linked_at) VALUES(?,?,?,?)',[id,uuid,input.name,now]);
   await tx.query('INSERT INTO site_game_identities(minecraft_uuid,first_linked_at,last_name) VALUES(?,?,?)',[uuid,now,input.name]);
   const sync=nativeSyncMutation(now);await tx.query(sync.sql,sync.values);
   await tx.query('INSERT INTO site_contact_emails(user_id,address,verified_at) VALUES(?,?,NULL)',[id,LOBBY_PLACEHOLDER_EMAIL]);
   await tx.query('INSERT INTO site_first_login(user_id,password_changed,created_at) VALUES(?,0,?)',[id,now]);
   await tx.query('INSERT INTO site_lobby_account_provisions(minecraft_uuid,request_id,minecraft_name,account_id,credential_hash,ciphertext,created_at,expires_at,delivered_at) VALUES(?,?,?,?,?,?,?,?,NULL)',[uuid,requestId,input.name,id,digest(hash),seal(password,key,binding),now,now+ttl]);
   await tx.query('INSERT INTO account_audit(id,actor_id,action,details,created_at) VALUES(?,?,?,?,?)',[randomUUID(),id,'lobby-account-provisioned',JSON.stringify({requestId,uuid,source:'lobby',ageDeclared:false,placeholderEmail:true}),now]);
   readyId=id;
   return {...base,state:'created',username,password};
  });
  // The existing bank has its own transaction. An outage retains this exact
  // provisioning reference and encrypted password; retry never creates a user
  // twice or sends credentials before the zero-balance account is ready.
  if(readyId)await onProvisioned({id:readyId,username:result.username,uuid});
  return result;
 }
 return {execute};
}
export function createLobbyAccountAPI(db,settings={},deps={}){
 const enabled=settings.LOBBY_ACCOUNT_ENABLED==='true';
 const token=settings.LOBBY_ACCOUNT_TOKEN||'',validToken=/^[A-Za-z0-9_-]{43,128}$/.test(token);
 const service=enabled&&validToken?deps.service||createLobbyAccountService(db,{encryptionKey:settings.LOBBY_ACCOUNT_ENCRYPTION_KEY,onProvisioned:deps.onProvisioned}):null;
 const reply=(data,status=200)=>Response.json(data,{status,headers:{'Cache-Control':'no-store','Pragma':'no-cache'}});
 return async request=>{
  const auth=request.headers.get('authorization')||'';
  if(!service||!timingSafeEqual(Buffer.from(digest(auth)),Buffer.from(digest('Bearer '+token))))return reply({message:'Unauthorized'},401);
  if(request.method!=='POST'||new URL(request.url).search||!/^application\/json(?:;|$)/i.test(request.headers.get('content-type')||''))return reply({message:'Invalid lobby account request'},400);
  let b;try{const reader=request.body.getReader(),parts=[];let bytes=0;try{while(true){const {done,value}=await reader.read();if(done)break;bytes+=value.length;if(bytes>1024){await reader.cancel();return reply({message:'Request too large'},413);}parts.push(value);}}finally{reader.releaseLock();}b=JSON.parse(Buffer.concat(parts).toString());}catch{return reply({message:'Invalid lobby account request'},400);}
  if(!b||Array.isArray(b)||Object.keys(b).sort().join(',')!==(b.action==='complete'?'action,requestId,schema,staff,uuid':b.action==='ack'?'action,requestId,schema,uuid':'action,name,requestId,schema,uuid'))return reply({message:'Invalid lobby account fields'},400);
  try{return reply(await service.execute(b));}catch(e){return reply({message:e.status?e.message:'Account setup is temporarily unavailable. Retry the original reference.'},e.status||503);}
 };
}
