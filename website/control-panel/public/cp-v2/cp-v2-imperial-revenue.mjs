import {createCPV2Page,element as el} from './cp-v2-page-template.mjs';
const decimal=/^(?:0|[1-9]\d{0,17})\.\d{2}$/,signed=/^-?(?:0|[1-9]\d{0,17})\.\d{2}$/;
export function projectRevenue(data){
 const bank=data?.bank;
 if(!bank||bank.currency!=='dunemarks'||!decimal.test(bank.balanceDunemarks)||typeof bank.balanceDunemarks!=='string'||typeof bank.accountNumber!=='string'||!bank.accountNumber||typeof data.canManage!=='boolean'||!Array.isArray(bank.ledger)||bank.ledger.length>1000)throw Error('The treasury returned an invalid response.');
 const ledger=bank.ledger.map(row=>{
  if(!row||typeof row.id!=='string'||typeof row.action!=='string'||typeof row.amountDunemarks!=='string'||!signed.test(row.amountDunemarks)||typeof row.balanceDunemarks!=='string'||!decimal.test(row.balanceDunemarks)||row.createdAt==null||!Number.isFinite(Number(row.createdAt)))throw Error('The treasury returned an invalid ledger record.');
  const zero=/^-?0\.00$/.test(row.amountDunemarks),kind=zero?'neutral':row.amountDunemarks.startsWith('-')?'outgoing':'incoming';
  const party=(name,account)=>[typeof name==='string'?name:'',typeof account==='string'?account:''].filter(Boolean).join(' · ')||'Not recorded';
  const date=new Date(Number(row.createdAt));if(!Number.isFinite(date.getTime()))throw Error('Invalid treasury date.');
  return {kind,time:Number(row.createdAt),cells:[date.toISOString().replace('T',' ').slice(0,19)+' UTC',typeof row.memo==='string'&&row.memo?row.memo:row.action,typeof row.actorName==='string'&&row.actorName?row.actorName:'Not recorded',party(row.fromName,row.fromAccount),party(row.toName,row.toAccount),row.amountDunemarks,row.balanceDunemarks]};
 });
 return {balance:bank.balanceDunemarks,accountNumber:bank.accountNumber,canManage:data.canManage,ledger};
}

