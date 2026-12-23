import {mountNativeService} from './cp-v2-native-services.mjs';
import {mountPolicyDecisions} from './cp-v2-politics-decisions.mjs';
import {watchMenuHighlights} from './cp-v2-menu-highlights.mjs';
import {startCPAuthentication} from './cp-v2-auth.mjs';
import {mountPoliticsPage} from './cp-v2-politics-pages.mjs';
import {element as el} from './cp-v2-page-template.mjs';
import {ELECTIONS} from '../political-catalog.mjs';
import {POLITICAL_TABS,politicalRoute} from './cp-v2-politics-navigation.mjs';
const outer='https://www.dunerealms.com',content=document.querySelector('#content'),sidebar=document.querySelector('#sidebar'),sidebarRight=document.querySelector('#sidebar-right'),tabs=document.querySelector('#portals');
const artwork={elections:'seals/office-house_leader.png',offices:'seals/office-landsraad.png',tools:'seals/emperor-v1.png',decisions:'seals/office-landsraad.png'};
const icon=tab=>{const image=el('img');image.src=outer+'/assets/'+artwork[tab];image.alt='';return image;};
let ready=false,dispose=()=>{},current='',queued=false,lastHeight=0;
document.body.classList.toggle('politics-cp-embedded',parent!==window);
function measure(){queued=false;if(parent===window)return;const height=Math.ceil(Math.max(document.body.scrollHeight,document.body.getBoundingClientRect().height))+2;if(height!==lastHeight&&height>=100&&height<=200000){lastHeight=height;parent.postMessage({type:'dune-embed-size',height},outer);}}
function schedule(){if(!queued){queued=true;requestAnimationFrame(measure);}}
const observer=new ResizeObserver(schedule);observer.observe(document.body);
window.addEventListener('message',event=>{if(event.source===parent&&event.origin===outer&&event.data?.type==='dune-embed-measure')schedule();});
function show(){
 if(!ready)return;const route=politicalRoute(location.hash),key=route.tab+'/'+route.page;if(key===current)return;current=key;dispose();dispose=()=>{};
 const tab=POLITICAL_TABS.find(t=>t.id===route.tab),page=tab.pages.find(([id])=>id===route.page);
 content.setAttribute('aria-label',page[1]);
 sidebar.replaceChildren(el('div','ELECTION CHAMBERS','side-hero'));sidebarRight.replaceChildren(el('div','OFFICES & INSTRUMENTS','side-hero'));
 const menu=(host,title,items)=>{const block=el('section',undefined,'category-block');const summary=el('div',title,'category-heading'),links=el('div',undefined,'category-links');for(const[id,label]of items){const group=POLITICAL_TABS.find(t=>t.pages.some(([p])=>p===id));const link=el('a',undefined,'navitem');link.href='#'+group.id+'/'+id;link.dataset.menuHref=outer+'/government.html'+link.getAttribute('href');link.append(icon(group.id==='directory'?'elections':group.id),el('span',label));if(id===page[0])link.setAttribute('aria-current','page');links.append(link);}block.append(summary,links);host.append(block);};
 menu(sidebar,'Imperial Senate',[['imperial-elections','Emperor election'],['house-elections','House Leader elections']]);
 menu(sidebar,'Small Council',ELECTIONS.filter(e=>e.chamber==='Small Council').map(e=>['election-'+e.id,e.label]));
 menu(sidebar,'Voting Directory',POLITICAL_TABS.find(t=>t.id==='directory').pages);
 menu(sidebar,'Decisions & Schemes',POLITICAL_TABS.find(t=>t.id==='decisions').pages);
 menu(sidebar,'Participation',[['applications','My applications'],['electoral-roll','Electoral Roll']]);
 if(route.tab==='decisions'){const status=el('section',undefined,'policy-watch');for(const title of ['Active orders','Preparations','Commitments & alerts'])status.append(el('h3',title),el('p','Records will appear here when these powers become available.'));sidebarRight.append(status);}
 menu(sidebarRight,'Offices',[['office-register','All offices'],['imperial-senate','Imperial Senate'],['small-council','Small Council'],['politics-overview','My political record']]);
 menu(sidebarRight,'Councils',[['landsraad','Landsraad assembly'],['formal-council','House council'],['imperial-command','Imperial council']]);
 menu(sidebarRight,'Tools',POLITICAL_TABS.find(t=>t.id==='tools').pages);
 const hero=el('header',undefined,'hero'),seal=el('img'),heading=el('div');seal.src=outer+'/assets/seals/office-landsraad.png';seal.alt='';heading.append(el('h1',page[1]),el('p',tab.id==='decisions'?'Decisions and schemes of this office · Economic, Political and Communal.':tab.id==='directory'?'Meet the candidates, explore their campaigns and cast your eligible votes.':tab.id==='elections'?'Candidatures, verified eligibility and the existing ballots.':tab.id==='offices'?'The offices, councils and elected representatives of the realms.':'Proclamations and the existing government instruments.'));hero.append(seal,heading);
 const cards=el('div',undefined,'cards'),card=el('article',undefined,'card full citizen-page-full'),host=el('div',undefined,'citizen-live-host');card.append(host);cards.append(card);content.replaceChildren(hero,cards);
 dispose=page[0]==='election-boards'?mountNativeService(host,'election-boards',{singleHeading:true}):route.tab==='decisions'?mountPolicyDecisions(host,page[0].slice('decisions-'.length)):['office-register','imperial-senate','small-council'].includes(page[0])?mountOfficeRegister(host,page[0]):mountPoliticsPage(host,page[0]);
 history.replaceState(null,'','#'+key);if(parent!==window)parent.postMessage({type:'dune-politics-route',tab:route.tab,page:route.page},outer);
 sidebar.classList.remove('open');sidebarRight.classList.remove('open');document.querySelector('#mobile-menu').setAttribute('aria-expanded','false');schedule();
}
function mountOfficeRegister(host,view='office-register'){
 const controller=new AbortController();let active=true;const status=el('p','Checking the public office register…');status.setAttribute('role','status');host.append(status);
 fetch('/api/public/government',{credentials:'same-origin',cache:'no-store',signal:controller.signal}).then(async response=>{const data=await response.json();if(!response.ok)throw Error(data.message||'Office register unavailable.');if(!active)return;const grid=el('div',undefined,'politics-office-grid');
  for(const office of data.offices.filter(o=>view==='office-register'||o.chamber===(view==='imperial-senate'?'Imperial Senate':'Small Council'))){const card=el('article',undefined,'politics-office-card'),image=el('img');image.src=outer+'/assets/seals/'+office.art;image.alt='';image.width=image.height=76;card.append(image,el('small',office.scope),el('h2',office.name),el('p',office.description));if(office.holder){const link=el('a',office.holder.name);link.href=outer+'/people/'+encodeURIComponent(office.holder.username);link.target='_top';card.append(el('strong','In office'),link);}else card.append(el('p',office.state==='vacant'?'Awaiting an elected officeholder.':'Officeholder verification pending.'));grid.append(card);}
  host.replaceChildren(grid);
 }).catch(error=>{if(active)status.textContent=error.message;});return()=>{active=false;controller.abort();};
}
watchMenuHighlights(document.body);
tabs.hidden=true;tabs.replaceChildren();
document.querySelector('#mobile-menu').onclick=()=>{const open=sidebar.classList.toggle('open');sidebarRight.classList.toggle('open',open);document.querySelector('#mobile-menu').setAttribute('aria-expanded',String(open));};
window.addEventListener('hashchange',show);window.addEventListener('pagehide',()=>{dispose();observer.disconnect();},{once:true});
startCPAuthentication(user=>{if(!user.permissions?.includes('web.menu.game')){tabs.hidden=true;sidebar.hidden=true;sidebarRight.hidden=true;content.replaceChildren(el('p','Your account does not have access to the political chambers.'));return;}ready=true;show();});
