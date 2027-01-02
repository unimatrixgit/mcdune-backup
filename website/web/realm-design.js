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
