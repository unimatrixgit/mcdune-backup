import {mountHosting} from './cp-v2-hosting.mjs';
import {mountItemRegister} from './cp-v2-item-register.mjs';
import {mountServerProjects} from './cp-v2-server-projects.mjs';
import {mountKitDirectorate} from './cp-v2-kit-directorate.mjs';
import {mountCampaigns} from './cp-v2-campaigns.mjs';
import {mountExchangeAuthority} from './cp-v2-exchange-authority.mjs';
import {NATIVE_SERVICES,mountNativeService} from './cp-v2-native-services.mjs';
import {mountModeration} from './cp-v2-moderation.mjs';
import {mountNewsroom} from './cp-v2-newsroom.mjs';
import {SERVICE_PAGES,mountBureauServicePage} from './cp-v2-service-pages.mjs';
import {createCPV2Page,element as el} from './cp-v2-page-template.mjs';
import {mountReadRegister} from './cp-v2-read-register.mjs';
import {BUREAU_READS} from './cp-v2-bureau-data.mjs';
import {mountCompanyActions} from './cp-v2-company-actions.mjs';
import {mountPostbankAdmin} from './cp-v2-postbank-admin.mjs';
// Imperial Bureau pages not yet backed by verified V2 APIs. Never expose fake writes.
const PAGES={"company-management":{"title":"Company Directorate","tabs":["Enterprise registry","Corporate governance","Company permissions"]},"company-management-v2":{"title":"Corporate Administration","tabs":["Company administration","Officer assignments","Corporate settings"]},"company-audit":{"title":"Corporate Audit","tabs":["Audit register","Corporate changes","Compliance reports"]},"staff-bank":{"title":"Imperial Revenue","tabs":["Revenue overview","Collections","Allocation controls"]},"server-kits":{"title":"Kit Directorate","tabs":["Kit catalogue","Kit administration","In-game delivery"]},"kit-publishing":{"title":"Kit Publications","tabs":["Publication queue","Published kits","Version history"]},"kit-claims":{"title":"Claim Registry","tabs":["Claim requests","Claim history","Delivery reconciliation"]},"exchange-admin":{"title":"Exchange Authority","tabs":["Exchange operations","Listing moderation","Trade oversight"]},"shop-admin":{"title":"Merchant Directorate","tabs":["Merchant directory","Shop approvals","Sales administration"]},"items":{"title":"Item Registry","tabs":["Item catalogue","Item definitions","Publishing queue"]},"website-posts":{"title":"Imperial Newsroom","tabs":["Newsroom drafts","Publication schedule","Published announcements"]},"staff-tickets":{"title":"Petition Office","tabs":["Incoming petitions","Assigned cases","Resolution history"]},"bans":{"title":"Tribunal","tabs":["Tribunal cases","Sanctions register","Appeal reviews"]},"ban-evidence":{"title":"Evidence Registry","tabs":["Evidence register","Case attachments","Chain of custody"]},"forum-admin":{"title":"Forum Wardens","tabs":["Forum reports","Moderation queue","Community rules"]},"quests-admin":{"title":"Campaign Directorate","tabs":["Campaign catalogue","Quest publishing","Participation reports"]},"community-goals":{"title":"Community Treasury","tabs":["Treasury goals","Contribution records","Funding oversight"]},"support-management":{"title":"Petition Administration","tabs":["Support queue","Staff assignments","Service reports"]},"server-operations":{"title":"Network Command","tabs":["Network overview","Server operations","Incident register"]},"hosting-control":{"title":"Hosting Command","tabs":["Infrastructure status","Hosting controls","Change approvals"]},"dev-approvals":{"title":"Development Approvals","tabs":["Approval queue","Change proposals","Decision history"]}};
const artFor=id=>/kit|item|dev/.test(id)?'nav-manual-v2.webp':/bank|exchange|shop|revenue|treasury/.test(id)?'nav-exchange-v2.webp':'nav-staff-v2.webp';
export function mountCompanyDirectorate(host,{fetcher=fetch}={}){
 let active=true,page=1,companies=[],access=null,hasMore=false,controller;
 const views=[];
 const tabs=[
  ['registry','Enterprise registry','Review registered companies, their ownership and current standing.','nav-clan-v2.webp'],
  ['governance','Corporate governance','Review the registered founder and CEO. Other officer assignments are not available.','nav-staff-v2.webp'],
  ['permissions','Company permissions','Review your verified registry access. Company-specific role grants are not yet available.','nav-account-v2.webp']
 ].map(([id,label,description,artwork])=>{
  const content=el('section',undefined,'cp-v2-company-section');
  const image=el('img');image.src='https://www.dunerealms.com/assets/'+artwork;image.alt='';image.width=82;image.height=82;
  const heading=el('h4',label),intro=el('p',description);
  const notice=el('p','Loading authorized company records…','cp-v2-bank-status');
  notice.setAttribute('role','status');notice.setAttribute('aria-live','polite');
  const actions=el('div',undefined,'cp-v2-company-actions');
  const search=el('input');search.type='search';search.placeholder='Search this page';search.setAttribute('aria-label','Search '+label.toLowerCase());search.disabled=true;
  const reload=el('button','Refresh');reload.type='button';reload.onclick=()=>void load(page);
  const previous=el('button','Previous page');previous.type='button';previous.disabled=true;previous.onclick=()=>void load(page-1);
  const next=el('button','Next page');next.type='button';next.disabled=true;next.onclick=()=>void load(page+1);
  const table=el('table',undefined,'cp-v2-company-table');
  const head=el('thead'),row=el('tr');
  table.append(el('caption',label+' · read-only'));
  for(const title of id==='registry'?['Company','Founder','Standing']:id==='governance'?['Company','Founder','CEO']:['Scope','Permission','Access']){
   const th=el('th',title);th.scope='col';row.append(th);
  }
  head.append(row);const body=el('tbody'),empty=el('tr'),cell=el('td','No verified records loaded.');cell.colSpan=3;empty.append(cell);body.append(empty);table.append(head,body);
  const wrap=el('div',undefined,'cp-v2-company-table-wrap');wrap.tabIndex=0;wrap.setAttribute('role','region');wrap.setAttribute('aria-label',label+' table');wrap.append(table);
  actions.append(search,reload,previous,next);content.append(image,heading,intro,actions,wrap,notice);
  views.push({id,search,reload,previous,next,body,notice,content});search.oninput=render;
  return{id,label,artwork,content};
 });
 const {root}=createCPV2Page({title:'Company Directorate',description:'Imperial Bureau · Enterprise registry, governance and company authority.',artwork:'nav-clan-v2.webp',tabs});
 host.replaceChildren(root);
 const companyActions=mountCompanyActions({registry:views[0].content,governance:views[1].content},{fetcher,onSaved:()=>load(page),onDenied:()=>load(page)});
 function rowsFor(id){
  if(id==='permissions')return access?[[ 'Current account · company management',access.node,access.allowed?'Authorized':'Denied']]:[];
  return companies.map(c=>id==='registry'?[c.name+' ('+c.slug+')',c.founder||'Unavailable',c.status]:[c.name,c.founder||'Unavailable',c.ceo||'Not appointed']);
 }
 function render(){for(const view of views){
  const rows=rowsFor(view.id),query=view.search.value.trim().toLowerCase(),matches=rows.filter(row=>row.join(' ').toLowerCase().includes(query));
  view.body.replaceChildren();
  for(const values of matches){const row=el('tr');for(const value of values)row.append(el('td',value));view.body.append(row);}
  if(!matches.length){const row=el('tr'),cell=el('td',query?'No records match this search.':'No company records on this page.');cell.colSpan=3;row.append(cell);view.body.append(row);}
  view.notice.textContent=view.id==='permissions'?'Your verified account permission allows company registration and CEO appointment. Company-specific role grants are a separate planned feature.':matches.length+' shown of '+rows.length+' records on page '+page;
 }}
 async function load(target){
  controller?.abort();controller=new AbortController();const current=controller;
  companies=[];access=null;hasMore=false;
  companyActions.setAccess(false);
  for(const view of views){view.content.setAttribute('aria-busy','true');view.search.disabled=true;view.reload.disabled=true;view.previous.disabled=true;view.next.disabled=true;view.body.replaceChildren();view.notice.textContent='Loading authorized company records…';}
  try{
   const response=await fetcher('/api/companies/manage?view=registry&page='+target,{method:'GET',credentials:'same-origin',cache:'no-store',signal:current.signal,headers:{Accept:'application/json'}});
   if(!active||current!==controller)return;
   if([400,404,405].includes(response.status)){
    const sessionResponse=await fetcher('/api/auth/session',{method:'GET',credentials:'same-origin',cache:'no-store',signal:current.signal});
    const session=await sessionResponse.json();if(!active||current!==controller)return;
    if(!sessionResponse.ok||session.authenticated!==true)throw Error('Sign in to view company management.');
    if(!Array.isArray(session.user?.permissions)||!session.user.permissions.includes('web.accounts.assign'))throw Error('Company management permission is required.');
    access={node:'web.accounts.assign',allowed:true};render();companyActions.updateCompanies([]);companyActions.setAccess(true);companyActions.refreshConfirmed();
    for(const view of views.filter(v=>v.id!=='permissions')){view.body.replaceChildren();const row=el('tr'),cell=el('td','Company listing awaits API integration.');cell.colSpan=3;row.append(cell);view.body.append(row);view.notice.textContent='Registry listing is planned. Existing registration and CEO appointment controls are available below.';}
    return;
   }
   if(!response.ok)throw Error(response.status===401?'Sign in to view the company registry.':response.status===403?'Company management permission is required.':response.status===400?'This preview needs the updated registry API.':response.status===503?'Company registry is temporarily unavailable.':'Company records could not be loaded.');
   const data=await response.json();
   if(!Array.isArray(data.companies)||!data.companies.every(c=>c&&['name','slug','status'].every(k=>typeof c[k]==='string')&&['founder','ceo'].every(k=>c[k]==null||typeof c[k]==='string'))||data.page!==target||typeof data.hasMore!=='boolean'||data.access?.node!=='web.accounts.assign'||data.access.allowed!==true)throw Error('Company registry returned an invalid response.');
   if(!active||current!==controller)return;
   companies=data.companies;page=target;hasMore=data.hasMore;access=data.access;render();
   companyActions.updateCompanies(companies);companyActions.setAccess(true);companyActions.refreshConfirmed();
   for(const view of views){view.search.disabled=false;view.previous.disabled=page===1;view.next.disabled=!hasMore;}
  }catch(error){if(active&&current===controller&&!current.signal.aborted)for(const view of views)view.notice.textContent=error.message==='Failed to fetch'?'Network unavailable. Use Refresh to try again.':error.message||'Company registry unavailable. Use Refresh to try again.';}
  finally{if(active&&current===controller)for(const view of views){view.reload.disabled=false;view.content.setAttribute('aria-busy','false');}}
 }
 void load(1);return()=>{active=false;controller?.abort();companyActions.dispose();root.remove();};
}
export function mountBureauPlaceholder(host,id){
 if(id==='hosting-control')return mountHosting(host);
 if(id==='items')return mountItemRegister(host);
 if(id==='community-goals')return mountServerProjects(host);
 if(['server-kits','kit-publishing'].includes(id))return mountKitDirectorate(host,id);
 if(id==='quests-admin')return mountCampaigns(host);
 if(id==='exchange-admin')return mountExchangeAuthority(host);
 if(NATIVE_SERVICES[id])return mountNativeService(host,id);
 if(['bans','ban-evidence'].includes(id))return mountModeration(host,id);
 if(id==='website-posts')return mountNewsroom(host);
 if(SERVICE_PAGES[id])return mountBureauServicePage(host,id);
 if(id==='company-management')return mountCompanyDirectorate(host);
 if(id==='staff-bank')return mountPostbankAdmin(host,'staff-bank');
 if(BUREAU_READS[id]){const spec=PAGES[id];return mountReadRegister(host,{title:spec.title,description:'Imperial Bureau · '+spec.title+' · Read-only preview',artwork:artFor(id),tabs:spec.tabs.map((label,index)=>({id:'area-'+(index+1),label,...BUREAU_READS[id][index]}))});}
const spec=PAGES[id];if(!spec)throw Error('Unknown Bureau page');const artwork=artFor(id);const tabs=spec.tabs.map((label,index)=>{const content=el('section',undefined,'cp-v2-bank-placeholder');const image=el('img');image.src='https://www.dunerealms.com/assets/'+artwork;image.alt='';image.width=82;image.height=82;content.append(image,el('h4',label),el('p',label+' will be connected to its verified authorization and data service during V2 integration.'),el('p','V2 · PLANNED — no live data or administrative changes are available here.','cp-v2-bank-status'));return{id:'area-'+(index+1),label,artwork,content}});const {root}=createCPV2Page({title:spec.title,description:'Imperial Bureau · '+spec.title+' workspace.',artwork,tabs});host.replaceChildren(root);return()=>root.remove()}
