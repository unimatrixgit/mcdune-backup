import {startCPAuthentication} from './cp-v2-auth.mjs';
import {element as el} from './cp-v2-page-template.mjs';
import {COMPANY_MENU,companyPage} from './cp-v2-company-navigation.mjs';
import {mountNativeService} from './cp-v2-native-services.mjs';
import {mountClaims} from './cp-v2-claims.mjs';
import {watchMenuHighlights} from './cp-v2-menu-highlights.mjs';
const outer='https://corp.dunerealms.com',assets='https://www.dunerealms.com/assets/',content=document.querySelector('#content'),left=document.querySelector('#sidebar'),right=document.querySelector('#sidebar-right'),portals=document.querySelector('#portals');
let companies=[],selected=null,ready=false,dispose=()=>{};
const picture=(src,cls='')=>{const image=el('img',undefined,cls);image.src=assets+src;image.alt='';return image;};
function measure(){if(parent!==window){const height=Math.ceil(document.body.scrollHeight)+2;if(height>=100&&height<=200000)parent.postMessage({type:'dune-embed-size',height},outer);}}
const observer=new ResizeObserver(()=>requestAnimationFrame(measure));observer.observe(document.body);
window.addEventListener('message',event=>{if(event.source===parent&&event.origin===outer&&event.data?.type==='dune-embed-measure')measure();});
function render(){
 if(!ready)return;dispose();dispose=()=>{};const page=companyPage(location.hash),company=companies.find(c=>c.id===selected),label=COMPANY_MENU.find(([id])=>id===page)[1];
 left.replaceChildren(el('div','COMPANY AFFAIRS','side-hero'));right.replaceChildren(el('div','THE CORPORATE LEDGER','side-hero'));portals.replaceChildren();portals.classList.add('company-switcher');
 const selector=el('select'),selectionLabel=el('label','Your companies');selector.setAttribute('aria-label','Choose your company');for(const item of companies){const option=el('option',item.name);option.value=item.id;selector.append(option);}if(!companies.length){const option=el('option','No companies available');option.value='';selector.append(option);}selector.value=selected||'';selector.disabled=!companies.length;selector.onchange=()=>{selected=selector.value;const url=new URL(location.href);url.searchParams.set('company',selected);history.replaceState(null,'',url);render();};selectionLabel.append(selector);portals.append(picture('clans/vaerkring-v1.png'),selectionLabel);
 const group=el('section',undefined,'category-block');group.append(el('div','Company workspace','category-heading'));for(const[id,title]of COMPANY_MENU){const link=el('a',title,'navitem');link.href='#company/'+id;link.dataset.menuHref=outer+'/#company/'+id;if(id===page)link.setAttribute('aria-current','page');group.append(link);}left.append(group);
 const back=el('a','← Account Centre','navitem');back.href='https://cp.dunerealms.com/';back.target='_top';left.append(back);
 const identity=el('section',undefined,'company-record');identity.append(picture('clans/vaerkring-v1.png'),el('h2',company?.name||'Company CP'),el('p',company?company.role+' · '+company.status:'Your corporate workspace'),el('p','A charter. A purpose. A place among the stars.'));right.append(identity);
 const guide=el('section',undefined,'company-record');guide.append(el('h3','Charters & estates'),el('p','Company land will belong to the organisation. Officers, boundaries and estate upgrades will be managed here.'));right.append(guide);
 const hero=el('header',undefined,'hero company-hero'),copy=el('div');copy.append(el('small','SPACING GUILD · COMMERCE & ENTERPRISE'),el('h1',label),el('p',company?.name||'Select an enterprise to open its workspace.'));hero.append(picture('clans/vaerkring-v1.png'),copy);
 const cards=el('div',undefined,'cards'),card=el('article',undefined,'card full citizen-page-full'),host=el('div',undefined,'citizen-live-host');card.append(host);cards.append(card);content.replaceChildren(hero,cards);
 if(!company){host.append(el('h2','Your enterprise starts here'),el('p','No company is currently registered with you as founder or CEO. Your companies will appear here when the registry grants you access.'));}
 else if(page==='claims')dispose=mountClaims(host,{kind:'company',name:company.name});
 else if(page==='boards'){dispose=mountNativeService(host,'company-boards',{singleHeading:true,organisationId:company.id});}
 else if(page==='overview'){
  const banner=el('section',undefined,'company-charter');banner.append(el('small','REGISTERED ENTERPRISE'),el('h2',company.name),el('p',company.description||'The company charter has no description yet.'));host.append(banner);
  const grid=el('div',undefined,'company-facts');for(const [key,value]of [['Registry',company.slug],['Standing',company.status],['Founder',company.founder_name||'Not listed'],['CEO',company.ceo_name||'Not appointed']]){const tile=el('article');tile.append(el('small',key),el('strong',value));grid.append(tile);}host.append(grid);
  const claims=el('a','Explore Claims →','company-primary-link');claims.href='#company/claims';host.append(claims);
 }else{
  const descriptions={people:'Company officers, members and their responsibilities will be managed here.',treasury:'Company accounts and obligations remain in Imperial Postbank. Your estate budgets and upkeep will appear here.',commerce:'Company procurement, contracts and trading permissions will be gathered here.',acquisitions:'Company sales are coming soon. A player may found one company; selling it does not restore that allowance. Further companies can be acquired by purchase.',subsidiaries:'Bought companies remain separate, keeping their records, claims and loans. Previous owners retain access; special powers and final management authority pass to the mother company.',projects:'Company quests, commissions and shared projects will appear here.',settings:'Company charter settings and role permissions will be managed here.'};
  const panel=el('section',undefined,'company-planned');panel.append(picture(page==='treasury'?'imperial-postbank-v2.png':'corrino-founding-marks-v1.png'),el('small','COMING SOON'),el('h2',label),el('p',descriptions[page]));host.append(panel);
  if(page==='treasury'){const bank=el('a','Open Imperial Postbank →','company-primary-link');bank.href='https://cp.dunerealms.com/#bank/personal-bank';bank.target='_top';host.append(bank);}
 }
 const route='company/'+page;history.replaceState(null,'','#'+route);if(parent!==window)parent.postMessage({type:'dune-company-route',page,company:selected},outer);left.classList.remove('open');right.classList.remove('open');document.querySelector('#mobile-menu').setAttribute('aria-expanded','false');measure();
}
document.querySelector('#mobile-menu').onclick=()=>{const open=left.classList.toggle('open');right.classList.toggle('open',open);document.querySelector('#mobile-menu').setAttribute('aria-expanded',String(open));};
window.addEventListener('hashchange',render);const stopBadges=watchMenuHighlights(document.body);window.addEventListener('pagehide',()=>{dispose();observer.disconnect();stopBadges();},{once:true});
startCPAuthentication(async()=>{
 content.replaceChildren(el('p','Opening your company register…'));try{const query=new URL(location.href).searchParams.get('company'),r=await fetch('/api/companies/workspace'+(query?'?company='+encodeURIComponent(query):''),{cache:'no-store',credentials:'same-origin'}),data=await r.json();if(!r.ok)throw Error(data.message||'Company register unavailable.');companies=data.companies;selected=data.selected;ready=true;render();}catch(error){content.replaceChildren(el('p',error.message));}
});
