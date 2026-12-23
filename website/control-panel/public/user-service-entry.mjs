import {politicsDestination} from '/v2/cp-v2-politics-navigation.mjs';
const SERVICES={
 clan:{title:'Household Affairs',art:'nav-clan-v2.webp',permission:'web.menu.game',pages:['clan-shops','clan-kits','clan-bank','clan-quests-clan'],styles:['clans.css','clan-center.css','center-portals.css','kit-generator.css','kit-market.css'],modules:['./clans.mjs','./clan-shop.mjs']},
 politics:{title:'Realm & Politics',art:'seals/office-landsraad.png',permission:'web.menu.game',pages:['landsraad','council-motd','house-elections','imperial-elections','applications','electoral-roll','formal-council','imperial-command','imperial-water','imperial-spice'],styles:['center-portals.css','v2/cp-v2-politics-native.css'],modules:['./politics.mjs']},
 exchange:{title:'Commodity Exchange',art:'nav-exchange-v2.webp',permission:null,pages:['exchange'],styles:['exchange.css'],modules:['./exchange.mjs']},
 'mail-settings':{title:'Correspondence Settings',art:'imperial-post-logo.svg',permission:null,pages:['security'],styles:['internal-mail.css'],modules:['./internal-mail.mjs']},
 webmail:{title:'DuneRealms Mail',art:'imperial-post-logo.svg',permission:null,pages:['webmail'],styles:['git-control.css','mail-workspace.css'],modules:['./webmail.mjs']},
 bank:{title:'Imperial Postbank',art:'imperial-postbank-v2.png',permission:'web.bank.personal.view',pages:['personal-bank'],styles:['banking.css'],modules:['./banking.mjs']},
 inbox:{title:'My Correspondence',art:'imperial-post-logo.svg',permission:null,pages:['shared-inbox','company-inbox','clan-inbox','faction-inbox','imperial-inbox','staff-inbox'],styles:['internal-mail.css'],modules:['./internal-mail.mjs']},
 tailor:{title:'Imperial Tailor',art:'nav-clan-v2.webp',permission:'web.menu.inventory',pages:['kits-exchange','kit-checkout','kit-story','kit-receipts'],styles:['kit-generator.css','kit-market.css'],modules:['./kit-market.mjs']}
};
const key=new URL(location.href).searchParams.get('service'),spec=SERVICES[key],status=document.querySelector('#service-status'),dashboard=document.querySelector('#dashboard');
function visibility(){if(!spec)return;let page=location.hash.slice(1);if(!spec.pages.includes(page)){page=spec.pages[0];history.replaceState(null,'','#'+page);}for(const section of dashboard.children){if(section.tagName!=='SECTION')continue;const hidden=section.id!==page;if(section.hidden!==hidden)section.hidden=hidden;}}
try{
 if(!spec)throw Error('This workspace does not exist.');
 const response=await fetch('/api/auth/session',{credentials:'same-origin',cache:'no-store',signal:AbortSignal.timeout(15000)}),session=await response.json();
 if(!response.ok||!session.authenticated)throw Error('Sign in to open this workspace.');
 if(spec.permission&&!session.user?.permissions?.includes(spec.permission))throw Error('Your account does not have permission to open this workspace.');
 document.title=spec.title+' · DuneRealms';document.body.dataset.service=key;if(key==='clan')document.body.classList.add('clan-operations-embedded');if(key==='inbox'&&new URL(location.href).searchParams.get('mailboxes')==='sidebar')document.body.classList.add('mailboxes-in-sidebar');
 const heading=document.querySelector('#service-heading'),image=document.createElement('img'),title=document.createElement('h1');image.src='https://www.dunerealms.com/assets/'+spec.art;image.alt='';title.textContent=spec.title;heading.append(image,title);
 try{if(parent!==window&&new URL(document.referrer).origin===location.origin)heading.hidden=true;}catch{}
 for(const href of spec.styles){const css=document.createElement('link');css.rel='stylesheet';css.href='/'+href;document.head.append(css);}
 if(key==='mail-settings'){const section=document.createElement('section');section.id='security';dashboard.append(section);}
 if(key==='webmail'){const check=await fetch('/api/mail/me',{credentials:'same-origin',cache:'no-store',signal:AbortSignal.timeout(15000)}),mail=await check.json();if(!check.ok||!mail.linked)throw Error(mail.message||'No verified DuneRealms mailbox is connected to this account.');}
 if(key==='tailor'){const section=document.createElement('section');section.id='kits-exchange';dashboard.append(section);}
 visibility();window.addEventListener('hashchange',visibility);
 document.addEventListener('click',event=>{const link=event.target.closest('a[href]');if(!link)return;const destinations={'#game':'#realm/game','#security':'#realm/security','#rewards-redeem':'#realm/rewards-codes','#redeem-code':'#realm/rewards-codes','#loan-centre':'#bank/loan-centre','#bank-dashboard':'#bank/bank-dashboard'};if(key==='politics'){for(const page of spec.pages)destinations['#'+page]=politicsDestination('politics',page);destinations['#shared-inbox']='#post/mail-inbox';}const destination=destinations[link.getAttribute('href')];if(destination){link.href=destination.startsWith('https://www.dunerealms.com/government.html#')?destination:'https://cp.dunerealms.com/'+destination;link.target='_top';}});

 const observer=new MutationObserver(visibility);observer.observe(dashboard,{childList:true,subtree:true,attributes:true,attributeFilter:['hidden']});window.addEventListener('pagehide',()=>observer.disconnect(),{once:true});
 for(const path of spec.modules){const module=await import(path);if(key==='bank'&&new URL(location.href).searchParams.get('wire')==='1'){if(!await module.openPersonalWireTransfer()){status.textContent='Wire Transfer is unavailable until your authorised accounts can be loaded.';status.dataset.keep='true';}}if(key==='inbox'){const params=new URL(location.href).searchParams,folder=params.get('folder')||'INBOX',composeMessage=params.get('compose')==='1';if(['INBOX','Sent','Drafts','Trash','Archive'].includes(folder)){const result=await module.openInternalMailView({folder,composeMessage});if(!result.ready){status.textContent=result.message;visibility();status.dataset.keep='true';}}}}
 visibility();if(status.dataset.keep!=='true')status.remove();
}catch(error){status.textContent=error.message+' ';const login=document.createElement('a');login.href='https://cp.dunerealms.com/';login.target='_top';login.textContent='Open your account →';status.append(login);}
