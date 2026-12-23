import {appendDirectoryRemoval} from './cp-v2-directory-removal.mjs';
import {mountDirectoryConsole} from './cp-v2-directory-console.mjs';
import {applyShellHeading} from './cp-v2-page-template.mjs';

const API='/api/admin/citizens';
const element=(tag,value,cls)=>{const e=document.createElement(tag);if(value!==undefined)e.textContent=value;if(cls)e.className=cls;return e;};
const button=(label,action)=>{const b=element('button',label);b.type='button';b.onclick=action;return b;};
const date=value=>value?new Date(Number(value)).toLocaleDateString('en-GB'):'Not recorded';
const roleDescription=a=>a.assignments.map(x=>x.scopeLabel+' · '+x.roleLabel).join(' / ');
async function request(path,signal){const r=await fetch(path,{credentials:'same-origin',cache:'no-store',signal});const data=await r.json().catch(()=>({}));if(!r.ok)throw Error(data.message||'Directory unavailable.');return data;}
async function send(body){const r=await fetch('/api/admin/organisation/assignments',{method:'POST',credentials:'same-origin',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)});const data=await r.json().catch(()=>({}));if(!r.ok)throw Error(data.message||'Assignment could not be saved.');return data;}

export function mountCitizenDirectory(host){
 const root=element('section',undefined,'migration-directory');
 const css=document.createElement('link');css.rel='stylesheet';css.href='/v2/citizen-directory.css';root.append(css);
 const view=element('div');const status=element('p','Loading directory…','md-status');status.setAttribute('role','status');
 const diagnostics=element('details',undefined,'md-diagnostics');diagnostics.append(element('summary','+ Workspace details'),element('p','Central account directory. Function changes are versioned and audited.'),button('Reload workspace',()=>load()));
 root.append(status,view,diagnostics);host.replaceChildren(root);
 let context='users',page=1,query='',filter='',department='',branch='',selected=null,tab='overview',disposed=false,controller,sequence=0,catalogue={departments:[]},assignmentData=null;
 let searchTimer,assignmentMode='unknown';
 function heading(){applyShellHeading(host,{title:selected?(context==='staff'?'Manage Staff':'Manage User'):'Citizen Directory',description:selected?selected.displayName+' · '+selected.username:'Find a citizen, then manage their account or staff responsibilities.',artwork:context==='staff'?'nav-staff-v2.webp':'nav-account-v2.webp'});}
 function box(title){const section=element('section',undefined,'md-box');section.append(element('h3',title));return section;}
 function detail(label,value){const row=element('div',undefined,'md-detail');row.append(element('span',label),element('strong',String(value??'Not recorded')));return row;}
 function choices(label,items,value,onChange){const field=element('label',label,'md-field'),s=element('select');for(const [key,title]of items){const o=element('option',title);o.value=key;s.append(o);}s.value=value;s.onchange=()=>onChange(s.value);field.append(s);return field;}
 function badge(label){return element('span',label,'md-badge');}
 function assignments(){const panel=box(context==='staff'?'Staff assignments':'Memberships & offices');
  if(context==='users')for(const membership of selected.memberships||[]){const row=element('div',undefined,'md-assignment');row.append(element('strong',membership.label),element('p',membership.kind),badge(membership.source));panel.append(row);}
  if(selected.assignments.length){for(const a of selected.assignments){const card=element('div',undefined,'md-assignment');card.append(element('strong',a.roleLabel),element('p',a.scopeLabel),badge(a.source||'Recorded assignment'));if(a.endsAt)card.append(element('small','Until '+date(a.endsAt)));panel.append(card);}}
  else if(context==='staff'||!selected.memberships?.length)panel.append(element('p',context==='staff'?'No new-model staff assignments have been activated for this account.':'No additional memberships or offices are recorded.','md-muted'));
  if(context==='staff'){
   panel.append(element('p',assignmentMode==='active'?'Staff assignments control current access. Function changes update central permissions and synchronise connected services.':assignmentMode==='preparing'?'The assignment register is being prepared. Permission activation is pending.':'Current functions are listed above. Open Staff assignments to manage access.','md-note'));
   if(tab!=='assignments')panel.append(button('Manage assignments',()=>{tab='assignments';renderAccount();}));
  }
  return panel;
 }
 function scopeVersion(a){return Number(assignmentData.versions.find(v=>v.scope_type===a.scopeType&&v.scope_key===a.scopeKey)?.version||1);}
 async function loadAssignments(panel){
  const target=selected.id;panel.append(element('p','Loading assignment controls…','md-muted'));
  try{
   const data=await request('/api/admin/organisation/assignments?userId='+encodeURIComponent(target),controller?.signal);
   if(disposed||selected?.id!==target||context!=='staff'||tab!=='assignments'||!panel.isConnected)return;
   assignmentData=data;selected.assignments=data.assignments;panel.replaceChildren(element('h3','Staff assignments'),element('p',data.enforcement==='active'?'Function changes update central access and queue native synchronisation.':'Changes are audited in the new register. Live permission activation follows after the mapping is verified.','md-note'));
   const message=element('p','');message.setAttribute('role','status');
   for(const a of data.assignments){
    const row=element('div',undefined,'md-assignment');row.append(element('strong',a.roleLabel),element('p',a.scopeLabel),badge(a.source));
    if(a.editable){const revoke=button('Remove assignment',async()=>{
     const reason=prompt('Reason for removing '+a.roleLabel+' from '+selected.username+' (3–500 characters):');if(reason===null)return;
     if(!confirm('Remove '+a.roleLabel+' in '+a.scopeLabel+'?'))return;revoke.disabled=true;
     try{await send({action:'revoke',userId:target,assignmentId:a.id,version:a.version,scopeType:a.scopeType,scopeKey:a.scopeKey,role:a.role,scopeVersion:scopeVersion(a),reason});message.textContent='Assignment removal recorded.';await loadAssignments(panel);}catch(e){message.textContent=e.message;revoke.disabled=false;}
    });row.append(revoke);}else row.append(element('small',a.source==='manual'?'Outside your management scope.':'Automatic assignment — manage at its source.'));panel.append(row);
   }
   if(!data.assignments.length)panel.append(element('p','No new-model staff assignments recorded.','md-muted'));
   if(data.editable.length){
    const form=element('form',undefined,'md-assignment-form');let selection=null;
    const roleNames={officer:'Officer',branch_lead:'Branch Lead',department_head:'Department Head',executive:'Executive',owner_ceo:'Owner & CEO'};
    const roles=Object.keys(roleNames).filter(r=>data.editable.some(s=>s.role===r));
    const unique=[...new Map(data.editable.map(s=>[s.type+':'+s.key,s])).values()];
    const wrap=element('div',undefined,'md-table-wrap'),table=element('table',undefined,'md-table md-rank-table'),head=element('thead'),headRow=element('tr'),body=element('tbody');
    table.append(element('caption','Choose a department or branch and the function to assign'));headRow.append(element('th','Department / branch'));
    for(const r of roles)headRow.append(element('th',roleNames[r]));head.append(headRow);table.append(head);
    for(const s of unique){const row=element('tr'),name=element('th',s.label);name.scope='row';name.append(element('small',s.type==='organisation'?'Leadership':s.type==='department'?'Department':'Branch'));row.append(name);
     for(const r of roles){const cell=element('td'),option=data.editable.find(a=>a.type===s.type&&a.key===s.key&&a.role===r);
      if(option){const label=element('label',undefined,'md-rank-choice'),radio=element('input');radio.type='radio';radio.name='appointment-role';radio.required=true;radio.value=s.type+':'+s.key+':'+r;radio.setAttribute('aria-label',roleNames[r]+' · '+s.label);radio.onchange=()=>{selection=option;for(const item of body.querySelectorAll('label'))item.classList.toggle('selected',item.contains(radio));save.disabled=false;};label.append(radio,element('span',roleNames[r]));cell.append(label);}else{cell.textContent='—';cell.className='md-unavailable';}row.append(cell);
     }body.append(row);
    }table.append(body);wrap.append(table);form.append(wrap);
    const reason=element('textarea');reason.required=true;reason.minLength=3;reason.maxLength=500;reason.rows=2;reason.placeholder='Reason for the appointment';reason.setAttribute('aria-label','Reason for appointment');
    const save=button('Save assignment',()=>{});save.type='submit';save.disabled=true;
    const reasonField=element('label','Reason','md-field');reasonField.append(reason);form.append(reasonField,save);
    form.onsubmit=async e=>{e.preventDefault();if(!selection||!form.reportValidity())return;const {type,key,role}=selection;if(!confirm('Assign '+roleNames[role]+' in '+selection.label+' to '+selected.username+'?'))return;save.disabled=true;
     try{const result=await send({action:'assign',userId:target,scopeType:type,scopeKey:key,role,scopeVersion:scopeVersion({scopeType:type,scopeKey:key}),reason:reason.value});await loadAssignments(panel);status.textContent=result.permissionsChanged?'Function assigned. Central access updated; native synchronisation queued.':'Assignment recorded; current live permissions remain unchanged.';}catch(error){message.textContent=error.message;save.disabled=false;}
    };panel.append(form);
   }else panel.append(element('p','You have no assignment-management authority in this register.','md-muted'));
   panel.append(message);
  }catch(e){if(e.name!=='AbortError'&&panel.isConnected)panel.append(element('p',e.message,'md-note'));}
 }
 async function loadActivity(panel){
  const target=selected.id,currentContext=context;
  try{const data=await request('/api/admin/organisation/activity?userId='+encodeURIComponent(target)+'&context='+context,controller?.signal);if(disposed||selected?.id!==target||context!==currentContext||tab!=='activity'||!panel.isConnected)return;
   if(!data.events.length)panel.append(element('p','No changes recorded in the new management register. Older account history remains preserved.','md-muted'));
   for(const event of data.events){const row=element('div',undefined,'md-assignment');row.append(element('strong',event.action+' · '+event.scope_key.replaceAll('_',' ')),element('p',event.reason),element('small',(event.actor||'System')+' · '+new Date(Number(event.created_at)).toLocaleString('en-GB')));panel.append(row);}
  }catch(e){if(e.name!=='AbortError'&&panel.isConnected)panel.append(element('p',e.message,'md-note'));}
 }
 async function loadAccessPreview(panel){
  const target=selected.id;panel.append(element('p','Checking the central role mapping…','md-muted'));
  try{const data=await request('/api/admin/organisation/effective?userId='+encodeURIComponent(target),controller?.signal);
   if(disposed||selected?.id!==target||context!=='staff'||tab!=='permissions'||!panel.isConnected)return;
   panel.replaceChildren(element('h3','Effective function permissions'),element('p',data.enforcement==='active'?'These function permissions are active. Ordinary citizen and membership benefits are added separately.':'Preparation only. These mapped permissions have not replaced live access.','md-note'));
   for(const source of data.sources){const row=element('details',undefined,'md-assignment');row.append(element('summary',source.scopeKey.replaceAll('_',' ')+' · '+source.role.replaceAll('_',' ')+' · '+source.nodes.length+' permissions'));for(const node of source.nodes)row.append(element('p',node,'md-muted'));panel.append(row);}
   panel.append(element('p',data.nodes.length+' unique permissions · '+data.missingPolicies.length+' missing policy mappings · '+data.blocked.length+' unsafe grants blocked.'));
   for(const missing of data.missingPolicies)panel.append(element('p','Mapping required: '+missing.scopeKey+' / '+missing.role,'md-note'));
   if(!data.sources.length&&!data.missingPolicies.length)panel.append(element('p','No active mapped staff functions.'));
  }catch(e){if(e.name!=='AbortError'&&panel.isConnected)panel.replaceChildren(element('p',e.message,'md-note'));}
 }
 async function loadRecognition(panel){
  const target=selected.id,name=selected.username;panel.append(element('p','Loading recognition…'));
  try{const [data,publicData]=await Promise.all([request('/api/seals/manual?userId='+encodeURIComponent(target),controller?.signal),request('/api/people/'+encodeURIComponent(name),controller?.signal)]);if(disposed||selected?.id!==target||tab!=='honours'||!panel.isConnected)return;
   panel.replaceChildren(element('h3','Seals & honours'));const gallery=element('div',undefined,'md-seal-gallery');
   for(const medal of publicData.profile?.medals||[]){if(!/^https:\/\/(www|support|forums)\.dunerealms\.com\/assets\/seals\/[a-zA-Z0-9_./-]+\.png$/.test(medal.url))continue;const card=element('figure'),image=element('img');image.src=medal.url;image.alt=medal.label;image.loading='lazy';card.append(image,element('figcaption',medal.label),element('small',medal.group));gallery.append(card);}panel.append(gallery);
   if(!data.canManage){panel.append(element('p','Function and automatic seals follow their source. Manual recognition requires assignment authority and cannot be self-awarded.','md-note'));return;}
   const form=element('form',undefined,'md-assignment-form'),table=element('div',undefined,'md-seal-gallery'),reason=element('textarea'),message=element('p');let chosen=null;
   for(const seal of data.catalogue){const field=element('label',undefined,'md-seal-choice'),radio=element('input'),image=element('img');radio.type='radio';radio.name='recognition-seal';radio.required=true;radio.onchange=()=>{chosen=seal.key;};image.src='https://www.dunerealms.com/assets/seals/'+seal.file;image.alt='';image.loading='lazy';field.append(radio,image,element('span',seal.label));table.append(field);}
   reason.required=true;reason.minLength=3;reason.maxLength=500;reason.placeholder='Reason for recognition';reason.setAttribute('aria-label','Reason for recognition');const save=button('Grant recognition',()=>{});save.type='submit';form.append(element('h4','Grant recognition'),table,reason,save,message);panel.append(form);
   const update=async body=>{const response=await fetch('/api/seals/manual',{method:'POST',credentials:'same-origin',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)}),result=await response.json();if(!response.ok)throw Error(result.message);await loadRecognition(panel);status.textContent='Recognition change saved and audited.';};
   form.onsubmit=async event=>{event.preventDefault();if(!chosen||!form.reportValidity())return;if(!confirm('Grant '+chosen+' to '+name+'?'))return;save.disabled=true;try{await update({action:'grant',targetId:target,seal:chosen,reason:reason.value});}catch(e){message.textContent=e.message;save.disabled=false;}};
   for(const entitlement of data.entitlements.filter(a=>a.source==='staff'&&data.catalogue.some(s=>s.key===a.key))){const row=element('div',undefined,'md-detail');row.append(element('span',entitlement.key+' · '+date(entitlement.grantedAt)),button('Revoke manual award',async()=>{const reason=prompt('Reason for revoking '+entitlement.key+' (3–500 characters):');if(reason===null||reason.trim().length<3)return;try{await update({action:'revoke',targetId:target,seal:entitlement.key,entitlementId:entitlement.id,reason});}catch(e){message.textContent=e.message;}}));panel.append(row);}
  }catch(e){if(e.name!=='AbortError'&&panel.isConnected)panel.replaceChildren(element('p',e.message));}
 }
 async function loadLifeStatus(panel){
  const target=selected.id;
  try{const data=await request('/api/admin/life-status?userId='+encodeURIComponent(target),controller?.signal);if(disposed||selected?.id!==target||tab!=='account'||!panel.isConnected)return;if(!data.canEdit){panel.remove();return;}
   panel.replaceChildren(element('h3','Community remembrance'),detail('Deceased marker',data.status==='deceased'?'Recorded':'Not recorded'));
   panel.append(element('p','Only the Big Four can record this status. It creates a community memorial and profile link. Account access, linked identity and bank records remain unchanged.','md-note'));
   if(data.memorial){const link=element('a','Open existing memorial →');link.href='https://www.dunerealms.com'+data.memorial;link.target='_blank';link.rel='noopener';panel.append(link);}
   const form=element('form',undefined,'md-assignment-form'),reason=element('textarea'),confirmation=element('input'),message=element('p');let choice=null;
   for(const [value,label]of [['deceased','Record as deceased'],['living','Remove deceased marker']]){const field=element('label',label,'md-field'),radio=element('input');radio.type='radio';radio.name='life-status';radio.value=value;radio.required=true;radio.onchange=()=>{choice=value;};field.prepend(radio);form.append(field);}
   reason.required=true;reason.minLength=3;reason.maxLength=500;reason.placeholder='Reason and verified source';reason.setAttribute('aria-label','Reason for remembrance status');confirmation.required=true;confirmation.autocomplete='off';confirmation.placeholder='Type '+selected.username+' to confirm';confirmation.setAttribute('aria-label','Confirm exact username');const save=button('Save remembrance status',()=>{});save.type='submit';form.append(reason,confirmation,save,message);panel.append(form);
   form.onsubmit=async event=>{event.preventDefault();if(!choice||!form.reportValidity())return;if(confirmation.value!==selected.username){message.textContent='Type the exact username.';return;}save.disabled=true;
    try{const r=await fetch('/api/admin/life-status',{method:'POST',credentials:'same-origin',headers:{'Content-Type':'application/json'},body:JSON.stringify({userId:target,status:choice,version:data.version,confirm:confirmation.value,reason:reason.value})}),result=await r.json();if(!r.ok)throw Error(result.message);await loadLifeStatus(panel);status.textContent=result.changed?'Remembrance status saved and audited.':'Status was already recorded.';}catch(e){message.textContent=e.message;save.disabled=false;}
   };
  }catch(e){if(e.name!=='AbortError'&&panel.isConnected)panel.replaceChildren(element('p',e.message));}
 }
 function renderAccount(){
  view.replaceChildren();heading();const back=button('← '+(context==='staff'?'Staff Directory':'User Directory'),()=>{selected=null;void load();});view.append(back);if(selected.personnelNumber)view.append(badge(selected.personnelNumber));
  const hero=element('header',undefined,'md-identity');const avatar=element('img');avatar.alt='';avatar.width=56;avatar.height=56;avatar.src=selected.minecraftUuid?'/api/avatars/face/'+encodeURIComponent(selected.minecraftUuid):'https://www.dunerealms.com/assets/nav-account-v2.webp';
  const names=element('div');names.append(element('h2',selected.displayName),element('p',selected.username,'md-muted'));const publicLink=element('a','View public profile →');publicLink.href='https://www.dunerealms.com/people/'+encodeURIComponent(selected.username);hero.append(avatar,names,badge(selected.status),publicLink);view.append(hero);
  const tabs=context==='staff'?[['overview','Overview'],['account','Account'],['assignments','Staff assignments'],['permissions','Access preview'],['honours','Seals & honours'],['activity','Activity']]:[['overview','Overview'],['account','Account'],['assignments','Memberships & offices'],['honours','Seals & honours'],['activity','Activity']];
  const nav=element('nav',undefined,'md-tabs');nav.setAttribute('role','tablist');nav.setAttribute('aria-label','Manage '+(context==='staff'?'staff':'user'));for(const[key,label]of tabs){const b=button(label,()=>{tab=key;renderAccount();});b.setAttribute('role','tab');b.setAttribute('aria-selected',String(tab===key));if(tab===key)b.setAttribute('aria-current','page');nav.append(b);}view.append(nav);
  if(tab==='overview'){
   const grid=element('div',undefined,'md-grid'),identity=box('Account summary');identity.append(detail('Minecraft',selected.minecraftName||'Not linked'),detail('Joined',date(selected.createdAt)),detail('Status',selected.status));grid.append(identity,assignments());view.append(grid);
   if(context==='staff'&&selected.staffSources?.length){const source=box('Imported staff record');for(const row of selected.staffSources)source.append(detail('Source account',row.name),detail('Imported',date(row.importedAt)));source.append(element('p','Imported identity is evidence of the staff cohort, not a new permission grant.','md-muted'));view.append(source);}
  }else if(tab==='account'){
   const identity=box('Linked identity');identity.append(detail('Username',selected.username),detail('Display name',selected.displayName),detail('Minecraft',selected.minecraftName||'Not linked'),detail('Status',selected.status));const advanced=element('details');advanced.append(element('summary','+ Advanced account details'),detail('Account ID',selected.id),detail('Minecraft UUID',selected.minecraftUuid||'Not linked'));identity.append(advanced);view.append(identity);const remembrance=box('Community remembrance');view.append(remembrance);void loadLifeStatus(remembrance);appendDirectoryRemoval(view,selected,{onRemoved:()=>{selected=null;void load();}});
  }else if(tab==='assignments'){const panel=assignments();view.append(panel);if(context==='staff')void loadAssignments(panel);}
  else if(tab==='permissions'&&context==='staff'){const panel=box('Effective access preview');view.append(panel);void loadAccessPreview(panel);}
  else if(tab==='honours'){const panel=box('Seals & honours');view.append(panel);void loadRecognition(panel);}
  else{const panel=box('Account activity');view.append(panel);void loadActivity(panel);}
 }
 function renderList(data){
  const restoreSearch=document.activeElement===view.querySelector('input[type="search"]');
  view.replaceChildren();heading();const nav=element('nav',undefined,'md-tabs');nav.setAttribute('role','tablist');nav.setAttribute('aria-label','Directory type');for(const[key,label]of [['users','Users'],['staff','Staff']]){const b=button(label,()=>{if(context===key)return;context=key;page=1;department='';branch='';void load();});b.setAttribute('role','tab');b.setAttribute('aria-selected',String(context===key));if(context===key)b.setAttribute('aria-current','page');nav.append(b);}view.append(nav);
  if(context==='staff')nav.append(button('Add staff member',()=>pickCandidate()));
  const toolbar=element('form',undefined,'md-tools');const search=element('input');search.type='search';search.value=query;search.placeholder='Name, Minecraft UUID or account ID';search.setAttribute('aria-label','Search all directory records');search.oninput=()=>{query=search.value;clearTimeout(searchTimer);searchTimer=setTimeout(()=>{page=1;void load();},350);};
  toolbar.onsubmit=e=>{e.preventDefault();clearTimeout(searchTimer);page=1;void load();};toolbar.append(search,choices('Status',[['','All statuses'],['active','Active'],['banned','Banned'],['deleted','Deleted']],filter,value=>{filter=value;page=1;void load();}));
  if(context==='staff'){
   toolbar.append(choices('Department',[['','All departments'],...catalogue.departments.map(d=>[d.key,d.label])],department,value=>{department=value;branch='';page=1;void load();}));
   const branches=catalogue.departments.filter(d=>!department||d.key===department).flatMap(d=>d.branches);
   toolbar.append(choices('Branch',[['','All branches'],...branches.map(b=>[b.key,b.label])],branch,value=>{branch=value;page=1;void load();}));
  }view.append(toolbar);if(restoreSearch){search.focus({preventScroll:true});search.setSelectionRange(search.value.length,search.value.length);}
  const wrap=element('div',undefined,'md-table-wrap'),table=element('table',undefined,'md-table'),head=element('thead'),tr=element('tr');
  for(const label of ['Citizen','Status',context==='staff'?'Functions':'Memberships & offices','Minecraft',''])tr.append(element('th',label));head.append(tr);table.append(head);const body=element('tbody');
  for(const a of data.accounts){const row=element('tr');const name=element('td');name.append(button(a.displayName,()=>open(a.id)),element('small',a.username+(a.personnelNumber?' · '+a.personnelNumber:'')));const state=element('td');state.append(badge(a.status));row.append(name,state,element('td',roleDescription(a)||(context==='staff'?'Awaiting migration':'Source integration pending'),'md-muted'),element('td',a.minecraftName||'Not linked'));const action=element('td');action.append(button(context==='staff'?'Manage staff →':'Manage user →',()=>open(a.id)));row.append(action);body.append(row);}
  if(!data.accounts.length){const row=element('tr'),cell=element('td','No matching '+(context==='staff'?'staff accounts.':'users.'));cell.colSpan=5;row.append(cell);body.append(row);}table.append(body);wrap.append(table);view.append(wrap);
  const pager=element('div',undefined,'md-pager'),previous=button('Previous',()=>{page--;void load();}),next=button('Next',()=>{page++;void load();});previous.disabled=page===1;next.disabled=!data.hasMore;pager.append(previous,element('span','Page '+page),next);view.append(pager);
  if(context==='staff'&&(department||branch))view.append(element('p','Department and branch filters use new-model assignments. Imported accounts appear in All staff until their assignments are migrated.','md-note'));
 }
 function pickCandidate(){
  view.replaceChildren(button('← Staff Directory',()=>load()));const panel=box('Find a citizen to appoint'),form=element('form',undefined,'md-tools'),input=element('input'),find=button('Find citizen',()=>{}),results=element('div');input.type='search';input.required=true;input.minLength=3;input.maxLength=80;input.placeholder='Username or Minecraft identity';input.setAttribute('aria-label','Find a staff candidate');find.type='submit';form.append(input,find);panel.append(form,results);view.append(panel);
  form.onsubmit=async e=>{e.preventDefault();if(!form.reportValidity())return;find.disabled=true;results.replaceChildren(element('p','Finding citizens…'));
   try{const data=await request(API+'?context=users&q='+encodeURIComponent(input.value),controller?.signal);if(!panel.isConnected||disposed)return;results.replaceChildren();for(const account of data.accounts.filter(a=>a.status==='active')){const row=element('div',undefined,'md-detail');row.append(element('span',account.displayName+' · '+account.username),button('Manage staff assignments',async()=>{await open(account.id);if(selected?.id===account.id){tab='assignments';renderAccount();}}));results.append(row);}if(!results.children.length)results.append(element('p','No active citizens found.'));if(data.hasMore)results.append(element('p','Refine the name to narrow the results.','md-note'));}
   catch(error){if(panel.isConnected)results.replaceChildren(element('p',error.message));}finally{find.disabled=false;}
  };
 }
 async function open(id){controller?.abort();controller=new AbortController();const current=++sequence;status.textContent='Loading account…';try{const data=await request(API+'/'+encodeURIComponent(id)+'?context='+context,controller.signal);if(disposed||current!==sequence)return;assignmentMode=data.assignmentMode;selected=data.account;tab='overview';renderAccount();status.textContent='';}catch(e){if(!disposed&&e.name!=='AbortError')status.textContent=e.message;}}
 async function load(){controller?.abort();controller=new AbortController();const current=++sequence;status.textContent='Loading '+context+'…';try{if(context==='staff'&&!catalogue.departments.length)catalogue=await request(API+'/catalogue?context=staff',controller.signal);const params=new URLSearchParams({context,page:String(page),q:query,status:filter,department,branch});const data=await request(API+'?'+params,controller.signal);if(disposed||current!==sequence)return;assignmentMode=data.assignmentMode;selected=null;renderList(data);status.textContent=data.accounts.length+' records on this page · search covers the complete directory.';}catch(e){if(!disposed&&e.name!=='AbortError'){view.replaceChildren();status.textContent=e.message;}}}
 const consoleView=mountDirectoryConsole(root,view,{select:route=>{context=route.context;department=route.department||'';branch=route.branch||'';page=1;selected=null;void load();},addStaff:()=>{context='staff';pickCandidate();},report:text=>{status.textContent=text;}});void consoleView.start();return()=>{consoleView.dispose();disposed=true;sequence++;clearTimeout(searchTimer);controller?.abort();root.remove();};
}
