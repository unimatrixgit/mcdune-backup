(()=>{
 'use strict';if(window.__duneRealmDesign)return;window.__duneRealmDesign=true;
 const root='https://www.dunerealms.com';
 if(!document.querySelector('link[data-realm-design],link[href*="/realm-design.css"]')){const css=document.createElement('link');css.rel='stylesheet';css.href=(location.hostname==='wiki.dunerealms.com'?'':root)+'/realm-design.css?v=every-page-1';css.dataset.realmDesign='';document.head.append(css);}
 const embedded=window.top!==window.self;if(embedded)document.documentElement.classList.add('dune-embedded');
 document.body.classList.add('dr-design');const workspace=!!document.querySelector('#portals')&&!!document.querySelector('#content');if(workspace)document.body.classList.add('dr-workspace');
 const nativeHost=({'forums.dunerealms.com':'boards','support.dunerealms.com':'support','shop.dunerealms.com':'shop','wiki.dunerealms.com':'wiki','mail.dunerealms.com':'mail'})[location.hostname]||(location.pathname.startsWith('/git/')?'git':null);if(nativeHost){document.body.classList.add('dr-native','dr-native-'+nativeHost);document.body.dataset.realmPage=nativeHost;}
 const header=document.querySelector('header.dune-site-header');
 if(header&&!header.querySelector('.dr-header-brand')){
  const brand=header.querySelector('.wordmark'),nav=header.querySelector('nav'),toggle=header.querySelector('.menu-toggle');
  if(brand&&nav){
   const utility=document.createElement('div');utility.className='dr-header-utility';
   const caption=document.createElement('span');caption.textContent='JAVA + BEDROCK · THE CARAVAN ENDURES';
   const links=document.createElement('span');for(const[label,url]of[['Support','https://support.dunerealms.com/'],['My account','https://cp.dunerealms.com/']]){const a=document.createElement('a');a.textContent=label;a.href=url;links.append(a);}utility.append(caption,links);
   const art=document.createElement('div');art.className='dr-header-brand';art.append(brand);
   const bar=document.createElement('div');bar.className='dr-header-bar';if(toggle)bar.append(toggle);bar.append(nav);
   const account=document.createElement('a');account.className='dr-header-account';account.href=root+'/install.html';const icon=document.createElement('img');icon.src=root+'/assets/nav-home-v2.webp';icon.alt='';account.append(icon,document.createTextNode('Play now'));bar.append(account);
   header.replaceChildren(utility,art,bar);header.dataset.realmDesign='every-page-1';
  }
 }
 // Upgrade both generated and older native-service headers to the accepted masthead.
 if(header){
  const art=header.querySelector('.dr-header-brand'),bar=header.querySelector('.dr-header-bar');
  if(art&&!art.querySelector('.dr-masthead-caption'))for(const [side,text]of [['left','THE CARAVAN ENDURES'],['right','WRITE YOUR CHAPTER']]){const caption=document.createElement('span');caption.className='dr-masthead-caption '+side;caption.textContent=text;art.append(caption);}
  for(const badge of header.querySelectorAll('.wordmark small,.alpha-badge,.version-badge'))badge.remove();
  const caption=header.querySelector('.dr-header-utility>span');if(caption)caption.textContent='◆    MINECRAFT    /    JAVA + BEDROCK';
  if(bar&&!bar.querySelector('.dr-nav-account')){const account=document.createElement('a');account.className='dr-nav-account';account.href='https://cp.dunerealms.com/';const icon=document.createElement('img');icon.src=root+'/assets/nav-account-v2.webp';icon.alt='';account.append(icon,document.createTextNode('My account'));bar.insertBefore(account,bar.querySelector('.dr-header-account'));}
  const play=bar?.querySelector('.dr-header-account');if(play)play.replaceChildren(document.createTextNode('▶  Play now'));
  const accountMenu=header.querySelector('[data-dune-nav-group="My Account"],[data-dune-nav-group="My account"]');
  if(accountMenu&&bar){bar.querySelector('.dr-nav-account')?.remove();accountMenu.classList.add('dr-account-menu');}
  if(bar&&!bar.querySelector('[data-staff-access]')){const staff=document.createElement('a');staff.className='dr-nav-account dr-staff-link';staff.dataset.staffAccess='';staff.hidden=true;staff.href='https://cp.dunerealms.com/#bureau/user-management';const icon=document.createElement('img');icon.src=root+'/assets/nav-staff-v2.webp';icon.alt='';staff.append(icon,document.createTextNode('Staff'));bar.insertBefore(staff,bar.querySelector(':scope>.dr-nav-account')||play);if(!embedded)fetch('https://cp.dunerealms.com/api/welcome',{credentials:'include',cache:'no-store',signal:AbortSignal.timeout(6000)}).then(r=>r.ok?r.json():null).then(context=>{staff.hidden=context?.staffAccess!==true;}).catch(()=>{});}
 }
 header?.querySelector('.dune-memorial')?.remove();
 // The host page owns one banner; embedded services keep their content width.
 if(!embedded&&!workspace&&!document.querySelector('.arrival-grid,.dune-support-workspace-hero')&&!document.querySelector('.dr-page-banner,.section-banner')&&header){
  const main=document.querySelector('main,#content,#main-content,.main-content,#container>#content');
  const title=document.querySelector('main h1,.main-content h1,#content h1'),label=title?.textContent.trim()||document.title.replace(/\s*[|—·]\s*DuneRealms.*$/i,'').trim();
  if(main&&(title||nativeHost)){const banner=document.createElement('section');banner.className='dr-page-banner';const icon=document.createElement('img');icon.src=root+'/assets/'+({boards:'nav-boards-v2.webp',support:'nav-support-v2.webp',shop:'nav-shop-v1.webp',wiki:'nav-manual-v2.webp',git:'nav-manual-v2.webp',mail:'nav-support-v2.webp'})[nativeHost||'wiki'];icon.alt='';icon.width=80;icon.height=92;const content=document.createElement('div');const crumbs=document.createElement('div');crumbs.className='dr-breadcrumb';const home=document.createElement('a');home.href=root+'/';home.textContent='DuneRealms';crumbs.append(home,document.createTextNode(' / '+label));const heading=document.createElement('h1');heading.textContent=label;content.append(crumbs,heading);banner.append(icon,content);main.before(banner);main.classList.add('dr-page-content');document.body.classList.add('dr-interior');}
 }
 if(nativeHost==='wiki'&&!embedded){const main=document.querySelector('.mw-body,#content,.main-content');if(main&&!document.querySelector('.dr-wiki-placeholder')){const notice=document.createElement('section');notice.className='dr-wiki-placeholder';const heading=document.createElement('h2');heading.textContent='The Dunopedia is being updated';const copy=document.createElement('p');copy.textContent='The existing wiki is an archive and may describe outdated features. Updated guides will be published here.';const link=document.createElement('a');link.href=root+'/manual.html';link.textContent='Open the player field manual →';notice.append(heading,copy,link);main.prepend(notice);}}
 function polishContent(){
  if(nativeHost==='support')for(const image of document.querySelectorAll('img.avatar[src]')){try{const u=new URL(image.src,location.href),fallback=u.searchParams.get('d')||u.searchParams.get('default');if((u.hostname==='gravatar.com'||u.hostname.endsWith('.gravatar.com'))&&u.pathname.startsWith('/avatar/')&&['mm','mp'].includes(fallback)&&!u.searchParams.has('f')&&!u.searchParams.has('forcedefault')){u.searchParams.delete('default');u.searchParams.set('d',root+'/assets/support-avatar-default.png');image.src=u.href;}}catch{}}
  // The common footer owns one visual instance; embedded workspaces leave it to their outer page.
  const footers=[...document.querySelectorAll('footer.dune-shared-footer')];
  if(embedded){for(const footer of footers)footer.hidden=true;}
  else if(footers.length){
   const keeper=footers.find(f=>f.parentElement===document.body)||footers[0];
   for(const footer of footers)for(const tribute of footer.querySelectorAll('.dune-memorial'))tribute.remove();
   for(const duplicate of footers){if(duplicate===keeper)continue;for(const notice of duplicate.querySelectorAll('.legal-notice'))keeper.after(notice);duplicate.remove();}
   const links=new Map();for(const a of keeper.querySelectorAll('nav a')){const previous=links.get(a.href);if(previous){for(const key of ['data-dune-git-footer','data-dune-api-footer','data-bank-rates'])if(a.hasAttribute(key))previous.setAttribute(key,a.getAttribute(key));a.remove();}else{links.set(a.href,a);if(a.href===root+'/api.html')a.setAttribute('data-dune-api-footer','1');if(a.href===root+'/rates-and-charges.html')a.setAttribute('data-bank-rates','1');}}
  }

  if(nativeHost==='boards'){const nav=document.querySelector('#content>.navigation');if(nav&&document.querySelector('.dune-board-category')&&nav.textContent.trim()==='DuneRealms Forums'&&nav.querySelectorAll('a').length<=1)nav.hidden=true;for(const status of document.querySelectorAll('.forum_status[title],.subforumicon[title]')){const label=status.title;if(status.getAttribute('aria-label')!==label)status.setAttribute('aria-label',label);if(!status.classList.contains('ajax_mark_read'))status.setAttribute('role','img');}}
  const account=header?.querySelector('nav [data-dune-nav-group="My Account"]');if(account){account.classList.add('dr-account-menu');header.querySelector('.dr-header-bar>.dr-nav-account:not(.dr-staff-link)')?.remove();}
  if(document.querySelector('.dr-page-banner'))for(const h of document.querySelectorAll('main h1'))if(!h.classList.contains('dr-content-title')){h.classList.add('dr-content-title');h.setAttribute('role','heading');h.setAttribute('aria-level','2');}
  // Keep calendar, editor and data-grid table structures under their owners.
  for(const table of document.querySelectorAll('main table,#content table,.main-content table,.mw-body table,.repository table,.page-content table'))if(!table.closest('.table-scroll,.table-wrap,.dataTables_wrapper,.fc,.tox,.CodeMirror,[role=grid]')){const wrap=document.createElement('div');wrap.className='table-scroll dr-table-scroll';wrap.tabIndex=0;wrap.setAttribute('aria-label','Scrollable table');table.before(wrap);wrap.append(table);}
 }
 polishContent();let pending=false;new MutationObserver(()=>{if(pending)return;pending=true;requestAnimationFrame(()=>{pending=false;polishContent();});}).observe(document.body,{childList:true,subtree:true});
})();

