import {currentCodexEdition} from './organisation-key-service.mjs';
import {identity} from './auth.mjs';
import {createElectionCampaigns} from './election-campaigns.mjs';
import {createJarvisPayments} from './jarvis-payments.mjs';
import {createPostbankAuthority,entityId} from './postbank-authority.mjs';
import {PostbankPayments} from './postbank-payments.mjs';
import {JarvisError} from './jarvis-listings.mjs';
export function createElectionCampaignAPI(central,bank,settings={},deps={}){
 const origin=settings.CP_ORIGIN||'https://cp.dunerealms.com',authenticate=deps.authenticate||(r=>identity(r,central)),authority=deps.authority||createPostbankAuthority(central,{bank});
 const payments=bank?createJarvisPayments(bank,authority,deps):null;
 const campaigns=bank?createElectionCampaigns(central,bank,{...deps,edition:deps.edition||(()=>currentCodexEdition(central,settings)),reserveFee:async(tx,input)=>{if(settings.POSTBANK_ENABLED!=='true')throw new JarvisError('Bank processing is unavailable.',503);return payments.reserve(tx,{...input,current:{payerEntityId:entityId('person',input.actor.id)}});}}):null;
 return async request=>{
  const url=new URL(request.url),publicRead=url.pathname==='/api/jarvis/campaigns/public',reply=(data,status=200)=>Response.json(data,{status,headers:{'Cache-Control':'no-store',Vary:publicRead?'Origin':'Cookie',...(publicRead?{'Access-Control-Allow-Origin':'https://www.dunerealms.com'}:{})}});
  try{
   if(!campaigns)throw new JarvisError('Campaign booking is unavailable.',503);
   if(publicRead){if(request.method!=='GET'||url.search)return reply({message:'Read-only campaign register.'},405);return reply({listings:await campaigns.browse()});}
   const actor=await authenticate(request);if(!actor)return reply({message:'Sign in first.'},401);
   if(request.method==='GET'){
    if([...url.searchParams.keys()].some(k=>k!=='application')||url.searchParams.getAll('application').length>1)throw new JarvisError('Choose one candidature.');
    const applicationId=url.searchParams.get('application');
    if(!applicationId){const {results}=await central.prepare("SELECT id,public_id,kind,faction,election_start FROM political_applications WHERE user_id=? AND status='submitted' AND election_start>? ORDER BY election_start,kind").bind(actor.id,(deps.clock||Date.now)()).all();return reply({applications:results});}
    const context=await campaigns.context(actor,applicationId),accounts=(await new PostbankPayments(bank,authority,deps).accounts(actor)).filter(a=>a.entityId===entityId('person',actor.id)&&a.canDebit);return reply({...context,accounts});
   }
   if(request.method!=='POST')return reply({message:'Method not allowed.'},405);
   if(request.headers.get('origin')!==origin)throw new JarvisError('Invalid request origin.',403);
   if(!/^application\/json(?:;|$)/i.test(request.headers.get('content-type')||''))throw new JarvisError('JSON required.',415);
   const raw=await request.text();if(raw.length>14000)throw new JarvisError('Booking request too large.',413);let input;try{input=JSON.parse(raw);}catch{throw new JarvisError('Invalid booking request.');}
   if(!input||Array.isArray(input)||typeof input!=='object'||!Array.isArray(input.hours))throw new JarvisError('Choose campaign hours.');
   return reply(await campaigns.book(actor,input),201);
  }catch(error){return reply({message:error instanceof JarvisError?error.message:'Campaign booking could not be confirmed.'},error instanceof JarvisError?error.status:503);}
 };
}
