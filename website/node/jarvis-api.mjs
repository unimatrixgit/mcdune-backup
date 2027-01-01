import {createDeedPurchases} from './deed-purchases.mjs';
import {createDeedSaleKeys} from './deed-sale-keys.mjs';
import {createJarvisOrganisationContext} from './jarvis-organisation-context.mjs';
import {identity} from './auth.mjs';import {accessFor} from './permissions.mjs';
import {clanDeedAuthority} from './clan-deeds.mjs';import {CLAN_HOMEWORLDS} from '../control-panel/clans.mjs';
import {clanRecruitmentQuote} from './jarvis-recruitment-policy.mjs';
import {createPostbankAuthority,entityId} from './postbank-authority.mjs';import {PostbankPayments} from './postbank-payments.mjs';
import {createJarvisListings,publicJarvisListing,JarvisError} from './jarvis-listings.mjs';import {createJarvisPayments} from './jarvis-payments.mjs';
import {createJarvisClanRequests,createJarvisCompanyRequests,closeFilledJarvisListings,jarvisRequestDomain} from './jarvis-clan-requests.mjs';import {currentCodexEdition} from './organisation-key-service.mjs';
const uuid=v=>typeof v==='string'&&/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(v);
export function createJarvisServices(central,bank,settings={},deps={}){
 const authenticate=deps.authenticate||((r)=>identity(r,central)),access=deps.access||((u)=>accessFor(central,u)),origin=settings.CP_ORIGIN||'https://cp.dunerealms.com',clock=deps.clock||Date.now,edition=deps.edition||(()=>currentCodexEdition(central,settings));
 const bankAuthority=deps.bankAuthority||createPostbankAuthority(central,{bank}),payments=bank?createJarvisPayments(bank,bankAuthority,{clock}):null,organisationContext=createJarvisOrganisationContext(central,{clock});
 const authority=deps.authority||(async(user,{kind,id})=>{if(kind!=='clan')return organisationContext(user,{kind,id});if(!uuid(id))throw new JarvisError('Choose a clan.');
  const rights=await clanDeedAuthority(central,user.id,id),clan=rights.deed?.clan;if(!clan)return {canPublish:false};
  const member=await central.prepare('SELECT clan_role FROM site_clan_members WHERE clan_id=? AND user_id=?').bind(id,user.id).first(),count=await central.prepare('SELECT COUNT(*) total FROM site_clan_members WHERE clan_id=?').bind(id).first(),charterKind=rights.deed.kind;
  return {name:clan.name,worldName:CLAN_HOMEWORLDS.find(w=>w.key===clan.home_world)?.name||'',charterKind,payerEntityId:entityId('clan',id),canPublish:rights.canManage&&!clan.institution_key,canReview:!clan.institution_key&&(rights.canManage||['owner','officer'].includes(member?.clan_role)),recruitment:clanRecruitmentQuote({charterKind,memberCount:Number(count.total),protectedInstitution:!!clan.institution_key})};
 });
 const listings=bank?createJarvisListings(bank,{authority,reserveFee:async(tx,input)=>{if(settings.POSTBANK_ENABLED!=='true')throw new JarvisError('Bank processing is unavailable. No fee was charged.',503);return payments.reserve(tx,input);},edition,clock,promotionChannels:deps.promotionChannels||[]}):null;
 const purchases=settings.POSTBANK_ENABLED==='true'&&bank&&deps.organisationKeys?(deps.deedPurchases||createDeedPurchases(central,bank,deps.organisationKeys,{authority:bankAuthority,clock})):null;
 const deedSales=purchases?.sales||(deps.organisationKeys?createDeedSaleKeys(central,deps.organisationKeys,{clock}):null);
 const describeDeed=async row=>{const deed=await deedSales?.describe(row);return deed?{...deed,purchaseAvailable:!!purchases&&deed.state==='open'}:null;};
 const requests=bank?createJarvisClanRequests(central,bank):null,companyRequests=bank&&central.companyDeedsEnabled?createJarvisCompanyRequests(central,bank):null;
 if(requests)requests.afterReview=()=>closeFilledJarvisListings(central,bank,{clock});if(companyRequests)companyRequests.afterReview=()=>closeFilledJarvisListings(central,bank,{clock,kind:'company'});
 const reconcile=async()=>{await closeFilledJarvisListings(central,bank,{clock});if(companyRequests)await closeFilledJarvisListings(central,bank,{clock,kind:'company'});};
 const supported=kind=>kind==='clan'||kind==='company'&&!!companyRequests;
 const organisation=(kind,id)=>central.prepare(kind==='clan'?'SELECT version FROM site_clans WHERE id=? AND active=1':"SELECT d.version FROM corrino_companies c JOIN site_company_deeds d ON d.company_id=c.id WHERE c.id=? AND c.status='active'").bind(id).first();
 const ownMembership=(kind,id)=>kind==='clan'?central.prepare('SELECT clan_id FROM site_clan_members WHERE user_id=?').bind(id).first():central.prepare("SELECT c.id FROM corrino_companies c WHERE c.status='active' AND (c.ceo_account_id=? OR EXISTS(SELECT 1 FROM site_company_members m WHERE m.company_id=c.id AND m.user_id=?)) LIMIT 1").bind(id,id).first();
 const reply=(value,status=200,pub=false)=>Response.json(value,{status,headers:{'Cache-Control':'no-store',Vary:pub?'Origin':'Cookie',...(pub?{'Access-Control-Allow-Origin':'https://www.dunerealms.com'}:{})}});
 const invoke=async(request,body,kind='clan')=>{const handler=kind==='clan'?deps.invokeClans:deps.invokeCompany;if(!handler)throw new JarvisError('Organisation application handling is unavailable.',503);const headers=new Headers(request.headers);headers.delete('content-length');headers.set('Content-Type','application/json');return handler(new Request(origin+(kind==='clan'?'/api/clans':'/api/companies/recruitment'),{method:'POST',headers,body:JSON.stringify(body)}));};
 const api=async request=>{
  const url=new URL(request.url),path=url.pathname;
  try{
   if(!bank)throw new JarvisError('J.A.R.V.I.S. recruitment is temporarily unavailable.',503);
   if(request.method==='GET'&&path==='/api/jarvis/listings'){
    if(url.search)throw new JarvisError('Unknown listing filter.');await reconcile();const rows=await listings.browse(),active=new Map();
    for(const kind of ['clan','company']){const ids=[...new Set(rows.filter(r=>r.organisationKind===kind).map(r=>r.organisationId))];let records=[];if(ids.length&&supported(kind))records=(await central.prepare((kind==='clan'?'SELECT id FROM site_clans WHERE active=1':"SELECT id FROM corrino_companies WHERE status='active'")+' AND id IN ('+ids.map(()=>'?').join(',')+')').bind(...ids).all()).results;active.set(kind,new Set(records.map(r=>r.id)));}
    const visible=[];for(const row of rows.filter(r=>active.get(r.organisationKind)?.has(r.organisationId))){if(row.type==='deeds'){const deed=await describeDeed(row);if(deed)visible.push(deed);}else visible.push(row);}return reply({listings:visible,edition:await edition()},200,true);
   }
   if(request.method==='GET'&&/^\/api\/jarvis\/listings\/[a-f0-9-]{36}$/i.test(path)){
    const id=path.split('/').at(-1);if(!uuid(id)||url.search)throw new JarvisError('Choose a listing.');const row=await bank.first('SELECT * FROM jarvis_listings WHERE id=?',[id]);if(!row)throw new JarvisError('Listing not found.',404);const projected=publicJarvisListing(row),listing=projected.type==='deeds'?await describeDeed(projected):projected;if(!listing)throw new JarvisError('Current deed listing unavailable.',404);return reply({listing},200,true);
   }
   if(!['GET','POST'].includes(request.method))return reply({message:'Method not allowed.'},405);
   const user=await authenticate(request);if(!user)return reply({message:'Sign in to use J.A.R.V.I.S.'},401);if(!(await access(user)).nodes.includes('web.menu.game'))throw new JarvisError('Game account access required.',403);
   if(request.method==='GET'&&path==='/api/jarvis/deed-purchase'){
    const listingId=url.searchParams.get('listing');if(!uuid(listingId)||url.searchParams.size!==1)throw new JarvisError('Choose one deed offer.');if(!purchases)throw new JarvisError('Deed purchasing is unavailable.',503);return reply(await purchases.quote(user,listingId));
   }
   if(request.method==='GET'&&path==='/api/jarvis/deed-purchase/status'){
    const id=url.searchParams.get('id');if(!uuid(id)||url.searchParams.size!==1)throw new JarvisError('Choose one purchase.');if(!purchases)throw new JarvisError('Deed purchasing is unavailable.',503);return reply(await purchases.status(user,id));
   }
   if(request.method==='GET'&&path==='/api/jarvis/context'){
    if([...url.searchParams.keys()].some(k=>!['kind','id'].includes(k))||url.searchParams.getAll('kind').length>1||url.searchParams.getAll('id').length>1)throw new JarvisError('Choose one organisation.');
    const kind=url.searchParams.get('kind')||'clan';let id=url.searchParams.get('id');if(!id&&kind==='clan')id=(await ownMembership(kind,user.id))?.clan_id;
    await reconcile();const data=await listings.context(user,{kind,id});if(!supported(kind))return reply({...data,applications:[],accounts:[]});
    const current=await organisation(kind,id),d=jarvisRequestDomain(kind),applications=data.canReview?(await central.prepare('SELECT a.username,j.listing_id,j.message,r.status,r.created_at FROM '+d.requests+' r LEFT JOIN '+d.applications+' j ON r.'+d.column+'=j.'+d.column+' AND r.user_id=j.user_id JOIN site_accounts a ON a.id=r.user_id WHERE r.'+d.column+'=? ORDER BY r.created_at DESC LIMIT 100').bind(id).all()).results:[];
    const accounts=data.canPublish?(await new PostbankPayments(bank,bankAuthority,{clock}).accounts(user)).filter(a=>a.entityId===data.payerEntityId&&a.canDebit):[];return reply({...data,clanVersion:Number(current?.version),organisationVersion:Number(current?.version),applications,accounts});
   }
   if(request.method==='GET'&&path==='/api/jarvis/application'){
    const listingId=url.searchParams.get('listing');if(!uuid(listingId)||[...url.searchParams.keys()].some(k=>k!=='listing')||url.searchParams.getAll('listing').length!==1)throw new JarvisError('Choose a recruitment listing.');
    const row=await bank.first('SELECT * FROM jarvis_listings WHERE id=?',[listingId]);if(!row||row.definition_id==='entity-transfer'||!supported(row.organisation_kind))throw new JarvisError('Recruitment listing not found.',404);
    const kind=row.organisation_kind,d=jarvisRequestDomain(kind),own=await ownMembership(kind,user.id),link=await central.prepare('SELECT minecraft_uuid FROM site_game_links WHERE user_id=?').bind(user.id).first(),current=await organisation(kind,row.organisation_id),application=await central.prepare('SELECT r.status,j.listing_id FROM '+d.requests+' r LEFT JOIN '+d.applications+' j ON j.'+d.column+'=r.'+d.column+' AND j.user_id=r.user_id WHERE r.'+d.column+'=? AND r.user_id=?').bind(row.organisation_id,user.id).first();
    return reply({listing:publicJarvisListing(row),hasClan:kind==='clan'&&!!own,hasMembership:!!own,linked:!!link,application:application?.listing_id===listingId?application.status:null,existingApplication:application?.status==='pending',canApply:row.state==='open'&&!!current&&!own&&!!link&&application?.status!=='pending'});
   }
   if(request.method!=='POST')return reply({message:'Not found.'},404);
   if(request.headers.get('origin')!==origin)throw new JarvisError('Request origin rejected.',403);
   const raw=await request.text();if(raw.length>6000)throw new JarvisError('Request too large.',413);let body;try{body=JSON.parse(raw);}catch{throw new JarvisError('Invalid J.A.R.V.I.S. request.');}
   if(!body||typeof body!=='object'||Array.isArray(body))throw new JarvisError('Invalid J.A.R.V.I.S. request.');
   const fresh=await authenticate(request);if(fresh?.id!==user.id||!(await access(fresh)).nodes.includes('web.menu.game'))throw new JarvisError('Your session changed.',403);
   if(path==='/api/jarvis/deed-purchase'){if(!purchases)throw new JarvisError('Deed purchasing is unavailable.',503);return reply(await purchases.begin(fresh,body),202);}
   if(path==='/api/jarvis/publish'){if(body.type==='entity-transfer'){if(!deedSales)throw new JarvisError('Deed-key publication is unavailable.',503);const {type,...input}=body;const key=await deedSales.issue(fresh,input);const result=await listings.publishKey(fresh,key.keyId,{verify:deedSales.listing});return reply({ok:true,...result,listing:await describeDeed(result.listing)},201);}return reply(await listings.publish(fresh,body),201);}
   if(path==='/api/jarvis/cancel'){const listing=await bank.first('SELECT definition_id FROM jarvis_listings WHERE id=?',[body.id]);if(listing?.definition_id==='entity-transfer'){if(!deedSales)throw new JarvisError('Deed-key publication is unavailable.',503);return reply(await listings.cancel(fresh,body,{beforeCancel:()=>deedSales.cancel(fresh,body.id)}));}return reply(await listings.cancel(fresh,body));}
   if(path==='/api/jarvis/apply'){
    if(!uuid(body.listingId)||body.confirmed!==true)throw new JarvisError('Confirm your application.');const listing=await bank.first("SELECT * FROM jarvis_listings WHERE id=? AND state='open'",[body.listingId]);if(!listing||listing.definition_id==='entity-transfer'||!supported(listing.organisation_kind))throw new JarvisError('This recruitment listing is no longer open.',409);
    const kind=listing.organisation_kind,d=jarvisRequestDomain(kind),previous=await central.prepare("SELECT j.listing_id FROM "+d.applications+" j JOIN "+d.requests+" r ON r."+d.column+"=j."+d.column+" AND r.user_id=j.user_id WHERE j."+d.column+"=? AND j.user_id=? AND r.status='pending'").bind(listing.organisation_id,user.id).first();if(previous?.listing_id===listing.id)return reply({ok:true,replayed:true,[kind+'Id']:listing.organisation_id});
    const current=await organisation(kind,listing.organisation_id);if(!current)throw new JarvisError('Organisation unavailable.',409);
    return invoke(request,{action:'request',[kind+'Id']:listing.organisation_id,version:Number(current.version),jarvisListingId:listing.id,applicationMessage:body.message||''},kind);
   }
   if(path==='/api/jarvis/review'){const kind=body.kind||'clan';if(!supported(kind))throw new JarvisError('Choose a supported recruitment organisation.');return invoke(request,{action:'review',[kind+'Id']:body.organisationId,version:body.version,target:body.target,decision:body.decision},kind);}
   return reply({message:'Not found.'},404);
  }catch(error){return reply({message:error instanceof JarvisError?error.message:'The J.A.R.V.I.S. instruction could not be confirmed.'},error instanceof JarvisError?error.status:503);}
 };
 return {api,requests,companyRequests,listings,payments,purchases};
}

