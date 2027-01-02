import {identity} from './auth.mjs';
import {accessFor} from './permissions.mjs';
import {JarvisError} from './jarvis-listings.mjs';
import {createNaibCouncil} from './naib-council.mjs';
export function createNaibCouncilAPI(db,settings={},deps={}){
 const auth=deps.authenticate||(r=>identity(r,db)),access=deps.access||(u=>accessFor(db,u)),service=deps.service||createNaibCouncil(db,deps),origin=new URL(settings.CP_ORIGIN||'https://cp.dunerealms.com').origin;
 return async request=>{
  const reply=(data,status=200)=>Response.json(data,{status,headers:{'Cache-Control':'private, no-store',Vary:'Cookie'}});
  try{
   const url=new URL(request.url);if(url.search)return reply({message:'Account and sietch overrides are not accepted.'},400);
   const actor=await auth(request);if(!actor)return reply({message:'Sign in first.'},401);
   if(!(await access(actor)).nodes.includes('web.menu.game'))throw new JarvisError('Game account access required.',403);
   if(url.pathname==='/api/politics/naibs/petition'&&!deps.petitions)throw new JarvisError('Sietch petitions unavailable.',503);
   if(request.method==='GET'&&url.pathname==='/api/politics/naibs/petition')return reply(await deps.petitions.context(actor));
   if(request.method==='GET'&&url.pathname==='/api/politics/naibs')return reply(await service.context(actor));
   if(request.method!=='POST'||!['/api/politics/naibs/propose','/api/politics/naibs/vote','/api/politics/naibs/withdraw','/api/politics/naibs/reject-pax','/api/politics/naibs/petition'].includes(url.pathname))return reply({message:'Method not allowed.'},405);
   if(request.headers.get('origin')!==origin)throw new JarvisError('Invalid request origin.',403);
   if(!/^application\/json(?:;|$)/i.test(request.headers.get('content-type')||''))throw new JarvisError('JSON required.',415);
   const raw=await request.text();if(raw.length>16000)throw new JarvisError('Proposal too large.',413);let input;try{input=JSON.parse(raw);}catch{throw new JarvisError('Invalid Council request.');}
   if(!input||typeof input!=='object'||Array.isArray(input))throw new JarvisError('Invalid Council request.');
   return reply(await (url.pathname.endsWith('/petition')?deps.petitions.propose(actor,input):url.pathname.endsWith('/vote')?service.vote(actor,input):url.pathname.endsWith('/withdraw')?service.withdraw(actor,input):url.pathname.endsWith('/reject-pax')?service.rejectPax(actor,input):service.propose(actor,input)),201);
  }catch(error){return reply({message:error instanceof JarvisError?error.message:'Council records are temporarily unavailable.'},error instanceof JarvisError?error.status:503);}
 };
}
