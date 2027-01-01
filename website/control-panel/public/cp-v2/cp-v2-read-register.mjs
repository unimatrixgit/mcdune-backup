import {createCPV2Page,element as el} from './cp-v2-page-template.mjs';

// Explicit projections keep rendering separate from each verified API contract.
// A page without a read adapter remains a placeholder and makes no request.
export function mountReadRegister(host,{title,description,artwork,tabs},{fetcher=fetch}={}){
 let active=true;
 const views=new Map();
 const components=tabs.map(spec=>{
  const content=el('section',undefined,'cp-v2-company-section');
  content.append(el('h4',spec.label),el('p',spec.description||'Read-only records.'));
  if(!spec.endpoint){
   const notice=el('p',spec.pending||'This feature is planned. Its data service and authorization must be connected before records or actions become available.','cp-v2-bank-status');notice.setAttribute('role','status');content.append(notice);
   if(spec.columns?.length){const table=el('table',undefined,'cp-v2-company-table');table.append(el('caption',spec.label+' · planned integration'));const head=el('thead'),row=el('tr');for(const label of spec.columns){const th=el('th',label);th.scope='col';row.append(th);}head.append(row);const body=el('tbody'),empty=el('tr'),cell=el('td','No live records · service integration pending');cell.colSpan=spec.columns.length;empty.append(cell);body.append(empty);table.append(head,body);const wrap=el('div',undefined,'cp-v2-company-table-wrap');wrap.tabIndex=0;wrap.setAttribute('role','region');wrap.setAttribute('aria-label',spec.label+' planned table');wrap.append(table);content.append(wrap);}
   if(spec.actions?.length){const actions=el('div',undefined,'cp-v2-company-actions');for(const label of spec.actions){const button=el('button',label);button.type='button';button.disabled=true;button.title='Unavailable until the authorised service is connected';actions.append(button);}content.append(actions);}
   return {...spec,content};
  }
  const status=el('p','Records have not been loaded.','cp-v2-bank-status');status.setAttribute('role','status');status.setAttribute('aria-live','polite');
  const search=el('input');search.type='search';search.placeholder='Search loaded records';search.setAttribute('aria-label','Search '+spec.label);search.disabled=true;
  const refresh=el('button','Refresh');refresh.type='button';
  const previous=el('button','Previous page'),next=el('button','Next page');for(const button of [previous,next]){button.type='button';button.hidden=!spec.paged;button.disabled=true;}
  const tools=el('div',undefined,'cp-v2-company-actions');tools.append(search,refresh,previous,next);
  const table=el('table',undefined,'cp-v2-company-table'),head=el('thead'),heading=el('tr'),body=el('tbody');table.append(el('caption',spec.label+' · read-only'));
  for(const label of spec.columns){const th=el('th',label);th.scope='col';heading.append(th);}head.append(heading);table.append(head,body);
  const wrap=el('div',undefined,'cp-v2-company-table-wrap');wrap.tabIndex=0;wrap.setAttribute('role','region');wrap.setAttribute('aria-label',spec.label+' table');wrap.append(table);content.append(tools,wrap,status);
  const state={spec,content,status,search,refresh,previous,next,body,page:1,rows:[],loaded:false,controller:null};views.set(spec.id,state);
  search.oninput=()=>render(state);refresh.onclick=()=>void load(state,state.page);previous.onclick=()=>void load(state,state.page-1);next.onclick=()=>void load(state,state.page+1);
  return {...spec,content};
 });
 function render(view){
  const query=view.search.value.trim().toLowerCase(),rows=view.rows.filter(row=>row.join(' ').toLowerCase().includes(query));view.body.replaceChildren();
  for(const values of rows){const row=el('tr');for(const value of values)row.append(el('td',value));view.body.append(row);}
  if(!rows.length){const row=el('tr'),cell=el('td',query?'No records match this search.':'No records were returned.');cell.colSpan=view.spec.columns.length;row.append(cell);view.body.append(row);}
  view.status.textContent=rows.length+' shown of '+view.rows.length+' loaded records'+(view.spec.paged?' · Page '+view.page:'')+' · Read-only';
 }
 async function load(view,page){
  view.controller?.abort();const controller=new AbortController();view.controller=controller;view.rows=[];view.body.replaceChildren();view.search.disabled=true;view.refresh.disabled=true;view.previous.disabled=true;view.next.disabled=true;view.content.setAttribute('aria-busy','true');view.status.textContent='Loading authorized records…';
  const timeout=setTimeout(()=>controller.abort(),15000);
  try{
   const endpoint=view.spec.endpoint+(view.spec.paged?'&page='+page:'');
   const response=await fetcher(endpoint,{method:'GET',credentials:'same-origin',cache:'no-store',headers:{Accept:'application/json'},signal:controller.signal});
   if(!active||controller!==view.controller)return;
   if([400,404,405].includes(response.status)){view.status.textContent='This module is awaiting API integration. Its Alpha layout is ready; records and actions remain unavailable.';return;}
   if(!response.ok)throw Error(response.status===401?'Sign in to view these records.':response.status===403?'Your account does not have permission to view these records.':response.status===409?'Your linked account changed or is not connected. Refresh after checking your account.':'This service is temporarily unavailable. Use Refresh to try again.');
   const data=await response.json();
   if(!active||controller!==view.controller)return;
   const rows=view.spec.project(data);
   if(!Array.isArray(rows)||rows.length>1000||rows.some(row=>!Array.isArray(row)||row.length!==view.spec.columns.length||row.some(value=>!['string','number','boolean'].includes(typeof value))))throw Error('The service returned an invalid response.');
   if(view.spec.paged&&(data.page!==page||typeof data.hasMore!=='boolean'))throw Error('The service returned invalid pagination.');
   view.rows=rows;view.page=page;view.loaded=true;render(view);view.search.disabled=false;view.previous.disabled=page===1;view.next.disabled=!data.hasMore;
  }catch(error){if(active&&controller===view.controller)view.status.textContent=controller.signal.aborted?'The request timed out. Use Refresh to try again.':error.message||'Records could not be loaded.';}
  finally{clearTimeout(timeout);if(active&&controller===view.controller){view.refresh.disabled=false;view.content.setAttribute('aria-busy','false');}}
 }
 const {root}=createCPV2Page({title,description,artwork,tabs:components,onActivate:id=>{const view=views.get(id);if(view&&!view.loaded&&!view.refresh.disabled)void load(view,view.page);}});
 host.replaceChildren(root);
 return()=>{active=false;for(const view of views.values())view.controller?.abort();root.remove();};
}
