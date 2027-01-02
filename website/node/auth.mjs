import {ensurePersonnelNumber} from './personnel-numbers.mjs';
import {publicUser} from './permissions.mjs';
import {randomBytes,randomUUID,createHash,scrypt as rawScrypt,timingSafeEqual} from 'node:crypto';
import {promisify} from 'node:util';
const scrypt=promisify(rawScrypt),cookieName='__Host-dune_session';
const digest=value=>createHash('sha256').update(value).digest('hex');
const json=(value,status=200,headers={})=>Response.json(value,{status,headers:{'Cache-Control':'no-store',...headers}});
export function sessionToken(request){const value=(request.headers.get('cookie')||'').split(';').map(s=>s.trim()).find(s=>s.startsWith(cookieName+'='))?.slice(cookieName.length+1);return /^[A-Za-z0-9_-]{43}$/.test(value||'')?value:null;}
export function safeReturn(value){return typeof value==='string'&&value.startsWith('/')&&!value.startsWith('//')&&!/[\\\r\n]/.test(value)?value:'/portal.html';}
export async function identity(request,db){
  const token=sessionToken(request);if(!token)return null;
  return db.prepare("SELECT a.id,a.username,a.display_name,a.role FROM site_sessions s JOIN site_accounts a ON a.id=s.user_id WHERE s.token_hash=? AND s.expires_at>? AND a.role<>'system_account'").bind(digest(token),Date.now()).first();
}
export function createAuth(db,origin,{trackFirstLogin=false,onAccountReady=async()=>{}}={}){
  const attempts=new Map();
  function allowed(key,max=10,window=900000){const now=Date.now();if(attempts.size>5000)for(const [k,v]of attempts)if(v.until<now)attempts.delete(k);if(attempts.size>5000)return false;let row=attempts.get(key);if(!row||row.until<now){row={count:0,until:now+window};attempts.set(key,row);}return ++row.count<=max;}
  async function issue(user){await onAccountReady(user);if(db.transaction)await db.transaction(tx=>ensurePersonnelNumber(tx,user.id,{actorId:user.id}));const token=randomBytes(32).toString('base64url');await db.prepare('INSERT INTO site_sessions(token_hash,user_id,expires_at) VALUES(?,?,?)').bind(digest(token),user.id,Date.now()+604800000).run();return json({ok:true,user:await publicUser(db,user)},200,{'Set-Cookie':`${cookieName}=${token}; Path=/; HttpOnly; Secure; SameSite=Lax; Max-Age=604800`});}
  return async request=>{
    const path=new URL(request.url).pathname;
    if(path==='/api/auth/session'&&request.method==='GET'){const user=await identity(request,db);return json({authenticated:!!user,user:user?await publicUser(db,user):null});}
    if(request.method!=='POST')return json({message:'Method not allowed.'},405);
    if(request.headers.get('Origin')!==origin)return json({message:'Request origin rejected.'},403);
    if(path==='/api/auth/password'){
      const user=await identity(request,db);if(!user)return json({message:'Sign in first.'},401);
      if(!allowed('password:'+user.id,5))return json({message:'Too many attempts. Please try later.'},429);
      let data;try{data=await request.json();}catch{return json({message:'Invalid request.'},400);}
      if(typeof data.currentPassword!=='string'||!data.currentPassword||typeof data.newPassword!=='string'||!data.newPassword)return json({message:'Enter your current password and a new password.'},400);
      const row=await db.prepare('SELECT * FROM site_accounts WHERE id=?').bind(user.id).first();
      const actual=await scrypt(data.currentPassword,row.password_salt,64);
      if(!timingSafeEqual(actual,Buffer.from(row.password_hash,'hex')))return json({message:'Incorrect current password.'},403);
      const salt=randomBytes(16).toString('hex'),hash=(await scrypt(data.newPassword,salt,64)).toString('hex');
      const result=await db.batch([db.prepare('UPDATE site_accounts SET password_salt=?,password_hash=? WHERE id=? AND password_hash=?').bind(salt,hash,user.id,row.password_hash),...(trackFirstLogin?[db.prepare('UPDATE site_first_login SET password_changed=1 WHERE user_id=?').bind(user.id)]:[]),db.prepare('DELETE FROM site_sessions WHERE user_id=?').bind(user.id)]);
      if(!result[0].meta.changes)return json({message:'Account changed. Sign in again.'},409);
      return issue(row);
    }
    if(path==='/api/auth/logout'){const token=sessionToken(request);if(token)await db.prepare('DELETE FROM site_sessions WHERE token_hash=?').bind(digest(token)).run();return json({ok:true},200,{'Set-Cookie':`${cookieName}=; Path=/; HttpOnly; Secure; SameSite=Lax; Max-Age=0`});}
    if(!['/api/auth/login','/api/auth/register'].includes(path))return json({message:'Not found.'},404);
    let data;try{data=await request.json();}catch{return json({message:'Send valid JSON.'},400);}
    const username=typeof data?.username==='string'?data.username.trim().toLowerCase():'';
    const password=data?.password;
    if(!/^[a-z0-9_]{3,32}$/.test(username)||typeof password!=='string'||!password.length)return json({message:path==='/api/auth/register'?'Use a username of 3–32 letters, numbers or underscores and a password.':'Enter your existing password and a username of 3–32 letters, numbers or underscores.'},400);
    if(!allowed(username)||!allowed('global',120,60000))return json({message:'Too many attempts. Please try again later.'},429);
    if(path==='/api/auth/register'){
      if(!['under15','15to17','18plus'].includes(data?.ageBand))
        return json({message:'Select a valid age category.'},400);
      const bio=typeof data.bio==='string'?data.bio.trim():'';
      if(bio.length<10||bio.length>1000)return json({message:'Write a biography of 10–1,000 characters.'},400);
      if(!allowed('registrations',60,3600000))return json({message:'Registration is temporarily limited. Please try later.'},429);
      const salt=randomBytes(16).toString('hex'),hash=(await scrypt(password,salt,64)).toString('hex'),id=randomUUID(),now=Date.now();
      try{await db.batch([
        db.prepare('INSERT INTO site_accounts(id,username,display_name,password_salt,password_hash,role,created_at) VALUES(?,?,?,?,?,?,?)').bind(id,username,username,salt,hash,'user',now),
        db.prepare('INSERT INTO player_profiles(user_id,display_name,minecraft_name,discord_name,created_at,updated_at) VALUES(?,?,?,?,?,?)').bind(id,username,'','',now,now),
        db.prepare('INSERT INTO site_profiles(user_id,bio,public_info,socials_json,updated_at) VALUES(?,?,?,?,?)').bind(id,bio,'','{}',now),
        db.prepare('INSERT INTO site_age_declarations(user_id,age_band,declared_at) VALUES(?,?,?)').bind(id,data.ageBand,now)
      ]);}catch(error){if(error.code==='ER_DUP_ENTRY'||String(error.message).includes('UNIQUE constraint'))return json({message:'That username is unavailable.'},409);throw error;}
      return issue({id,username,role:'user'});
    }
    const user=await db.prepare('SELECT * FROM site_accounts WHERE username=?').bind(username).first();
    const actual=await scrypt(password,user?.password_salt||'00000000000000000000000000000000',64);
    if(!user||!timingSafeEqual(actual,Buffer.from(user.password_hash,'hex')))return json({message:'Incorrect username or password.'},401);
    return issue(user);
  };
}
