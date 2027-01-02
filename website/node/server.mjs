import {initializeElectionRallies} from './election-rallies.mjs';
import {initializeClanFaith} from './clan-faith.mjs';
import {initializeWorldTrade} from './world-trade-governance.mjs';
import {POLITICAL_REVIEW_PUBLICATION_SCHEMA} from './political-reviews.mjs';
import {POLITICAL_PERSON_REPLY_SCHEMA} from './political-agreements.mjs';
import {POLITICAL_DECISION_SCHEMA} from './political-decisions.mjs';
import {initializeKitsets} from './kitsets.mjs';
import {prepareBoardKeyReadModel} from './board-key-runtime.mjs';
import {createShopSales} from './shop-sales.mjs';
import {initializePassiveOrders} from './political-passive-orders.mjs';
import {POLITICAL_APPOINTMENT_SCHEMA} from './political-appointments.mjs';
import {NETWORK_LAYOUT_SCHEMA} from './organisation-network.mjs';
import {createCompanyEmblems} from '../control-panel/company-emblems.mjs';
import {initializeCompanyDeeds} from './company-deeds.mjs';
import {createPublicOrganisations} from './public-organisations.mjs';
import {createPublicClans} from './public-clans.mjs';
import {releaseCommitFromModuleUrl} from './release-identity.mjs';
import {startNativeSyncRetryWorker} from './native-sync-outbox.mjs';
import {createPublicGovernment} from './public-government.mjs';
import {createMemorials} from './memorials.mjs';
import {initializeLifeStatus} from './life-status.mjs';
import {SHARED_HEADER} from '../scripts/portal-navigation.mjs';
import {initializeOrganisation} from './organisation-model.mjs';
import {createGitIdentityRoute,initializeGitIdentities,gitProxyIdentity} from './git-identity.mjs';
import {createPublicExchange} from './exchange-public.mjs';
import {createKitCatalogueBridge,createPublicKitMarket} from './kit-catalogue.mjs';
import {publicBanCards,publicAppealCards,publicBanList,publicAccountBans} from './public-bans.mjs';
import {initializeRanks,can} from './permissions.mjs';
import {createServer} from 'node:http';
import {readFile} from 'node:fs/promises';
import {pathToFileURL} from 'node:url';
import worker from '../dist/server/index.js';
import {openDatabase} from './mysql.mjs';
import {createAuth,identity,safeReturn} from './auth.mjs';
import {createWorldStatus} from './world-status.mjs';
import {createPublicStaffRoster,initializePublicRoster} from './public-staff-roster.mjs';
import {createForgejoProxy,forgejoIdentityHeader} from './forgejo-proxy.mjs';
import {createContact} from './contact.mjs';
import {createGameLink} from './game-link.mjs';
import {createCommunityRewards} from './community-rewards.mjs';
import {initializeCompanyRegistry,listPublicCompanies} from './company-registry.mjs';
import {initializeShareLedger} from './share-ledger.mjs';
import {createPublicNews} from './news.mjs';
import {createMenuBadges} from './menu-badges.mjs';
import {createSearchVisibility} from './search-visibility.mjs';
const root=new URL('./public/',import.meta.url);
const servingCommit=releaseCommitFromModuleUrl(import.meta.url);
const security={'X-Content-Type-Options':'nosniff','Referrer-Policy':'strict-origin-when-cross-origin','Content-Security-Policy':"default-src 'self'; frame-src https://cp.dunerealms.com https://shop.dunerealms.com; img-src 'self' https://shop.dunerealms.com https://www.dunerealms.com https://cp.dunerealms.com https://support.dunerealms.com https://forums.dunerealms.com data:; style-src 'self' https://fonts.googleapis.com; font-src 'self' https://fonts.gstatic.com; script-src 'self'; connect-src 'self' https://cp.dunerealms.com; base-uri 'self'; object-src 'none'; frame-ancestors 'self'"};
export function createApplication(db,settings={},dependencies={}) {
  const origin=new URL(settings.PUBLIC_ORIGIN||'https://dunerealms.com').origin;
  const auth=createAuth(db,origin),publicClans=createPublicClans(db),publicOrganisations=createPublicOrganisations(db);
  const gitIdentity=createGitIdentityRoute(db,settings,origin);
  const worldStatus=createWorldStatus(settings);
  const publicRoster=createPublicStaffRoster(db);const memorials=createMemorials(db,settings);
  const publicGovernment=createPublicGovernment(db);
  const contact=createContact(settings);
  const gameLink=createGameLink(db,settings,origin);
  const rewards=createCommunityRewards(db,settings,origin);
  const publicNews=createPublicNews(db);const publicExchange=createPublicExchange(db,settings);
  const shopSales=createShopSales();
  const publicKits=createPublicKitMarket(settings,{fetcher:dependencies.kitCatalogueFetch||fetch});
  const searchVisibility=createSearchVisibility(db);const menuBadges=createMenuBadges(db,settings);
  return async function handle(request) {
    const url=new URL(request.url);
    if(url.pathname==='/ci-build.json'&&servingCommit)return ['GET','HEAD'].includes(request.method)?new Response(request.method==='HEAD'?null:JSON.stringify({commit:servingCommit}),{headers:{'Content-Type':'application/json; charset=utf-8','Cache-Control':'no-store'}}):new Response('Method not allowed',{status:405});
    if(url.pathname==='/api/kits/catalogue')return publicKits(request);
    if(url.pathname==='/api/shop-sales')return shopSales(request);
    if(url.pathname==='/api/menu-badges')return menuBadges(request);
    // Discord publishes canonical /news/:slug-:id links. Route these before
    // static assets so published articles cannot fall through to a Worker 404.
    const articleResponse=await searchVisibility.route(request);
    if(articleResponse)return articleResponse;
    if(url.pathname.startsWith('/git/sso/')||url.pathname==='/api/git/me')return gitIdentity(request);
    if(url.pathname==='/api/exchange/listings')return publicExchange(request);
    // Website articles use the editorial register, before the legacy Discord feed.
    if(url.pathname==='/api/news'||url.pathname.startsWith('/api/news/')||url.pathname==='/api/home/forum')return publicNews(request);
    const publicModeration={'/api/public/bans':()=>publicBanCards(db),'/api/public/appeals':()=>publicAppealCards(db,request),'/api/public/ban-list':()=>publicBanList(db,request),'/api/public/account-bans':()=>publicAccountBans(db)};
    if(Object.hasOwn(publicModeration,url.pathname))return request.method==='GET'?publicModeration[url.pathname]():new Response('Method not allowed',{status:405});
    if(url.pathname.startsWith('/memorial/')||['/memorial.css','/memorial.js'].includes(url.pathname))return memorials(request);
    if(url.pathname.startsWith('/api/company-emblems/'))return createCompanyEmblems(db)(request);
    if(/^\/api\/public\/(companies|political-houses)(?:\/|$)/.test(url.pathname))return publicOrganisations(request);
    if(url.pathname.startsWith('/api/public/clans/'))return publicClans(request);
    if(/^\/(?:clans\/[a-z0-9]{2,6}|(?:companies|political-houses)(?:\/[a-z0-9_-]{1,64})?)\/?$/i.test(url.pathname)||['/news-format.mjs','/organisation-network.mjs','/organisation-public.js','/clans.css','/clan-directory-view.mjs','/clan-public.css','/clan-public.js','/clan-dynasty.js','/dynastic-address.mjs','/clan-dynasty.css','/dune-date.js','/dune-date.mjs'].includes(url.pathname)){
      if(!['GET','HEAD'].includes(request.method))return new Response('Method not allowed',{status:405});
      const asset=/^\/(clans|companies|political-houses)(?:\/|$)/.test(url.pathname)?'clan.html':url.pathname.slice(1),shared={'news-format.mjs':'../../web/news-format.mjs','organisation-network.mjs':'organisation-network.mjs','clans.css':'clans.css','clan-directory-view.mjs':'clan-directory-view.mjs','dune-date.mjs':'dune-date.mjs','dynastic-address.mjs':'dynastic-address.mjs','clan-dynasty.js':'clan-dynasty.mjs','clan-dynasty.css':'clan-dynasty.css','dune-date.js':'dune-date.mjs'};
      const content=request.method==='HEAD'?null:await readFile(shared[asset]?new URL('../control-panel/public/'+shared[asset],import.meta.url):new URL(asset,root));
      return new Response(asset==='clan.html'&&content?content.toString().replace('<!--SHARED_HEADER-->',SHARED_HEADER):content,{headers:{...security,'Content-Type':(asset.endsWith('.html')?'text/html':asset.endsWith('.css')?'text/css':'text/javascript')+'; charset=utf-8','Cache-Control':'no-store'}});
    }
    // Rebuilt Citizen Passport pages; never fall through to missing Worker routes.
    if(/^\/people\/[a-z0-9_]{3,32}\/?$/.test(url.pathname)||['/passport.css','/passport.js'].includes(url.pathname)){
      if(!['GET','HEAD'].includes(request.method))return new Response('Method not allowed',{status:405});
      const asset=url.pathname.startsWith('/people/')?'passport.html':url.pathname.slice(1);
      const type=asset.endsWith('.html')?'text/html':asset.endsWith('.css')?'text/css':'text/javascript';
      const content=request.method==='HEAD'?null:await readFile(new URL(asset,root));
      return new Response(asset==='passport.html'&&content?content.toString().replace('<!--SHARED_HEADER-->',SHARED_HEADER):content,{headers:{...security,'Content-Type':type+'; charset=utf-8','Cache-Control':'no-store'}});
    }
    if(url.pathname.startsWith('/api/community/'))return rewards(request);
    if(url.pathname==='/api/game-link'||url.pathname.startsWith('/api/game-link/'))return gameLink(request);
    if(url.pathname.startsWith('/api/contact/'))return contact(request);
    if(url.pathname==='/api/staff/roster')return publicRoster(request);
    if(url.pathname==='/api/public/government')return publicGovernment(request);
    if(url.pathname==='/api/companies'){
      if(request.method!=='GET')return Response.json({message:'Method not allowed'},{status:405});
      return Response.json({companies:await listPublicCompanies(db)},{headers:{'Cache-Control':'no-store'}});
    }
    if(url.pathname==='/api/worlds')return request.method==='GET'?worldStatus():new Response('Method not allowed',{status:405});
    if(url.pathname==='/signin-with-chatgpt')return Response.redirect(origin+'/login.html?return_to='+encodeURIComponent(safeReturn(url.searchParams.get('return_to'))),302);
    if(url.pathname==='/healthz'){await db.prepare('SELECT 1 AS ok').first();return Response.json({status:'ok',database:'connected'},{headers:{'Cache-Control':'no-store'}});}
    if(url.pathname.startsWith('/api/auth/'))return auth(request);
    if(['/login.html','/login.js','/login.css'].includes(url.pathname)){
      if(!['GET','HEAD'].includes(request.method))return new Response('Method not allowed',{status:405});
      const type=url.pathname.endsWith('.js')?'text/javascript':url.pathname.endsWith('.css')?'text/css':'text/html';
      return new Response(request.method==='HEAD'?null:await readFile(new URL(url.pathname.slice(1),root)),{headers:{...security,'Cache-Control':'no-store','Content-Type':type+'; charset=utf-8'}});
    }
    // These identity headers are trusted by Sites, but are untrusted input on a public Node server.
    const headers=new Headers(request.headers);
    for(const key of [...headers.keys()])if(key.startsWith('oai-')||key.startsWith('x-internal-'))headers.delete(key);
    const user=await identity(request,db);
    if(user){headers.set('oai-authenticated-user-id',user.id);if(await can(db,user,'cp.accounts.view'))headers.set('oai-authenticated-user-email','verified-staff@dunerealms.internal');}
    const forwarded=new Request(request.url,{method:request.method,headers,body:['GET','HEAD'].includes(request.method)?undefined:request.body,duplex:'half'});
    const response=await worker.fetch(forwarded,{...settings,DB:db,FORUM_ADMIN_EMAILS:'verified-staff@dunerealms.internal',SUPPORT_STAFF_EMAILS:'verified-staff@dunerealms.internal'});
    const type=response.headers.get('Content-Type')||'';
    if(request.method!=='HEAD'&&(type.includes('text/html')||type.includes('javascript'))){
      const body=(await response.text()).replaceAll('Sign in with ChatGPT','Sign in to DuneRealms');
      const out=new Headers(response.headers);out.delete('Content-Length');out.set('Content-Security-Policy',security['Content-Security-Policy']);
      return new Response(body,{status:response.status,headers:out});
    }
    return response;
  };
}
export async function start(settings=process.env) {
  const db=await openDatabase(settings);await db.query(POLITICAL_DECISION_SCHEMA);await db.query(POLITICAL_PERSON_REPLY_SCHEMA);await db.query(POLITICAL_REVIEW_PUBLICATION_SCHEMA);await initializeWorldTrade(db);await initializeElectionRallies(db);await initializeClanFaith(db);db.worldTradeEnabled=settings.WORLD_TRADE_ENABLED==='true';db.politicalDecisionsEnabled=true;await initializeKitsets(db);if(db.organisationAccessEnabled)await initializeOrganisation(db);await initializeRanks(db);await initializeGitIdentities(db);await initializePublicRoster(db);await initializeLifeStatus(db);await initializeCompanyRegistry(db);await initializeCompanyDeeds(db);await initializePassiveOrders(db);await db.query(NETWORK_LAYOUT_SCHEMA);db.networkLayoutsEnabled=true;for(const sql of POLITICAL_APPOINTMENT_SCHEMA)await db.query(sql);db.politicalAppointmentsEnabled=true;await initializeShareLedger(db);if(settings.SYSTEM_BOARDS_ENABLED==='1')await prepareBoardKeyReadModel(db);const handle=createApplication(db,settings),origin=new URL(settings.PUBLIC_ORIGIN||'https://dunerealms.com').origin;
  let forgeHeader=settings.FORGEJO_AUTH_HEADER;
  if(!forgeHeader&&settings.FORGEJO_URL){const config=await readFile(settings.FORGEJO_CONFIG_FILE||'/home/dunerealms/apps/forgejo/custom/conf/app.ini','utf8');forgeHeader=forgejoIdentityHeader(config);}
  if(settings.FORGEJO_URL&&!/^[A-Za-z0-9-]+$/.test(forgeHeader||''))throw Error('DuneGit proxy identity header is not configured.');
  const forgejo=createForgejoProxy({...settings,FORGEJO_AUTH_HEADER:forgeHeader},gitProxyIdentity(db,settings));
  const server=createServer(async(req,res)=>{
    try{
      if(forgejo(req,res))return;
      req.setTimeout(15000);
      let bytes=0;const chunks=[];for await(const chunk of req){bytes+=chunk.length;if(bytes>65536){res.writeHead(413);res.end('Request too large');return;}chunks.push(chunk);}
      const path=req.url||'/';if(!path.startsWith('/')||path.startsWith('//')){res.writeHead(400);res.end('Bad request');return;}
      const request=new Request(origin+path,{method:req.method,headers:req.headers,body:['GET','HEAD'].includes(req.method)?undefined:Buffer.concat(chunks)});
      const result=await handle(request),outgoing=new Headers(security);for(const [key,value]of result.headers)outgoing.set(key,value);outgoing.set('Content-Security-Policy',path.startsWith('/git/sso/')?(result.headers.get('Content-Security-Policy')||security['Content-Security-Policy']):security['Content-Security-Policy']);res.writeHead(result.status,Object.fromEntries(outgoing));res.end(Buffer.from(await result.arrayBuffer()));
    }catch(error){console.error('Request failed:',error.code||error.name);if(!res.headersSent)res.writeHead(503,{'Content-Type':'application/json','Cache-Control':'no-store'});res.end(JSON.stringify({message:'The website is temporarily unavailable.'}));}
  });
  const stopOrganisationSync=db.organisationAccessEnabled?startNativeSyncRetryWorker(db):()=>{};server.once('close',stopOrganisationSync);
  server.requestTimeout=300000;server.headersTimeout=10000;
  await new Promise((resolve,reject)=>{server.once('error',reject);server.listen(Number(settings.PORT||3000),'127.0.0.1',resolve);});
  console.log('DuneRealms website running on localhost:'+Number(settings.PORT||3000)+'; MySQL connected.');
  const shutdown=()=>server.close(async()=>{await db.close();process.exit(0);});process.once('SIGTERM',shutdown);process.once('SIGINT',shutdown);
  return server;
}
if(process.argv[1]&&import.meta.url===pathToFileURL(process.argv[1]).href)await start();
