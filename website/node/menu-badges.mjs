import {randomUUID} from 'node:crypto';
import {readFileSync} from 'node:fs';
import {identity} from './auth.mjs';
import {can} from './permissions.mjs';
import {canInspectAllBankAccounts} from './postbank-recipient-policy.mjs';
import {BADGE_SCOPES} from './menu-badge-catalogue.mjs';
const KEY='main_menu_badges';
const RELEASE=JSON.parse(readFileSync(new URL('../web/release.json',import.meta.url),'utf8'));
const DEFAULT_RELEASE=RELEASE.version;
export const validReleaseVersion=value=>{
 if(typeof value!=='string'||!/^(?:0|[1-9]\d{0,2})(?:\.(?:0|[1-9]\d{0,2})){3}$/.test(value))return false;
 const parts=value.split('.').map(Number),lastAlpha=[1,9,9,9];
 for(let i=0;i<4;i++){if(parts[i]<lastAlpha[i])return true;if(parts[i]>lastAlpha[i])return false;}return true;
};
export const DEFAULT_BADGES=Object.freeze({'Community':'NEW',Trade:'UPDATE','The realm':'NEW','My Account':'UPDATE'});
const json=(data,status=200,publicRead=false)=>Response.json(data,{status,headers:{'Cache-Control':'no-store',...(publicRead?{'Access-Control-Allow-Origin':'*'}:{})}});
export function validateMenuBadges(items,scope='header'){
 const catalogue=BADGE_SCOPES[scope];if(!catalogue||!Array.isArray(items)||items.length!==catalogue.length)throw Error('Choose one badge for every menu item.');
 const values=new Map();for(const item of items){if(!item||!catalogue.some(x=>x.href===item.href)||!['','NEW','UPDATE'].includes(item.badge)||values.has(item.href))throw Error('Invalid menu badge.');values.set(item.href,item.badge);}
 return catalogue.map(item=>({...item,badge:values.get(item.href)}));
}
export async function readMenuBadges(db,{publicDisplay=false}={}){
 let row;try{row=await db.prepare('SELECT setting_value,updated_at FROM website_settings WHERE setting_key=?').bind(KEY).first();}catch{}
 const scopes=Object.fromEntries(Object.entries(BADGE_SCOPES).map(([key,items])=>[key,items.map(item=>({...item,badge:key==='header'?DEFAULT_BADGES[item.label]||'':''}))]));
 let releaseVersion=DEFAULT_RELEASE,releaseUpdatedAt=Number(row?.updated_at)||0;
 if(row){try{const stored=JSON.parse(row.setting_value);const saved=Array.isArray(stored)?{header:stored}:stored;if(Number.isSafeInteger(saved.releaseUpdatedAt))releaseUpdatedAt=saved.releaseUpdatedAt;if((!publicDisplay||releaseUpdatedAt>=Date.parse(RELEASE.updatedAt))&&(saved.releaseStage||'alpha')===RELEASE.stage&&validReleaseVersion(saved.releaseVersion))releaseVersion=saved.releaseVersion;for(const key of Object.keys(scopes)){if(!Array.isArray(saved[key]))continue;const choices=new Map(saved[key].filter(x=>x&&typeof x.href==='string'&&['','NEW','UPDATE'].includes(x.badge)).map(x=>[x.href,x.badge]));scopes[key]=scopes[key].map(item=>({...item,badge:choices.has(item.href)?choices.get(item.href):item.badge}));}}catch{}}
 return {items:scopes.header,scopes,releaseVersion,releaseUpdatedAt,stage:RELEASE.stage,revision:Number(row?.updated_at)||0};
}
export function createMenuBadges(db,settings={},dependencies={}){
 const authenticate=dependencies.authenticate||(request=>identity(request,db)),allowed=dependencies.allowed||(user=>can(db,user,'web.posts.publish'));
 const workspaceAccess=dependencies.canManageWorkspaces||(async user=>{try{return await canInspectAllBankAccounts(db,user);}catch{return false;}});
 return async request=>{
  const url=new URL(request.url),publicRead=url.pathname==='/api/menu-badges';
  if(publicRead){if(request.method!=='GET')return json({message:'Method not allowed'},405);const data=await readMenuBadges(db,{publicDisplay:true});return json({items:Object.values(data.scopes).flat(),releaseVersion:data.releaseVersion,stage:data.stage,revision:data.revision},200,true);}
  if(!['GET','PUT'].includes(request.method))return json({message:'Method not allowed'},405);
  const user=await authenticate(request);if(!user)return json({message:'Sign in first.'},401);
  const [editor,bigFour]=await Promise.all([allowed(user),workspaceAccess(user)]);if(!editor&&!bigFour)return json({message:'Website publication permission required.'},403);
  const editableScopes=[...(editor||bigFour?['header']:[]),...(bigFour?['cp','clan','corp','pol']:[])];
  if(request.method==='GET')return json({...await readMenuBadges(db),editableScopes,canManageRelease:bigFour});
  if(request.headers.get('origin')!==new URL(settings.CP_ORIGIN||'https://cp.dunerealms.com').origin)return json({message:'Origin rejected'},403);
  if(!request.headers.get('content-type')?.startsWith('application/json'))return json({message:'JSON required'},415);
  const raw=await request.text();if(raw.length>16384)return json({message:'Request too large'},413);
  let body,items,scope;try{body=JSON.parse(raw);scope=body.scope||'header';if(scope==='release'){if(!validReleaseVersion(body.releaseVersion))throw Error();}else items=validateMenuBadges(body.items,scope);}catch{return json({message:'Invalid menu badge choices or release version.'},400);}
  if(scope==='release'?!bigFour:!editableScopes.includes(scope))return json({message:'Workspace badges and the release version are reserved for the Big Four and the verified Owner alias.'},403);
  const previous=await readMenuBadges(db);if(body.revision!==previous.revision)return json({message:'Badges changed elsewhere. Reload before saving.'},409);
  const now=Math.max(Date.now(),previous.revision+1),scopes=scope==='release'?previous.scopes:{...previous.scopes,[scope]:items},releaseVersion=scope==='release'?body.releaseVersion:previous.releaseVersion,value=JSON.stringify({...scopes,releaseVersion,releaseStage:RELEASE.stage,releaseUpdatedAt:scope==='release'?now:previous.releaseUpdatedAt});
  let change;try{change=previous.revision?await db.prepare('UPDATE website_settings SET setting_value=?,updated_at=? WHERE setting_key=? AND updated_at=?').bind(value,now,KEY,previous.revision).run():await db.prepare('INSERT INTO website_settings(setting_key,setting_value,updated_at) VALUES(?,?,?)').bind(KEY,value,now).run();}catch(error){if(error.code==='ER_DUP_ENTRY'||String(error.message).includes('UNIQUE'))return json({message:'Badges changed elsewhere. Reload before saving.'},409);throw error;}
  if(!change.meta.changes)return json({message:'Badges changed elsewhere. Reload before saving.'},409);
  await db.prepare('INSERT INTO account_audit(id,actor_id,action,details,created_at) VALUES(?,?,?,?,?)').bind(randomUUID(),user.id,scope==='release'?'menu-release-update':'menu-badges-update',JSON.stringify({scope,before:scope==='release'?previous.releaseVersion:previous.scopes[scope],after:scope==='release'?releaseVersion:items}),now).run();
  return json({items:scopes.header,scopes,releaseVersion,stage:RELEASE.stage,revision:now,editableScopes,canManageRelease:bigFour,message:scope==='release'?'Release version published.':'Menu badges published.'});
 };
}
