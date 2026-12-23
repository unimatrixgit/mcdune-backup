// CP V2 / Staff / Citizens Registry. No side effects until explicitly mounted.
// Uses existing authenticated same-origin APIs; no mock data is treated as live.
const API='/api/admin/register-user';
async function requestJSON(path,options={}){
 const response=await fetch(path,{credentials:'same-origin',cache:'no-store',...options});
 const data=await response.json().catch(()=>({}));
 if(!response.ok)throw Object.assign(new Error(data.message||'Request failed'),{status:response.status});
 return data;
}
function node(tag,text,cls){const e=document.createElement(tag);if(text!==undefined)e.textContent=text;if(cls)e.className=cls;return e}
// One hierarchy-aware chooser shared by Register and Edit. Only real access ranks are selectable.
const STAFF_RANK_KEYS=new Set(['staff','corestaff','owners','official_account','web_net_admin','web_net_owner','web_network','network_admin']);
const MANUAL_SEAL_CATALOG=[['alpha-tester','Alpha Tester'],['beta-tester','Beta Tester'],['launch-contributor','Launch Contributor'],['dedicated-tester','Dedicated Tester'],['season-tavren-ii','Season Tavren II'],['builder-award','Builder Award'],['dunegit-owner','DuneGit Owner']];
function renderRankBoxes(fieldset,available,{mode='multiple',selected=[]}={}){
 fieldset.querySelectorAll('.citizen-rank-groups').forEach(x=>x.remove());
 fieldset.querySelectorAll('label').forEach(x=>x.remove());
 const groups=node('div',undefined,'citizen-rank-groups');groups.setAttribute('aria-label','Three rank categories');const selectedSet=new Set(selected);
 const access=available.filter(rank=>rank.kind===undefined||rank.kind==='access');
 const sections=[['User ranks',access.filter(r=>!STAFF_RANK_KEYS.has(r.key)&&Number(r.level??0)<50)],['Staff ranks',access.filter(r=>STAFF_RANK_KEYS.has(r.key)||Number(r.level??0)>=50)]];
 for(const [heading,items] of sections){const section=node('section',undefined,'citizen-rank-section');section.append(node('h4',heading));const choices=node('div',undefined,'citizen-rank-list');
  for(const rank of [...items].sort((a,b)=>Number(b.level??0)-Number(a.level??0)||String(a.label).localeCompare(String(b.label)))){
   const label=node('label',undefined,'citizen-rank-box');const input=node('input');input.type=mode==='single'?'radio':'checkbox';input.name=mode==='single'?'primaryRank':'rank';input.value=rank.key;input.checked=selectedSet.has(rank.key);const title=node('span',rank.label||rank.key);const level=node('small',Number.isFinite(Number(rank.level))?'Level '+rank.level:'');label.append(input,title,level);choices.append(label)
  }
  if(!items.length)choices.append(node('p','No ranks available in this category.','citizen-scope'));
  section.append(choices);groups.append(section)
 }
 const game=node('section',undefined,'citizen-rank-section citizen-rank-game');game.append(node('h4','In-game ranks'),node('p','Minecraft permissions and house affiliation are managed separately. A verified in-game rank assignment API is not connected to this form.','citizen-scope'));groups.append(game);fieldset.append(groups)
}
export function mountCitizensRegistry(host,{onCreated=()=>{},initialTab="directory"}={}){
 if(!host)throw new Error('Citizens Registry requires a host element');
 const root=node('section',undefined,'cp-v2-citizens');
 const status=node('p','Connect to load authorized citizen records.','citizen-status');status.setAttribute('role','status');
 const search=node('input');search.type='search';search.placeholder='Filter citizens';search.setAttribute('aria-label','Filter citizens');
 const tableScroll=node('div',undefined,'citizen-table-scroll');tableScroll.setAttribute('role','region');tableScroll.setAttribute('aria-label','Citizen directory table — scroll horizontally for more columns');tableScroll.tabIndex=0;const table=node('table');table.className='citizen-data-table';tableScroll.append(table);const head=node('thead');const hr=node('tr');
 for(const [text,key] of [['Select',null],['Account','username'],['Email','email'],['Minecraft','minecraftName'],['Rank','rankLevel'],['Status','accountStatus'],['Joined','createdAt'],['Action',null]]){
 const th=node('th');if(key){const b=node('button',text+' ↕');b.type='button';b.className='citizen-sort';b.onclick=()=>{sortDirection=sortField===key?-sortDirection:1;sortField=key;show()};th.append(b)}else th.textContent=text;hr.append(th)
 }
 head.append(hr);const body=node('tbody');table.append(head,body);
 const previous=node('button','Previous');previous.type='button';
 const next=node('button','Next');next.type='button';
 const reload=node('button','Refresh');reload.type='button';
 const pager=node('span','Page 1');
 const listTools=node('div',undefined,'citizen-list-tools');listTools.append(search,reload,previous,pager,next);
 const searchScope=node('p','Search and sorting apply to this page of 25 records; use Next and Previous for other pages.','citizen-scope');
 const filters=node('div',undefined,'citizen-directory-filters');const rankFilter=node('select');rankFilter.setAttribute('aria-label','Filter rank');const statusFilter=node('select');statusFilter.setAttribute('aria-label','Filter account status');const linkedFilter=node('select');linkedFilter.setAttribute('aria-label','Filter Minecraft link');for(const [select,options] of [[statusFilter,[['','All statuses'],['active','Active'],['banned','Banned'],['deleted','Deleted']]],[linkedFilter,[['','All identities'],['yes','Minecraft linked'],['no','Not linked']]]])for(const [value,label] of options){const o=node('option',label);o.value=value;select.append(o)}filters.append(rankFilter,statusFilter,linkedFilter);
 const detail=node('section',undefined,'citizen-detail');detail.setAttribute('aria-label','Selected citizen');detail.append(node('h3','Citizen details'));const detailBody=node('div','Select a citizen to inspect the available account fields.');detail.append(detailBody);const manageShortcut=node('button','Manage this citizen');manageShortcut.type='button';manageShortcut.disabled=true;manageShortcut.onclick=()=>activateTab('manage');detail.append(manageShortcut);
 const future=node('div',undefined,'citizen-future');for(const [title,description] of [['Linked Minecraft identity','Not available: awaiting a verified account-link read API.'],['Account audit trail','Not available: awaiting an owner-authorized audit read API.'],['Rank editing','Not available: awaiting an authorized write API with auditing.']]){const item=node('section',undefined,'citizen-future-card');item.append(node('strong',title),node('p',description));future.append(item)}
 const registration=node('form');registration.autocomplete='off';
 const username=node('input');username.name='username';username.required=true;username.pattern='[A-Za-z0-9_]{3,32}';username.maxLength=32;
 const email=node('input');email.name='email';email.required=true;email.maxLength=254;
 const age=node('select');age.name='ageBand';age.required=true;
 for(const [value,label] of [['','Select declared age'],['15plus','15 or older'],['under15','Under 15']]){const option=node('option',label);option.value=value;age.append(option)}
 const ranks=node('fieldset');ranks.append(node('legend','Website ranks'));
 const submit=node('button','Register citizen');submit.type='submit';submit.disabled=true;
 const credentials=node('textarea');credentials.readOnly=true;credentials.hidden=true;credentials.rows=7;credentials.setAttribute('aria-label','One-time account credentials');
 const copyCredentials=node('button','Copy one-time credentials');copyCredentials.type='button';copyCredentials.hidden=true;copyCredentials.onclick=async()=>{try{await navigator.clipboard.writeText(credentials.value);formStatus.textContent='Credentials copied. Keep them secure.'}catch{credentials.focus();credentials.select();formStatus.textContent='Copy unavailable. Select and copy credentials manually.'}};
 const formStatus=node('p','Account registration requires owner authorization.');formStatus.setAttribute('role','status');
 for(const [label,input] of [['Username',username],['Email or no_reply',email],['Declared age',age]]){const field=node('label',label);field.append(input);registration.append(field)}
 registration.append(ranks,submit,formStatus,credentials,copyCredentials);
 function moduleCard(title,artwork,description,contents){
 const card=node('section',undefined,'citizen-module-card');const header=node('header',undefined,'citizen-module-heading');
 const img=node('img');img.src='https://www.dunerealms.com/assets/'+artwork;img.alt='';img.width=50;img.height=50;
 const heading=node('div');heading.append(node('h3',title),node('p',description));header.append(img,heading);card.append(header);
 const content=node('div',undefined,'citizen-module-content');content.append(...contents);card.append(content);return card;
 }
 const bulk=node('div',undefined,'citizen-bulk-actions');const selectedCount=node('span','0 selected','citizen-selection-count');const bulkDeactivate=node('button','Deactivate selected');const bulkBan=node('button','Ban selected');const bulkDelete=node('button','Delete selected');for(const b of [bulkDeactivate,bulkBan,bulkDelete]){b.type='button';b.disabled=true;b.title='Unavailable until an audited owner-authorized account lifecycle API is implemented'}bulk.append(selectedCount,bulkDeactivate,bulkBan,bulkDelete);const bulkHint=node('p','Deactivate, ban and delete are reserved for a protected audited API. These buttons cannot change accounts yet.','citizen-scope');const directory=moduleCard('Citizen Directory','nav-account-v2.webp','Search, select and edit registered citizens.',[status,listTools,filters,searchScope,tableScroll,bulk,bulkHint]);
 const profile=moduleCard('Citizen Profile','nav-staff-v2.webp','Selected account details from the authorized directory.',[detail]);
 const integration=moduleCard('Account Integrations','nav-manual-v2.webp','Reserved, clearly labeled components for upcoming verified APIs.',[future]);
 const manage=moduleCard('Manage Citizen','nav-staff-v2.webp','Select a citizen above to manage rank assignments, seals and sessions. Changes are audited by existing V1 APIs.',[]);
 const manageBody=manage.querySelector('.citizen-module-content');
 const target=node('p','Select Edit in the Directory to manage a citizen.','citizen-target');
 const rankRow=node('div',undefined,'citizen-rank-editor');const rankBoxes=node('fieldset',undefined,'citizen-rank-choices');rankBoxes.append(node('legend','Choose primary rank — grouped by hierarchy')); const rankSave=node('button','Save rank');rankSave.type='button';rankSave.disabled=true;rankRow.append(rankBoxes,rankSave);
 const sealRow=node('section',undefined,'citizen-seal-editor');const sealCatalog=node('fieldset',undefined,'citizen-seal-catalog');sealCatalog.append(node('legend','Manual recognition seals'));const sealChoices=node('div',undefined,'citizen-seal-choices');for(const [key,label] of MANUAL_SEAL_CATALOG){const item=node('label',undefined,'citizen-seal-card');const input=node('input');input.type='radio';input.name='manualSeal';input.value=key;item.append(input,node('span',label));sealChoices.append(item)}sealCatalog.append(sealChoices);const sealReason=node('textarea');sealReason.rows=2;sealReason.placeholder='Reason for award (required, 3–500 characters)';sealReason.setAttribute('aria-label','Reason for seal award');const grant=node('button','Grant selected seal');grant.type='button';grant.disabled=true;const revoke=node('button','Revoke seal');revoke.type='button';revoke.disabled=true;revoke.title='Requires a verified entitlement ID from the redesigned seal ledger; not available in this editor yet';sealRow.append(sealCatalog,sealReason,grant,revoke,node('p','Only approved staff-awarded seals can be granted here. Purchased seals and automatic honours cannot be assigned manually. Revocation requires an entitlement ID and remains disabled until the ledger is connected.','citizen-scope'));
 const sessions=node('button','Revoke account sessions');sessions.type='button';sessions.disabled=true;
 const managementStatus=node('p','Only authorized operations will be enabled.','citizen-management-status');managementStatus.setAttribute('role','status');
 manageBody.append(target,node('h3','Ranks & hierarchy'),rankRow,node('h3','Seals & honours'),sealRow,node('h3','Security'),sessions,managementStatus);
 let selected=null,availableRanks=[];
 async function post(path,body){return requestJSON(path,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)})}
 function setSelected(a){selected=a;manageShortcut.disabled=false;target.textContent='Managing '+a.username+' · '+a.primaryRank;rankSave.disabled=!availableRanks.length;grant.disabled=false;revoke.disabled=true;sessions.disabled=false;renderRankBoxes(rankBoxes,availableRanks,{mode:'single',selected:[a.primaryRank]});managementStatus.textContent='Changes require confirmation and server authorization.'}
 async function loadManageRanks(){try{const data=await requestJSON('/api/ranks');availableRanks=(data.ranks||[]).filter(r=>r.kind==='access');renderRankBoxes(rankBoxes,availableRanks,{mode:'single',selected:[selected?.primaryRank]});if(selected){rankSave.disabled=false}}catch{rankSave.disabled=true;managementStatus.textContent='Rank editing unavailable for this account; requires cp.ranks.manage and cp.accounts.assign.'}}
 rankSave.onclick=async()=>{const choice=rankBoxes.querySelector('input:checked')?.value;if(!selected||!choice||!confirm('Change '+selected.username+' primary rank to '+choice+'?'))return;rankSave.disabled=true;try{await post('/api/ranks/assign',{userId:selected.id,rank:choice});managementStatus.textContent='Rank updated. Existing sessions were invalidated by the server.';await load()}catch(e){managementStatus.textContent=e.message}finally{rankSave.disabled=false}};
 async function sealAction(){if(!selected)return;const seal=sealCatalog.querySelector('input:checked')?.value,reason=sealReason.value.trim();if(!seal||reason.length<3||reason.length>500){managementStatus.textContent='Select a recognition seal and provide a reason of 3–500 characters.';return}if(!confirm('Grant '+seal+' to '+selected.username+'?'))return;grant.disabled=true;try{const result=await post('/api/seals/manual',{action:'grant',targetId:selected.id,seal,reason});managementStatus.textContent=result.created===false?'This seal is already awarded.':'Recognition seal granted and audited.'}catch(e){managementStatus.textContent=e.message}finally{grant.disabled=false}}
 grant.onclick=()=>sealAction();
 sessions.onclick=async()=>{if(!selected||!confirm('Revoke all sessions for '+selected.username+'?'))return;sessions.disabled=true;try{await post('/api/admin/revoke-sessions',{userId:selected.id});managementStatus.textContent='Sessions revoked.'}catch(e){managementStatus.textContent=e.message}finally{sessions.disabled=false}};
 void loadManageRanks();
 const enrollment=moduleCard('Register Citizen','nav-clan-v2.webp','Create a new website account with verified ranks and first-login safeguards.',[registration]);
 const tabs=node('nav',undefined,'citizen-top-tabs');tabs.setAttribute('aria-label','Citizen management sections');
 const panels=[['directory','Directory',directory,'nav-account-v2.webp'],['profile','Profile',profile,'nav-staff-v2.webp'],['manage','Manage Account',manage,'nav-staff-v2.webp'],['integrations','Integrations',integration,'nav-manual-v2.webp'],['enroll','Register',enrollment,'nav-clan-v2.webp']];
 const tabButtons=new Map();
 function activateTab(id){for(const [key,label,panel] of panels){const active=key===id;panel.hidden=!active;const b=tabButtons.get(key);b.setAttribute('aria-selected',String(active));b.tabIndex=active?0:-1}const current=tabButtons.get(id);if(current)current.focus({preventScroll:true})}
 for(const [key,label,panel,artwork] of panels){const b=node('button');b.type='button';b.className='citizen-art-tab';const icon=node('img');icon.src='https://www.dunerealms.com/assets/'+artwork;icon.alt='';icon.width=34;icon.height=34;icon.loading='lazy';b.append(icon,node('span',label));b.setAttribute('role','tab');b.setAttribute('aria-controls','citizen-panel-'+key);b.id='citizen-tab-'+key;b.onclick=()=>activateTab(key);b.onkeydown=e=>{if(e.key!=='ArrowLeft'&&e.key!=='ArrowRight')return;e.preventDefault();const i=panels.findIndex(x=>x[0]===key);activateTab(panels[(i+(e.key==='ArrowRight'?1:panels.length-1))%panels.length][0])};tabs.append(b);tabButtons.set(key,b)}
 for(const [key,label,panel] of panels){panel.id='citizen-panel-'+key;panel.setAttribute('role','tabpanel');panel.setAttribute('aria-labelledby','citizen-tab-'+key)}
 root.append(tabs,...panels.map(x=>x[2]));activateTab(panels.some(p=>p[0]===initialTab)?initialTab:'directory');
 host.replaceChildren(root);
 let page=1,rows=[],hasMore=false,disposed=false,controller=null,rankReady=false,submitting=false,sortField='rankLevel',sortDirection=-1;const checkedIds=new Set();function updateSelection(){selectedCount.textContent=checkedIds.size+' selected'}
 function selectCitizen(a){setSelected(a);activateTab('profile');detailBody.replaceChildren();for(const [label,value] of [['Username',a.username],['Email',a.email||'—'],['Minecraft',a.minecraftName||'Not linked'],['Status',a.accountStatus||'—'],['Primary rank',a.rankLabel||a.primaryRank],['Account ID',a.id],['Created',a.createdAt?new Date(a.createdAt).toLocaleString():'—']]){const row=node('div',undefined,'citizen-detail-row');row.append(node('span',label),node('strong',String(value??'—')));detailBody.append(row)}}
 function show(){body.replaceChildren();const q=search.value.trim().toLowerCase();
 const filtered=rows.filter(a=>[a.username,a.email,a.minecraftName,a.primaryRank,a.rankLabel,a.accountStatus].some(v=>String(v||'').toLowerCase().includes(q)))
 .filter(a=>!rankFilter.value||a.primaryRank===rankFilter.value)
 .filter(a=>!statusFilter.value||a.accountStatus===statusFilter.value)
 .filter(a=>!linkedFilter.value||(linkedFilter.value==='yes')===Boolean(a.minecraftLinked));
 filtered.sort((a,b)=>sortDirection*(sortField==='rankLevel'?(Number(a.rankLevel??0)-Number(b.rankLevel??0)):String(a[sortField]??'').localeCompare(String(b[sortField]??''))));
 for(const a of filtered){
 const tr=node('tr');const selectCell=node('td');const checkbox=node('input');checkbox.type='checkbox';checkbox.checked=checkedIds.has(a.id);checkbox.setAttribute('aria-label','Select '+a.username);checkbox.onchange=()=>{if(checkbox.checked)checkedIds.add(a.id);else checkedIds.delete(a.id);updateSelection()};selectCell.append(checkbox);tr.append(selectCell);
 for(const value of [a.username,a.email||'—',a.minecraftLinked?(a.minecraftName||'Linked'):'Not linked',a.rankLabel||a.primaryRank,a.accountStatus||'—',a.createdAt?new Date(a.createdAt).toLocaleDateString():'—'])tr.append(node('td',String(value??'—')));
 const edit=node('button','Edit');edit.type='button';edit.className='citizen-edit-action';edit.setAttribute('aria-label','Edit '+a.username);edit.onclick=()=>{setSelected(a);activateTab('manage')};const action=node('td');action.append(edit);tr.append(action);body.append(tr)
 }if(!body.children.length){const tr=node('tr'),cell=node('td','No matching citizens.');cell.colSpan=8;tr.append(cell);body.append(tr)}pager.textContent='Page '+page;previous.disabled=page===1;next.disabled=!hasMore}
 async function load(){controller?.abort();controller=new AbortController();status.textContent='Loading citizens…';reload.disabled=true;try{const data=await requestJSON(API+'?view=accounts&page='+page,{signal:controller.signal});if(disposed)return;rows=Array.isArray(data.accounts)?data.accounts:[];const currentRank=rankFilter.value;rankFilter.replaceChildren();for(const [value,label] of [['','All ranks'],...[...new Map(rows.map(a=>[a.primaryRank,a.rankLabel||a.primaryRank])).entries()].sort((a,b)=>a[1].localeCompare(b[1]))]){const option=node('option',label);option.value=value;rankFilter.append(option)}rankFilter.value=currentRank;checkedIds.clear();updateSelection();hasMore=Boolean(data.hasMore);show();status.textContent=rows.length+' citizen records on page '+page+'.'}catch(error){if(error.name==='AbortError'||disposed)return;rows=[];hasMore=false;show();detailBody.textContent='Account data unavailable.';status.textContent=error.status===403?'Access denied: owner permission required.':error.status===401?'Sign in to view citizens.':error.message}finally{if(!disposed)reload.disabled=false}}
 async function loadRanks(){try{const data=await requestJSON(API);if(disposed)return;rankReady=true;const rankLevels={user:10,vip:20,staff:50,corestaff:80,owners:100};const available=(data.ranks||[]).map(r=>({...r,level:rankLevels[r.key]??0,kind:'access'}));try{const hierarchy=await requestJSON('/api/ranks');const byKey=new Map((hierarchy.ranks||[]).map(r=>[r.key,r]));for(const rank of available){const found=byKey.get(rank.key);if(found){rank.level=found.level;rank.kind=found.kind}}}catch{}renderRankBoxes(ranks,available,{mode:'multiple',selected:['user']});submit.disabled=!(data.ranks||[]).length}catch(error){submit.disabled=true;formStatus.textContent=error.message}}
 reload.onclick=()=>load();search.oninput=show;rankFilter.onchange=show;statusFilter.onchange=show;linkedFilter.onchange=show;previous.onclick=()=>{if(page>1){page--;void load()}};next.onclick=()=>{if(hasMore){page++;void load()}};
 registration.onsubmit=async event=>{event.preventDefault();const selected=[...ranks.querySelectorAll('input:checked')].map(x=>x.value);if(!registration.reportValidity()||!selected.length){formStatus.textContent='Select at least one rank.';return}if(submitting)return;submitting=true;submit.disabled=true;credentials.hidden=true;copyCredentials.hidden=true;credentials.value='';formStatus.textContent='Registering…';try{const result=await requestJSON(API,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({username:username.value,email:email.value.trim(),ageBand:age.value,ranks:selected})});credentials.value=result.credentials||'';credentials.hidden=!credentials.value;copyCredentials.hidden=!credentials.value;formStatus.textContent='Account created. Save the temporary credentials now; they will not be shown again.';registration.reset();page=1;await load();onCreated(result)}catch(error){formStatus.textContent=error.message}finally{if(!disposed){submitting=false;submit.disabled=!rankReady}}};
 void load();void loadRanks();
 return ()=>{disposed=true;controller?.abort();root.remove()};
}
