import {identity} from '../node/auth.mjs';
import {can} from '../node/permissions.mjs';
import {BankError} from '../node/postbank-service.mjs';
import {kitsetCatalogue} from '../node/kitset-catalogue.mjs';
export function createKitsetPurchaseAPI(db,commerce,settings={},dependencies={}){
 const authenticate=dependencies.authenticate||(request=>identity(request,db)),allowed=dependencies.allowed||(actor=>can(db,actor,'web.menu.inventory'));
 const reply=(body,status=200)=>Response.json(body,{status,headers:{'Cache-Control':'private, no-store'}});
 return async request=>{
  const url=new URL(request.url),catalogue=url.pathname==='/api/kitsets/catalogue';
  if(url.search||catalogue&&request.method!=='GET'||!catalogue&&(url.pathname!=='/api/kitsets/purchase'||request.method!=='POST'))return reply({message:'Route unavailable.'},405);
  const actor=await authenticate(request);if(!actor)return reply({message:'Sign in first.'},401);if(!await allowed(actor))return reply({message:'Exchange access is required.'},403);
  if(!commerce)return reply({message:'Kit purchasing is temporarily unavailable.'},503);
  try{
   if(catalogue)return reply({currency:'dunemarks',listings:await kitsetCatalogue(db,{commerce})});
   if(request.headers.get('origin')!==new URL(settings.CP_ORIGIN||'https://cp.dunerealms.com').origin)return reply({message:'Origin rejected.'},403);
   if(!/^application\/json(?:;|$)/i.test(request.headers.get('content-type')||''))return reply({message:'JSON required.'},415);
   const reader=request.body?.getReader();if(!reader)return reply({message:'Kit purchase required.'},400);let raw;
   try{let size=0;const chunks=[];while(true){const {done,value}=await reader.read();if(done)break;size+=value.length;if(size>2048){await reader.cancel();return reply({message:'Purchase request too large.'},413);}chunks.push(value);}raw=Buffer.concat(chunks).toString('utf8');}finally{reader.releaseLock();}
   let input;try{input=JSON.parse(raw);}catch{return reply({message:'Invalid purchase.'},400);}
   const fields=['requestId','kitsetId','listingVersion','priceMinor','confirmed'];if(!input||typeof input!=='object'||Object.keys(input).length!==fields.length||fields.some(k=>!Object.hasOwn(input,k)))return reply({message:'Review one published kit and its price.'},400);
   const paused=await db.prepare("SELECT setting_value FROM website_settings WHERE setting_key='exchange_public_enabled'").first();if(paused?.setting_value==='false')return reply({message:'The Exchange is temporarily paused.'},503);
   const links=await db.query('SELECT minecraft_uuid FROM site_game_links WHERE user_id=?',[actor.id]);if(links.length!==1)return reply({message:'Link one Minecraft account before buying a kit.'},409);
   const fresh=await authenticate(request);if(fresh?.id!==actor.id||!await allowed(fresh))return reply({message:'Your session changed.'},403);
   return reply({ok:true,...await commerce.buy(fresh,links[0].minecraft_uuid,input)});
  }catch(error){return reply({message:error instanceof BankError?error.message:'Kit purchasing is temporarily unavailable. Retry the same reference; existing payments remain safe.'},error instanceof BankError?error.status||409:503);}
 };
}
