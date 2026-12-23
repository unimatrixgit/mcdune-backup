import {identity} from '../node/auth.mjs';
import {can} from '../node/permissions.mjs';
import {createKitsets} from '../node/kitsets.mjs';
import {PUBLIC_OFFICES} from '../node/public-government.mjs';
import {KITSET_LIMITS} from './public/kitset-model.mjs';
import {researchAuthority,researchScopes,researchClaims,validateResearchDesign} from '../node/organisation-research.mjs';

// Definition authoring and catalogue publication. Purchases require the delivery adapter.
// Staff retain definition management; specialists use only their current deed
// scopes and must have personally claimed that organisation's research.
export function createKitsetAPI(db,keys,settings={},dependencies={}){
 const authenticate=dependencies.authenticate||(request=>identity(request,db));
 const allowed=dependencies.allowed||(async(actor,store,owner=null)=>{
  const fresh=(await store.query("SELECT id,username,role FROM site_accounts WHERE id=? AND password_hash NOT LIKE '!%'",[actor.id]))[0];
  // Transactions expose query/first only. Bind permission reads to the same
  // connection while retaining the central organisation-access configuration.
  const reader=Object.create(db);reader.query=store.query.bind(store);
  reader.prepare=sql=>{let args=[];const statement={bind(...values){args=values;return statement;},async first(){return(await reader.query(sql,args))[0]||null;},async all(){return{results:await reader.query(sql,args)};}};return statement;};
  if(!fresh)return false;
  if(!await can(reader,fresh,'web.items.manage'))return db.organisationResearchEnabled&&(owner?await researchAuthority(db,store,fresh,owner):(await researchScopes(db,fresh)).length>0);
  if(!owner)return true;
  if(['office','politics'].includes(owner.kind))return PUBLIC_OFFICES.some(o=>o.key===owner.id);
  if(owner.kind==='clan')return (await store.query('SELECT id FROM site_clans WHERE id=? AND active=1',[owner.id])).length===1;
  if(owner.kind==='company')return (await store.query("SELECT id FROM corrino_companies WHERE id=? AND status='active'",[owner.id])).length===1;
  return false;
 });
 const scopes=dependencies.scopes||(async(actor)=>{
  if(db.organisationResearchEnabled&&!await can(db,actor,'web.items.manage'))return(await researchScopes(db,actor)).map(owner=>({...owner,limit:KITSET_LIMITS[owner.kind]}));
  const [clans,companies]=await Promise.all([db.query('SELECT id,name FROM site_clans WHERE active=1 ORDER BY name LIMIT 1000'),db.query("SELECT id,name FROM corrino_companies WHERE status='active' ORDER BY name LIMIT 1000")]);
  return [...PUBLIC_OFFICES.map(o=>({kind:'office',id:o.key,label:o.name+' · Office'})),...PUBLIC_OFFICES.map(o=>({kind:'politics',id:o.key,label:o.scope+' · POL'})),...clans.map(c=>({kind:'clan',id:c.id,label:c.name+' · Clan'})),...companies.map(c=>({kind:'company',id:c.id,label:c.name+' · Company'}))].map(owner=>({...owner,limit:KITSET_LIMITS[owner.kind]}));
 });
 const service=createKitsets(db,keys,{authorize:allowed,validateDesign:async(actor,store,design)=>{if(!dependencies.allowed&&db.organisationResearchEnabled&&!await can(boardPermissionReader(store),(await store.query("SELECT id,username,role FROM site_accounts WHERE id=? AND password_hash NOT LIKE '!%'",[actor.id]))[0]||{id:actor.id,role:'player'},'web.items.manage'))await validateResearchDesign(db,store,actor,design);}});
 function boardPermissionReader(store){const r=Object.create(db);r.query=store.query.bind(store);r.prepare=sql=>{let args=[];return{bind(...v){args=v;return this;},async first(){return(await r.query(sql,args))[0]||null;},async all(){return{results:await r.query(sql,args)};}};};return r;}
 const reply=(body,status=200)=>Response.json(body,{status,headers:{'Cache-Control':'private, no-store',Vary:'Cookie','X-Content-Type-Options':'nosniff'}});
 return async request=>{
  const url=new URL(request.url);if(url.pathname!=='/api/items/kitsets'||url.search)return reply({message:'Use the kitset register without overrides.'},400);
  if(!['GET','POST'].includes(request.method))return reply({message:'Method not allowed.'},405);
  const actor=await authenticate(request);if(!actor)return reply({message:'Sign in first.'},401);
  if(!await allowed(actor,db))return reply({message:'Kitset management required.'},403);
  if(request.method==='GET')return reply({kitsets:await service.list(actor),scopes:await scopes(actor),...(db.organisationResearchEnabled&&!dependencies.allowed?{research:{required:!await can(db,actor,'web.items.manage'),claimed:[...await researchClaims(db,actor.id)]}}:{})});
  if(request.headers.get('origin')!==new URL(settings.CP_ORIGIN||'https://cp.dunerealms.com').origin)return reply({message:'Origin rejected.'},403);
  if(!/^application\/json(?:;|$)/i.test(request.headers.get('content-type')||''))return reply({message:'JSON required.'},415);
  const reader=request.body?.getReader();if(!reader)return reply({message:'Kitset required.'},400);
  let input;try{const chunks=[];let length=0;while(true){const {value,done}=await reader.read();if(done)break;length+=value.byteLength;if(length>131072){await reader.cancel();return reply({message:'Kitset exceeds its bound.'},413);}chunks.push(value);}input=JSON.parse(Buffer.concat(chunks).toString('utf8'));}catch{return reply({message:'Invalid kitset.'},400);}finally{reader.releaseLock();}
  const fields=input?.action==='save'?['action','id','revision','design']:input?.action==='publish'?['action','id','revision','priceMinor','confirmed']:['action','id','revision'];
  if(!input||typeof input!=='object'||Array.isArray(input)||Object.keys(input).length!==fields.length||!fields.every(k=>Object.hasOwn(input,k))||!['save','generate','publish'].includes(input.action))return reply({message:'Use a complete kitset save, saved-revision generation or confirmed publication.'},400);
  try{return reply(await service[input.action](actor,input));}catch(error){if(error instanceof TypeError)return reply({message:error.message},400);if(error.message==='Kitset management required.'||error.message==='Current organisation specialist authority required.')return reply({message:error.message},403);if(/^Kitset (changed|revision conflict|limit)/.test(error.message))return reply({message:error.message},409);if(error.message==='Kitset key service unavailable.')return reply({message:error.message},503);throw error;}
 };
}
