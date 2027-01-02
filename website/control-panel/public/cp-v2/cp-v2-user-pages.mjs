import {createCPV2Page,element as el} from './cp-v2-page-template.mjs';
import {createUserAPI} from './cp-v2-user-api.mjs';
export function questRows(data,{query='',status='',page=1}={}){
 if(typeof data?.linked!=='boolean'||!Array.isArray(data.quests))throw Error('Quest records could not be confirmed.');
 const filtered=data.quests.filter(row=>(!status||row.status===status)&&[row.title,row.description,row.status].join(' ').toLowerCase().includes(query.trim().toLowerCase())).sort((a,b)=>Number(b.assignedAt||0)-Number(a.assignedAt||0));
 const pages=Math.max(1,Math.ceil(filtered.length/12)),current=Math.max(1,Math.min(pages,Number.isSafeInteger(page)?page:1));
 return {rows:filtered.slice((current-1)*12,current*12),pages,page:current,total:filtered.length};
}
export function mountUserPage(host,id,{fetcher=fetch,initialTab,listingId}={}){
 let active=true,dispose=()=>{};const controller=new AbortController(),api=createUserAPI(fetcher,controller.signal);
 host.replaceChildren(el('p','Opening your user workspace…','cp-v2-news-status'));
 async function mount(){
  if(id==='server-projects'){const {mountServerProjects}=await import('./cp-v2-server-projects.mjs');if(active)dispose=mountServerProjects(host,{fetcher});return;}
  if(id==='rihla'){const {mountRihla}=await import('./cp-v2-rihla.mjs');if(active)dispose=mountRihla(host,{fetcher});return;}
  if(['item-exchange','item-listings','item-post'].includes(id)){const {mountExchangeDesign}=await import('./cp-v2-exchange-design.mjs');if(active)dispose=mountExchangeDesign(host,{context:'user',view:id==='item-listings'?'mine':id==='item-post'?'post':'browse',fetcher});return;}

  if(id==='citizen-elections'){const {mountElectionDesign}=await import('./cp-v2-election-design.mjs');if(active)dispose=mountElectionDesign(host,{context:'citizen'});return;}
  const loaders={game:['./cp-v2-passport.mjs','mountPassport'],'site-profile':['./cp-v2-personal-records.mjs','mountPersonalRecords'],security:['./cp-v2-security.mjs','mountSecurity'],'rewards-codes':['./cp-v2-rewards.mjs','mountRewards']};
  if(loaders[id]){const [path,key]=loaders[id],module=await import(path);if(active)dispose=module[key](host,{fetcher,initialTab});return;}
  if(['personal-bank','transactions'].includes(id)){const {mountBankPage}=await import('./cp-v2-bank-pages.mjs');if(active)dispose=mountBankPage(host,id==='transactions'?'bank-statements':'personal-bank',{fetcher});return;}
  if(['tickets','clans','shared-inbox','kits-exchange'].includes(id)){const {mountNativeService}=await import('./cp-v2-native-services.mjs');if(active)dispose=mountNativeService(host,id,{fetcher,singleHeading:true,initialTab,listingId});return;}
  if(id==='planetary-inventory'){
   const {mountInventory}=await import('/inventory/inventory-view.mjs');if(!active)return;
   if(!document.querySelector('link[data-v2-inventory]')){const css=el('link');css.rel='stylesheet';css.href='/inventory/inventory.css';css.dataset.v2Inventory='true';document.head.append(css);}
   const inventory=el('div',undefined,'cp-v2-user-inventory');
   const {root}=createCPV2Page({shellHost:host,title:'My Inventory',description:'Your saved planetary equipment and exchange history, connected to the existing game inventory service.',artwork:'nav-account-v2.webp',tabs:[{id:'inventory-record',label:'Equipment & ledger',content:inventory}]});host.replaceChildren(root);
   const view=mountInventory(inventory,{request:api.request,visibleTabs:['inventory','history'],title:'Saved inventory'});dispose=()=>{view.clear();root.remove();};return;
  }
  if(['shop-settings','exchange-settings'].includes(id)){const {mountUserCommerce}=await import('./cp-v2-user-commerce.mjs');if(active)dispose=mountUserCommerce(host,id,{fetcher});return;}
  if(id==='quests'){const {mountProgressionDesign}=await import('./cp-v2-progression.mjs');if(active)dispose=mountProgressionDesign(host,{context:'personal'});return;}
  if(id==='discord-link'){
   const box=el('section',undefined,'cp-v2-personal-box'),{root}=createCPV2Page({shellHost:host,title:'Discord Link',description:'Your Discord community presence and account-linking availability.',artwork:'nav-discord-v2.webp',tabs:[{id:'discord-identity',label:'Discord identity',content:box}]});host.replaceChildren(root);
   box.append(el('h4','Community connection'),el('p','Loading your public Discord record…'));const data=await api.request('/api/account/profile');if(!active)return;box.replaceChildren(el('h4','Community connection'));
   const url=data.profile?.socials?.discord;let valid=false;try{const parsed=new URL(url);valid=parsed.protocol==='https:'&&!parsed.username&&!parsed.password&&['discord.com','discord.gg'].some(domain=>parsed.hostname===domain||parsed.hostname.endsWith('.'+domain));}catch{}
   if(valid){const link=el('a','Open your saved Discord link ↗');link.href=url;link.target='_blank';link.rel='noopener noreferrer';box.append(link);}else box.append(el('p','No Discord social link is saved.'));
   const edit=el('a','Edit social links');edit.href='#realm/site-profile';const unavailable=el('button','Verified account linking · not available');unavailable.type='button';unavailable.disabled=true;box.append(edit,el('p','Your saved social link is not a verified Discord account connection. The current API does not provide an account-linking service.'),unavailable);dispose=()=>root.remove();return;
  }
  throw Error('This user workspace has not been connected.');
 }
 function mountQuests(){
  let data=null,page=1,loading=false;
  const box=el('section'),status=el('p','Opening your quest record…'),tools=el('div',undefined,'cp-v2-company-actions'),search=el('input'),filter=el('select'),refresh=el('button','Refresh quests'),cards=el('div',undefined,'cp-v2-user-quests'),nav=el('nav',undefined,'cp-v2-company-actions');status.setAttribute('role','status');nav.setAttribute('aria-label','Quest history pages');search.type='search';search.placeholder='Search your quests';search.setAttribute('aria-label','Search your quests');filter.setAttribute('aria-label','Quest status');refresh.type='button';tools.append(search,filter,refresh);box.append(status,tools,cards,nav);
  const {root}=createCPV2Page({shellHost:host,title:'Contracts & Quests',description:'Your current assignments and retained quest history from the game engine.',artwork:'nav-manual-v2.webp',tabs:[{id:'quest-record',label:'Quest journal',content:box}]});host.replaceChildren(root);
  const date=value=>value?new Date(Number(value)).toLocaleString():'—';
  function render(){cards.replaceChildren();nav.replaceChildren();if(!data.linked){const link=el('a','Open Citizen Passport to link Minecraft');link.href='#realm/game';cards.append(el('p','Link your Minecraft identity to see your quests.'),link);return;}
   const result=questRows(data,{query:search.value,status:filter.value,page});page=result.page;for(const row of result.rows){const card=el('article');card.dataset.status=row.status;card.append(el('h4',row.title),el('p',row.description),el('strong',row.status),el('p','Assigned '+date(row.assignedAt)+' · Deadline '+date(row.deadlineAt)));if(row.completedAt)card.append(el('small','Completed '+date(row.completedAt)));cards.append(card);}if(!result.total)cards.append(el('p','No quests match this view. Assigned adventures will appear here.'));
   const previous=el('button','← Previous'),next=el('button','Next →');previous.type=next.type='button';previous.disabled=page<=1;next.disabled=page>=result.pages;previous.onclick=()=>{page--;render();};next.onclick=()=>{page++;render();};nav.append(previous,el('span','Page '+page+' of '+result.pages),next);
  }
  async function load(){if(loading)return;loading=true;refresh.disabled=true;try{const result=await api.request('/api/quests');if(!active)return;if(result.linked===false&&!result.quests)result.quests=[];questRows(result);data=result;const chosen=filter.value;filter.replaceChildren();for(const value of ['',...new Set(data.quests.map(row=>row.status))]){const option=el('option',value||'All statuses');option.value=value;filter.append(option);}filter.value=[...filter.children].some(row=>row.value===chosen)?chosen:'';render();status.textContent='Quest state confirmed by the game engine.';}catch(error){if(active){status.textContent=error.message;cards.replaceChildren();nav.replaceChildren();}}finally{loading=false;if(active)refresh.disabled=false;}}
  search.oninput=filter.onchange=()=>{page=1;if(data)render();};refresh.onclick=()=>void load();void load();dispose=()=>root.remove();
 }
 void mount().catch(error=>{if(active)host.replaceChildren(el('p',error.message,'cp-v2-news-status'));});
 return()=>{active=false;controller.abort();dispose();};
}