;(function mountSharedHomepageHeader(template,groups,root,update=updateReleaseBadge,release=RELEASE){
 if(window.__duneHomepageHeaderMounted||window.top!==window.self)return;
 const old=document.querySelector('header.dune-site-header');
 const original=document.querySelector('header.masthead');
 const utility=(original||old)?.previousElementSibling,bar=(original||old)?.nextElementSibling;
 if(!old&&!(original&&utility?.classList.contains('utility')&&bar?.classList.contains('nav-bar')))return;
 window.__duneHomepageHeaderMounted=true;
 const home=!!document.querySelector('.arrival-grid')&&!!document.querySelector('#play-dialog');
 const host=document.createElement('dune-shared-header');host.hidden=true;
 const shadow=host.attachShadow({mode:'open'});
 const from=location.hostname==='wiki.dunerealms.com'?'':root;
 const load=(path)=>{const link=document.createElement('link');link.rel='stylesheet';link.href=from+path;shadow.append(link);return new Promise(resolve=>{link.onload=()=>resolve(true);link.onerror=()=>resolve(false);});};
 const loaded=[load('/preview/portal.css'),load('/preview/sections.css'),load('/realm-design.css?v=shared-homepage-header-1')];
 const holder=document.createElement('template');holder.innerHTML=template;shadow.append(holder.content);
  const brand=shadow.querySelector('.brand'),releaseBadge=document.createElement('span');releaseBadge.className='shared-alpha-badge';brand.append(releaseBadge);
  const releaseApi=location.hostname==='cp.dunerealms.com'?'/api/menu-badges':'https://cp.dunerealms.com/api/menu-badges';
  update(releaseBadge,releaseApi,release);
 const nav=shadow.querySelector('#portal-navigation'),toggle=shadow.querySelector('.menu-toggle'),actions=shadow.querySelector('.nav-actions');
 // Reuse the original homepage structure, maintaining all PR602 destinations in the matching menu groups.
 const addLink=(box,label,href)=>{const a=document.createElement('a');a.href=href;a.textContent=label;box.append(a);};
 for(const group of nav.querySelectorAll('details')){
  const label=group.querySelector('summary').childNodes[0].textContent.trim();
  const box=group.querySelector('.dropdown');
  for(const [text,href] of groups[label]||[])if(![...box.querySelectorAll('a')].some(a=>a.href===href))addLink(box,text,href);
 }
 // Keep the actual account control in its homepage position; its menu preserves the existing shared account routes.
 const account=actions.querySelector('.account-link'),accountGroup=document.createElement('details');accountGroup.className='shared-account-group';
 const summary=document.createElement('summary');summary.className=account.className;summary.append(...account.childNodes);
 const accountBox=document.createElement('div');accountBox.className='dropdown';for(const [label,href] of groups['My Account']||[])addLink(accountBox,label,href);
 accountGroup.append(summary,accountBox);account.replaceWith(accountGroup);
 const staff=actions.querySelector('[data-staff-access]');
 const oldStaff=old?.querySelector('[data-staff-access]')||bar?.querySelector('[data-staff-access]');
 if(oldStaff){staff.hidden=oldStaff.hidden;const mirror=new MutationObserver(()=>{staff.hidden=oldStaff.hidden;});mirror.observe(oldStaff,{attributes:true,attributeFilter:['hidden']});setTimeout(()=>mirror.disconnect(),10000);}
 const welcome=location.hostname==='cp.dunerealms.com'?'/api/welcome':'https://cp.dunerealms.com/api/welcome';
 fetch(welcome,{credentials:'include',cache:'no-store',signal:AbortSignal.timeout(6000)}).then(r=>r.ok?r.json():null).then(context=>{if(context)staff.hidden=context.staffAccess!==true;}).catch(()=>{});
 const play=actions.querySelector('[data-play]');play.addEventListener('click',()=>{close();const dialog=document.querySelector('#play-dialog');if(home&&dialog?.showModal)dialog.showModal();else location.href=root+'/install.html';});
 const menus=[...shadow.querySelectorAll('details')];
 function close(){for(const menu of menus)menu.open=false;nav.classList.remove('open');toggle.setAttribute('aria-expanded','false');}
 toggle.addEventListener('click',()=>{const open=toggle.getAttribute('aria-expanded')!=='true';nav.classList.toggle('open',open);toggle.setAttribute('aria-expanded',String(open));});
 for(const menu of menus)menu.addEventListener('toggle',()=>{if(menu.open)for(const other of menus)if(other!==menu)other.open=false;});
 document.addEventListener('click',e=>{if(!e.composedPath().includes(host))close();});
 document.addEventListener('keydown',e=>{if(e.key==='Escape'){const active=menus.find(m=>m.open);close();active?.querySelector('summary').focus();}});
 for(const a of shadow.querySelectorAll('a'))a.addEventListener('click',close);
 const here=new URL(location.href);
 const active=home?'Home':here.hostname==='forums.dunerealms.com'||/\/(discord|staff|community-records|news)/.test(here.pathname)?'Community':here.hostname==='support.dunerealms.com'||here.hostname==='wiki.dunerealms.com'||/\/manual|\/install/.test(here.pathname)?'Discover':here.hostname==='shop.dunerealms.com'||/\/exchange|\/kits/.test(here.pathname)?'Trade':/\/realm-hub/.test(here.pathname)?'The realm':null;
 const homeLink=nav.querySelector('.nav-home');if(!home)homeLink.removeAttribute('aria-current');
 for(const item of nav.children){if(item.textContent.trim().startsWith(active||'\0')){const current=item.querySelector('summary')||item;current.setAttribute('aria-current','page');current.classList.add('shared-current');}}
 // Managed badges remain in shared header links only; the same endpoint remains authoritative.
 for(const badge of old?.querySelectorAll('.dune-new-overlay')||[]){const source=badge.closest('a');const target=[...shadow.querySelectorAll('.dropdown a')].find(a=>a.href===source?.href);if(target){const mark=document.createElement('span');mark.className='shared-menu-badge';mark.textContent=badge.textContent;target.append(mark);}}
 const badges=location.hostname==='cp.dunerealms.com'?'/api/menu-badges':'https://cp.dunerealms.com/api/menu-badges';
 fetch(badges,{cache:'no-store'}).then(r=>r.ok?r.json():null).then(data=>{for(const a of shadow.querySelectorAll('.dropdown a')){const item=data?.items?.find(x=>x.href===a.href);if(['NEW','UPDATE'].includes(item?.badge)){const badge=a.querySelector('.shared-menu-badge')||document.createElement('span');badge.className='shared-menu-badge';badge.textContent=item.badge;if(!badge.parentNode)a.append(badge);}}}).catch(()=>{});
 (old||utility).before(host);
 Promise.all(loaded).then(results=>{
  if(results.some(x=>!x)){host.remove();window.__duneHomepageHeaderMounted=false;return;}
  if(old){old.remove();if(utility?.classList.contains('utility'))utility.remove();if(bar?.classList.contains('nav-bar'))bar.remove();}
  else{utility.remove();original.remove();bar.remove();}
  host.hidden=false;
 });
})("<div class=\"utility\"><div class=\"wrap utility-inner\"><span><i class=\"spark\" aria-hidden=\"true\">◆</i> MINECRAFT <span class=\"muted\">/</span> JAVA + BEDROCK</span><span><a href=\"https://support.dunerealms.com/\">Support</a><span class=\"utility-divider\"></span><a href=\"https://cp.dunerealms.com/\">Sign in</a><a href=\"https://cp.dunerealms.com/?mode=register\">Create account <span aria-hidden=\"true\">↗</span></a></span></div></div>\r\n<header class=\"masthead\"><div class=\"masthead-ornament left\" aria-hidden=\"true\"><span></span> THE CARAVAN ENDURES <span></span></div><a href=\"https://www.dunerealms.com/\" class=\"brand\"><img src=\"https://www.dunerealms.com/assets/dunerealms-season-logo-v2.webp\" width=\"1392\" height=\"508\" alt=\"DuneRealms · The Quest for Tavren II Aedrecht\"></a><div class=\"masthead-ornament right\" aria-hidden=\"true\"><span></span> WRITE YOUR CHAPTER <span></span></div></header>\r\n<div class=\"nav-bar\"><div class=\"wrap nav-inner\"><button class=\"menu-toggle\" type=\"button\" aria-expanded=\"false\" aria-controls=\"portal-navigation\">Menu <span aria-hidden=\"true\">☰</span></button><nav id=\"portal-navigation\" aria-label=\"Portal navigation\"><a class=\"nav-home\" href=\"https://www.dunerealms.com/\" aria-current=\"page\">Home</a><details><summary>Discover <span aria-hidden=\"true\">⌄</span></summary><div class=\"dropdown\"><a href=\"https://www.dunerealms.com/#worlds\">Explore the worlds</a><a href=\"https://www.dunerealms.com/lets-play.html\">Let&rsquo;s Play Manual</a><a href=\"https://www.dunerealms.com/imperial-recipe-book.html\">Imperial Recipe Book</a><a href=\"https://wiki.dunerealms.com/\">The Dunopedia</a></div></details><details><summary>Community <span aria-hidden=\"true\">⌄</span></summary><div class=\"dropdown\"><a href=\"https://forums.dunerealms.com/\">Forums</a><a href=\"https://www.dunerealms.com/discord.html\">Discord</a><a href=\"https://www.dunerealms.com/staff.html\">People of the realm</a><a href=\"https://www.dunerealms.com/news-archive.html\">News & updates</a><a href=\"https://www.dunerealms.com/community-records.html\">Latest bans & appeals</a></div></details><details><summary>Trade <span aria-hidden=\"true\">⌄</span></summary><div class=\"dropdown\"><a href=\"https://www.dunerealms.com/exchange.html\">Player Exchange</a><a href=\"https://www.dunerealms.com/exchange.html?type=kits\">Equipment & kits</a><a href=\"https://cp.dunerealms.com/#bank/bank-overview\">Imperial Postbank</a><a href=\"https://shop.dunerealms.com/\">Community shop</a></div></details><details><summary>The realm <span aria-hidden=\"true\">⌄</span></summary><div class=\"dropdown\"><a href=\"https://www.dunerealms.com/realm-hub.html#clan\">Clans</a><a href=\"https://www.dunerealms.com/realm-hub.html#company\">Companies</a><a href=\"https://www.dunerealms.com/realm-hub.html#politics\">Politics & Houses</a></div></details></nav><div class=\"nav-actions\"><a class=\"staff-link\" data-staff-access hidden href=\"https://cp.dunerealms.com/#bureau/user-management\"><img src=\"https://www.dunerealms.com/assets/nav-staff-v2.webp\" alt=\"\">Staff</a><a class=\"account-link\" href=\"https://cp.dunerealms.com/\"><img src=\"https://www.dunerealms.com/assets/nav-account-v2.webp\" alt=\"\" width=\"28\" height=\"28\"> My account</a><button class=\"button gold compact\" type=\"button\" data-play><span aria-hidden=\"true\">▶</span> Play now</button></div></div></div>",{"Discover":[["Explore worlds","https://www.dunerealms.com/#worlds","nav-home-v2.webp"],["Let’s Play Manual","https://www.dunerealms.com/lets-play.html","nav-manual-v2.webp"],["Imperial Recipe Book","https://www.dunerealms.com/imperial-recipe-book.html","nav-manual-v2.webp"]],"Community":[["Forums","https://forums.dunerealms.com/","nav-boards-v2.webp"],["Discord","https://www.dunerealms.com/discord.html","nav-discord-v2.webp"],["People of the realm","https://www.dunerealms.com/staff.html","nav-staff-v2.webp"],["News & updates","https://www.dunerealms.com/news-archive.html","nav-boards-v2.webp"],["Events","https://cp.dunerealms.com/#events/events-calendar","nav-home-v2.webp"],["Latest bans & appeals","https://www.dunerealms.com/community-records.html","nav-support-v2.webp"]],"Trade":[["Player Exchange","https://www.dunerealms.com/exchange.html","nav-exchange-v2.webp"],["Equipment & kits","https://www.dunerealms.com/exchange.html?type=kits","imperial-atelier-v1.webp"],["Imperial Postbank","https://cp.dunerealms.com/#bank/bank-overview","imperial-postbank-v2.png"],["Community shop","https://shop.dunerealms.com/","nav-shop-v1.webp"]],"The realm":[["Clans","https://www.dunerealms.com/realm-hub.html#clan","nav-clan-v2.webp"],["Companies","https://www.dunerealms.com/realm-hub.html#company","exchange-company-jobs-v1.png"],["Politics & offices","https://www.dunerealms.com/realm-hub.html#politics","seals/office-landsraad.png"]],"My Account":[["My dashboard","https://cp.dunerealms.com/","nav-account-v2.webp"],["Mail","https://cp.dunerealms.com/#post/mail-inbox","nav-support-v2.webp"],["Quests","https://clans.dunerealms.com/#quests/quests","exchange-quests-v1.png"],["Support","https://support.dunerealms.com/","nav-support-v2.webp"],["Staff sign in","https://cp.dunerealms.com/#bureau/user-management","nav-staff-v2.webp"],["DuneForge","https://cp.dunerealms.com/#forge/git-workspace","nav-manual-v2.webp"]]},"https://www.dunerealms.com",(async function updateReleaseBadge(badge,releaseApi,fallback,fetcher=fetch){
 const label=(stage,version)=>{
  if(!['alpha','beta'].includes(stage)||typeof version!=='string'||!/^\d+(?:\.\d+){3}$/.test(version))throw Error('Invalid release branding');
  return (stage==='beta'?'Open Beta':'Alpha')+' '+version;
 };
 const read=async url=>{
  const response=await fetcher(url,{cache:'no-store'});
  if(!response.ok)throw Error('Release branding unavailable');
  return response.json();
 };
 badge.textContent=label(fallback.stage,fallback.version);
 try{
  const release=await read(releaseApi);
  badge.textContent=label(release.stage,release.releaseVersion);
 }catch{
  try{
   const release=await read('/release.json');
   badge.textContent=label(release.stage,release.version);
  }catch{/* Keep the built release label. */}
 }
}),{"stage":"beta","version":"1.2.0.1"});

