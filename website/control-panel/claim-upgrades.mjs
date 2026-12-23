import {identity} from '../node/auth.mjs';import {accessFor} from '../node/permissions.mjs';
export function createClaimUpgrades(db,service,settings={},deps={}){
 const authenticate=deps.authenticate||(r=>identity(r,db)),access=deps.access||(u=>accessFor(db,u));
 const json=(data,status=200)=>Response.json(data,{status,headers:{'Cache-Control':'private, no-store',Vary:'Cookie'}});
 return async request=>{
  const field=service?.idField||deps.idField||'clanId',noun=field==='protectedId'?'protected House':field==='companyId'?'company':'clan',url=new URL(request.url);if(url.pathname!==(deps.path||'/api/v1/claims/upgrades'))return json({message:'Not found.'},404);
  if(!['GET','POST'].includes(request.method))return json({message:'Method not allowed.'},405);
  const user=await authenticate(request);if(!user)return json({message:'Sign in to upgrade claims.'},401);
  if(!(await access(user)).nodes.includes('web.menu.game'))return json({message:'Game access is required.'},403);
  if(!service)return json({message:'The '+noun+' treasury is unavailable.'},503);
  try{
   if(request.method==='GET'){
    if([...url.searchParams.keys()].some(k=>k!==field)||url.searchParams.getAll(field).length!==1)return json({message:'Choose a '+noun+'.'},400);
    return json(await service.quote(user,url.searchParams.get(field)));
   }
   if(url.search)return json({message:'Query overrides are not accepted.'},400);
   if(request.headers.get('origin')!==new URL(settings.CP_ORIGIN||'https://cp.dunerealms.com').origin)return json({message:'Origin rejected.'},403);
   if(!/^application\/json(?:\s*;|$)/i.test(request.headers.get('content-type')||''))return json({message:'JSON required.'},415);
   const raw=await request.text();if(raw.length>4096)return json({message:'Request too large.'},413);let input;try{input=JSON.parse(raw);}catch{return json({message:'Invalid upgrade request.'},400);}
   return json(await service.purchase(user,input,{revalidate:async()=>{const fresh=await authenticate(request);return fresh&&(await access(fresh)).nodes.includes('web.menu.game')?fresh:null;}}));
  }catch(error){return json({message:error.status?error.message:'The '+noun+' upgrade could not be confirmed. Refresh before retrying.'},error.status||503);}
 };
}