export function mountImperialRevenue(host,{fetcher=fetch,clipboard=globalThis.navigator?.clipboard,singleHeading=false}={}){
 let active=true,state=null,controller;
 const summary=el('section',undefined,'cp-v2-company-section'),ledgerPanel=el('section',undefined,'cp-v2-company-section'),allocations=el('section',undefined,'cp-v2-bank-placeholder');
 const summaryStatus=el('p','Loading the authorized treasury…'),ledgerStatus=el('p','Loading the treasury ledger…');for(const status of [summaryStatus,ledgerStatus]){status.setAttribute('role','status');status.setAttribute('aria-live','polite');}
 const cards=el('div',undefined,'cp-v2-revenue-summary'),number=el('code'),copy=el('button','Copy account number');copy.type='button';copy.disabled=true;
 const refresh=el('button','Refresh treasury');refresh.type='button';const summaryTools=el('div',undefined,'cp-v2-company-actions');summaryTools.append(refresh,copy);
 summary.append(el('h4','Imperial Revenue'),el('p','Shared server treasury · Dunemarks'),cards,number,summaryTools,summaryStatus);
 const search=el('input');search.type='search';search.placeholder='Search reference, operator or account';search.setAttribute('aria-label','Search treasury statement');search.disabled=true;
 const direction=el('select');direction.setAttribute('aria-label','Filter treasury direction');for(const [value,label]of [['all','All entries'],['incoming','Incoming'],['outgoing','Outgoing'],['neutral','Neutral']]){const option=el('option',label);option.value=value;direction.append(option);}direction.disabled=true;
 const order=el('select');order.setAttribute('aria-label','Sort treasury statement');for(const [value,label]of [['newest','Newest first'],['oldest','Oldest first']]){const option=el('option',label);option.value=value;order.append(option);}order.disabled=true;
 const tools=el('div',undefined,'cp-v2-company-actions');tools.append(search,direction,order);
 const table=el('table',undefined,'cp-v2-company-table cp-v2-revenue-table'),head=el('thead'),heading=el('tr'),body=el('tbody');table.append(el('caption','Treasury statement · latest records supplied by the bank'));
 for(const label of ['Recorded at','Reference','Operator','From','To','Amount (DM)','Balance after (DM)']){const th=el('th',label);th.scope='col';heading.append(th);}head.append(heading);table.append(head,body);
 const wrap=el('div',undefined,'cp-v2-company-table-wrap');wrap.tabIndex=0;wrap.setAttribute('role','region');wrap.setAttribute('aria-label','Treasury statement table');wrap.append(table);ledgerPanel.append(el('h4','Collections and statement'),el('p','Search and filter the records returned by the existing treasury service. Older history is not inferred.'),tools,wrap,ledgerStatus);
 allocations.append(el('h4','Allocation controls'),el('p','Treasury allocation controls are planned and are not available yet.'),el('p','ALPHA · PLANNED','cp-v2-bank-status'));
 const {root}=createCPV2Page({shellHost:singleHeading?host:null,title:'Imperial Revenue',description:'Imperial Bureau · Shared treasury, account access and statement records.',artwork:'nav-exchange-v2.webp',tabs:[{id:'overview',label:'Revenue overview',content:summary},{id:'collections',label:'Collections',content:ledgerPanel},{id:'allocations',label:'Allocation controls',content:allocations}]});host.replaceChildren(root);
 function render(){
  if(!state)return;cards.replaceChildren();for(const [title,value]of [['Treasury balance',state.balance+' DM'],['Account access',state.canManage?'Management permission':'View only'],['Loaded ledger entries',String(state.ledger.length)]]){const card=el('article',undefined,'cp-v2-revenue-card');card.append(el('small',title),el('strong',value));cards.append(card);}number.textContent=state.accountNumber;
  const query=search.value.trim().toLowerCase(),rows=state.ledger.filter(row=>(direction.value==='all'||row.kind===direction.value)&&row.cells.join(' ').toLowerCase().includes(query)).sort((a,b)=>order.value==='oldest'?a.time-b.time:b.time-a.time);body.replaceChildren();
  for(const entry of rows){const row=el('tr');row.dataset.direction=entry.kind;for(const value of entry.cells)row.append(el('td',value));body.append(row);}if(!rows.length){const row=el('tr'),cell=el('td',state.ledger.length?'No entries match these filters.':'No treasury entries were returned.');cell.colSpan=7;row.append(cell);body.append(row);}ledgerStatus.textContent=rows.length+' shown of '+state.ledger.length+' returned entries · Read-only';
 }
 async function load(){
  controller?.abort();controller=new AbortController();const current=controller;state=null;cards.replaceChildren();number.textContent='';body.replaceChildren();refresh.disabled=true;copy.disabled=true;search.disabled=true;direction.disabled=true;order.disabled=true;root.setAttribute('aria-busy','true');summaryStatus.textContent='Loading the authorized treasury…';ledgerStatus.textContent='Loading the treasury ledger…';const timeout=setTimeout(()=>current.abort(),15000);
  try{const response=await fetcher('/api/bank/staff',{method:'GET',credentials:'same-origin',cache:'no-store',signal:current.signal,headers:{Accept:'application/json'}});if(!active||current!==controller)return;if(!response.ok)throw Error(response.status===401?'Sign in to view the treasury.':response.status===403?'Your account does not have staff treasury access.':[400,404,405].includes(response.status)?'The treasury module is awaiting API integration.':'The treasury is temporarily unavailable. Refresh to try again.');const data=await response.json();if(!active||current!==controller)return;state=projectRevenue(data);render();copy.disabled=false;search.disabled=false;direction.disabled=false;order.disabled=false;summaryStatus.textContent='Treasury data confirmed. Allocation actions remain unavailable until their API is integrated.';}
  catch(error){if(active&&current===controller){const message=current.signal.aborted?'The treasury request timed out. Refresh to try again.':error.message||'Treasury unavailable.';summaryStatus.textContent=message;ledgerStatus.textContent=message;}}
  finally{clearTimeout(timeout);if(active&&current===controller){refresh.disabled=false;root.setAttribute('aria-busy','false');}}
 }
 copy.onclick=async()=>{if(!state||copy.disabled)return;const current=controller,account=state.accountNumber;try{if(!clipboard?.writeText)throw Error();await clipboard.writeText(account);if(active&&current===controller)summaryStatus.textContent='Account number copied.';}catch{if(active&&current===controller)summaryStatus.textContent='Copy is unavailable. Select the account number to copy it.';}};
 refresh.onclick=()=>void load();search.oninput=render;direction.onchange=render;order.onchange=render;void load();return()=>{active=false;controller?.abort();root.remove();};
}