;(function mountSharedFooterBrands(html){
 if(window.top!==window.self)return;
 function sync(){for(const footer of document.querySelectorAll('footer.dune-shared-footer')){if(footer.querySelector('[data-footer-sponsors]'))continue;const template=document.createElement('template');template.innerHTML=html;const old=footer.querySelector('.dune-hosting-badge');if(old)old.replaceWith(template.content);else footer.insertBefore(template.content,footer.querySelector('small'));}}
 sync();new MutationObserver(sync).observe(document.body,{childList:true,subtree:true});
})("<div class=\"dune-footer-sponsors\" data-footer-sponsors=\"1\"><a class=\"dune-corrino-badge\" href=\"https://www.dunerealms.com/corrino-group.html\" aria-label=\"Corrino Group\"><img src=\"https://www.dunerealms.com/assets/corrino-group-v4.png\" alt=\"Corrino Group\" width=\"165\" height=\"58\"></a><a class=\"dune-hosting-badge\" href=\"https://www.hetzner.com/\" target=\"_blank\" rel=\"noopener noreferrer\"><span>Powered by</span><img src=\"data:image/svg+xml;base64,PHN2ZyB4bWxucz0iaHR0cDovL3d3dy53My5vcmcvMjAwMC9zdmciIHZpZXdCb3g9IjAgMCAxODEuNDIgMjIuMjQiPjxkZWZzPjxzdHlsZT4uY2xzLTF7ZmlsbDojZDUwYzJkO308L3N0eWxlPjwvZGVmcz48dGl0bGU+RWxlbWVudCAxPC90aXRsZT48ZyBpZD0iRWJlbmVfMiIgZGF0YS1uYW1lPSJFYmVuZSAyIj48ZyBpZD0iTG9nb19QdXIiIGRhdGEtbmFtZT0iTG9nbyBQdXIiPjxnIGlkPSJMb2dvIj48ZyBpZD0iSEVUWk5FUiI+PHBhdGggY2xhc3M9ImNscy0xIiBkPSJNMTc0LjA1LDE0LjEyYTEwLjIyLDEwLjIyLDAsMCwwLDQuNTMtMmwwLDBhNi4xNSw2LjE1LDAsMCwwLDEuNjgtNC43OCw3LjcxLDcuNzEsMCwwLDAtMS4xNC00LjA2QTYuNDcsNi40NywwLDAsMCwxNzMuODQuMDlsLTEuMDksMEwxNzAuMiwwLDE1OC42NiwwYy0uNywwLTEsLjI5LTEsMVYyMS4yMmMwLC43LjI5LDEsMSwxaDNjLjcsMCwxLS4yOSwxLTF2LTYuN2gzLjY3YTMuNDgsMy40OCwwLDAsMSwyLjE3LjkxbDUuODIsNS44NWEzLjA4LDMuMDgsMCwwLDAsMiwuOTJoNC40N2MuNywwLC44Ny0uNDEuMzgtLjkxWm0tLjc2LTQuM0gxNjIuNjRWNC43MmgxMC42NWEyLjEzLDIuMTMsMCwwLDEsMS44NywyLjE1di43OUEyLjE0LDIuMTQsMCwwLDEsMTczLjI5LDkuODJaIi8+PHBhdGggY2xhc3M9ImNscy0xIiBkPSJNMTUzLDE3LjUySDEzNi40N1YxMy4zNWgxMy4xOWMuNywwLDEtLjI5LDEtMVY5LjkyYzAtLjctLjI5LTEtMS0xaC0xMy4yVjQuNzZIMTUzYy43LDAsMS0uMjksMS0xVjFjMC0uNy0uMjktMS0xLTFIMTMyLjM4Yy0uNywwLTEsLjI5LTEsMVYyMS4yNGMwLC43LjI5LDEsMSwxSDE1M2MuNywwLDEtLjI5LDEtMVYxOC41MUMxNTQsMTcuODEsMTUzLjY3LDE3LjUyLDE1MywxNy41MloiLz48cGF0aCBjbGFzcz0iY2xzLTEiIGQ9Ik0xMjcuNzMsNy4zYTcuMjUsNy4yNSwwLDAsMC0xLjEzLTRBNi42MSw2LjYxLDAsMCwwLDEyMS4yNCwwTDEwNi4wOCwwYy0uNzEsMC0xLC4yOS0xLDFWMjEuMjJjMCwuNy4yOSwxLDEsMWgzLjI2Yy43LDAsMS0uMjgsMS0xVjQuNzNsOC43OCwwYzEuODcsMCwzLjY5LDEuMjQsMy42OSwzLjExVjIxLjI0YzAsLjcuMjksMSwxLDFoMi45NWMuNzEsMCwxLS4yOSwxLTFaIi8+PHBhdGggY2xhc3M9ImNscy0xIiBkPSJNMTAwLjQ3LDE3LjM5bC0xNC4yNSwwTDEwMC41LDQuODRhMi41NywyLjU3LDAsMCwwLDEtMS44NFYxYzAtLjctLjMtMS0xLTFINzkuODNjLS43LDAtMSwuMjktMSwxVjMuNzdjMCwuNy4yOSwxLDEsMUg5My4wOEw3OS43OSwxNy4yNGEyLjYyLDIuNjIsMCwwLDAtMSwxLjg0djIuMTdjMCwuNy4yOSwxLDEsMWwyMC42NSwwYy43LDAsMS0uMjksMS0xVjE4LjM4QzEwMS40NiwxNy42OCwxMDEuMTcsMTcuMzksMTAwLjQ3LDE3LjM5WiIvPjxwYXRoIGNsYXNzPSJjbHMtMSIgZD0iTTc0LjE5LDBINTMuNTVjLS43MSwwLTEsLjI4LTEsMVYzLjc2YzAsLjcuMjgsMSwxLDFoNy43OFYyMS4yNGMwLC43LjI5LDEsMSwxaDMuM2MuNywwLDEtLjI5LDEtMVY0Ljc1aDcuNTdjLjcsMCwxLS4yOSwxLTFWMUM3NS4xOC4zMiw3NC44OSwwLDc0LjE5LDBaIi8+PHBhdGggY2xhc3M9ImNscy0xIiBkPSJNNDcuOTEsMTcuNTJIMzEuNDFWMTMuMzVINDQuNmMuNywwLDEtLjI5LDEtMVY5LjkyYzAtLjctLjI4LTEtMS0xSDMxLjQxVjQuNzZoMTYuNWMuNywwLDEtLjI5LDEtMVYxYzAtLjctLjI5LTEtMS0xSDI3LjMzYy0uNywwLTEsLjI5LTEsMVYyMS4yNGMwLC43LjI5LDEsMSwxSDQ3LjkxYy43LDAsMS0uMjksMS0xVjE4LjUxQzQ4LjksMTcuODEsNDguNjEsMTcuNTIsNDcuOTEsMTcuNTJaIi8+PHBhdGggY2xhc3M9ImNscy0xIiBkPSJNMjEuNjMsMEgxOC41MmMtLjcsMC0xLC4yOS0xLDFWOC44N0g1LjEzVjFjMC0uNy0uMjktMS0xLTFIMUMuMjksMCwwLC4yOSwwLDFWMjEuMjVjMCwuNzEuMjksMSwxLDFINC4xM2MuNywwLDEtLjI4LDEtMXYtOGgxMi40djhjMCwuNy4yOSwxLDEsMWgzLjExYy43LDAsMS0uMjksMS0xVjFDMjIuNjIuMzIsMjIuMzMsMCwyMS42MywwWiIvPjwvZz48L2c+PC9nPjwvZz48L3N2Zz4=\" alt=\"Hetzner\" width=\"181\" height=\"22\"></a></div>");
