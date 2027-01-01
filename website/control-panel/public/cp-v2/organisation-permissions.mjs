import {applyShellHeading} from './cp-v2-page-template.mjs';
const el=(tag,value,cls)=>{const e=document.createElement(tag);if(value!==undefined)e.textContent=value;if(cls)e.className=cls;return e;};
const roleNames={owner_ceo:'Owner & CEO',executive:'Executive',department_head:'Department Head',branch_lead:'Branch Lead',officer:'Officer'};
const roles={organisation:['owner_ceo','executive'],department:['department_head'],branch:['branch_lead','officer']};
const API='/api/admin/organisation/policies';
export function mountOrganisationPermissions(host){
 let disposed=false,data,selection='branch:news_media',role='officer',dirty=false,busy=false;const controller=new AbortController();
 const root=el('section',undefined,'migration-directory');const css=el('link');css.rel='stylesheet';css.href='/v2/citizen-directory.css';
 const status=el('p','Loading the central permission matrix…');status.setAttribute('role','status');const content=el('div');root.append(css,status,content);host.replaceChildren(root);
 applyShellHeading(host,{title:'Imperial Permissions',description:'Map existing permissions to departments, branches and functions.',artwork:'nav-staff-v2.webp'});
 async function api(body){const r=await fetch(API,{credentials:'same-origin',cache:'no-store',signal:controller.signal,...(body?{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)}:{})});const d=await r.json().catch(()=>({}));if(!r.ok)throw Error(d.message||'Policy service unavailable.');return d;}
 function render(){
  content.replaceChildren();content.append(el('p',data.enforcement==='active'?'Active permission policies: saved changes update central access and synchronise connected services. All changes are versioned and audited.':'Preparation mode: saved mappings are versioned and audited. Current live permissions remain unchanged until the migration is activated.','md-note'));
  const tools=el('div',undefined,'md-tools'),scopes=el('select'),ranks=el('select');scopes.setAttribute('aria-label','Department or branch');ranks.setAttribute('aria-label','Function');
  for(const s of data.scopes){const o=el('option',s.label+' · '+s.type);o.value=s.type+':'+s.key;scopes.append(o);}scopes.value=selection;
  const [type,key]=selection.split(':');for(const value of roles[type]){const o=el('option',roleNames[value]);o.value=value;ranks.append(o);}if(!roles[type].includes(role))role=roles[type][0];ranks.value=role;
  const choose=callback=>{if(busy)return;if(dirty&&!confirm('Discard unsaved mapping changes?'))return;dirty=false;callback();render();};scopes.onchange=()=>choose(()=>{selection=scopes.value;});ranks.onchange=()=>choose(()=>{role=ranks.value;});tools.append(scopes,ranks);content.append(tools);
  const policy=data.policies.find(p=>p.scope_type===type&&p.scope_key===key&&p.role_key===role),chosen=new Set(policy?.nodes||[]);
  const heading=el('h3',roleNames[role]+' · '+data.scopes.find(s=>s.type===type&&s.key===key).label);content.append(heading);
  const search=el('input');search.type='search';search.placeholder='Find existing permission';search.setAttribute('aria-label','Filter permission catalogue');const assignedOnly=el('input');assignedOnly.type='checkbox';const assignedLabel=el('label','Show assigned only');assignedLabel.prepend(assignedOnly);const filters=el('div',undefined,'md-tools');filters.append(search,assignedLabel);content.append(filters);
  const matrix=el('div',undefined,'md-policy-grid');
  for(const item of data.catalogue){const option=el('label',undefined,'md-permission');const check=el('input');check.type='checkbox';check.checked=chosen.has(item.node);check.disabled=!data.canEdit;const label=el('span');label.append(el('strong',item.label),el('small',item.node));option.append(check,label);option.dataset.search=(item.node+' '+item.label).toLowerCase();check.onchange=()=>{dirty=true;check.checked?chosen.add(item.node):chosen.delete(item.node);count.textContent=chosen.size+' mapped permissions';filter();};matrix.append(option);}
  const filter=()=>{for(const row of matrix.children)row.hidden=!!search.value&&!row.dataset.search.includes(search.value.toLowerCase())||assignedOnly.checked&&!row.querySelector('input').checked;};search.oninput=filter;assignedOnly.onchange=filter;content.append(matrix);
  const count=el('p',chosen.size+' mapped permissions','md-note');const reason=el('textarea');reason.rows=2;reason.required=true;reason.minLength=3;reason.maxLength=500;reason.placeholder='Reason for this policy change';reason.setAttribute('aria-label','Reason for policy change');const save=el('button','Save policy mapping');save.type='submit';save.disabled=!data.canEdit;const form=el('form',undefined,'md-assignment-form');form.append(count,reason,save);content.append(form);
  form.onsubmit=async e=>{e.preventDefault();if(busy||!data.canEdit||!form.reportValidity()||!confirm(data.enforcement==='active'?'Save this policy and update current access?':'Save this mapping? Live activation is a separate migration step.'))return;busy=true;save.disabled=true;
   try{const version=Number(data.versions.find(v=>v.scope_type===type&&v.scope_key===key)?.version||1);await api({scopeType:type,scopeKey:key,role,nodes:[...chosen],scopeVersion:version,reason:reason.value});dirty=false;await load();status.textContent=data.enforcement==='active'?'Policy saved and audited. Central access updated; native synchronisation queued.':'Policy mapping saved and audited. Live permissions unchanged.';}catch(error){if(!disposed)status.textContent=error.message;}finally{busy=false;if(save.isConnected)save.disabled=!data.canEdit;}
  };
  if(!data.canEdit)content.append(el('p','Read-only mapping. Editing requires Executive or Dev service authority.','md-note'));
  const advanced=el('details');advanced.append(el('summary','+ Workspace details'),el('p','Central policy register · version '+(policy?.version||0)+' · no native rank editor or wildcard grants'));content.append(advanced);
 }
 async function load(){try{data=await api();if(disposed)return;render();status.textContent='';}catch(e){if(!disposed&&e.name!=='AbortError')status.textContent=e.message;}}
 void load();return()=>{disposed=true;controller.abort();root.remove();};
}
