import {element as el} from './cp-v2-page-template.mjs';
const uuid=/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

// V1 feature parity uses the existing company-admin route and permission.
// No request is submitted until the operator explicitly submits a valid form.
export function mountCompanyActions(hosts,{fetcher=fetch,onSaved=async()=>{},onDenied=async()=>{}}={}){
 let active=true,authorized=false,submitting=false,uncertain=false;
 const lookups=new Set(),forms=[];
 function field(form,label,name,{tag='input',...attributes}={}){
  const wrapper=el('label',label),input=el(tag);input.name=name;input.setAttribute('aria-label',label);
  for(const [key,value] of Object.entries(attributes))input[key]=value;
  wrapper.append(input);form.append(wrapper);return input;
 }
 function accountPicker(form,label){
  let selected=null,controller=null,generation=0;
  const box=el('fieldset'),legend=el('legend',label);box.append(legend);
  const query=field(box,'Find '+label.toLowerCase()+' by username','accountSearch',{type:'search',minLength:3,maxLength:32,placeholder:'At least 3 username characters',autocomplete:'off'});
  const find=el('button','Find '+label.toLowerCase());find.type='button';
  const result=el('div');result.setAttribute('role','status');result.setAttribute('aria-live','polite');
  const selection=el('p','No account selected.');box.append(find,result,selection);form.append(box);
  query.oninput=()=>{generation++;controller?.abort();selected=null;find.disabled=!authorized||submitting;selection.textContent='No account selected.';result.replaceChildren();};
  find.onclick=async()=>{
   if(!authorized||submitting)return;const name=query.value.trim();selected=null;selection.textContent='No account selected.';result.replaceChildren();
   if(!/^[A-Za-z0-9_]{3,32}$/.test(name)){result.textContent='Enter 3–32 username characters: letters, numbers or underscores.';return;}
   controller?.abort();controller=new AbortController();const current=++generation;find.disabled=true;result.textContent='Finding accounts…';
   try{
    const response=await fetcher('/api/companies/manage?account='+encodeURIComponent(name),{method:'GET',credentials:'same-origin',cache:'no-store',signal:controller.signal});
    if(!active||current!==generation)return;
    if(!response.ok){if([401,403].includes(response.status)){setAccess(false);void onDenied();}throw Error(response.status===403?'Company management permission is required.':response.status===401?'Sign in again.':'Account search is temporarily unavailable.');}
    const data=await response.json();if(!active||current!==generation)return;
    if(!Array.isArray(data.accounts)||data.accounts.length>12||data.accounts.some(a=>!a||!uuid.test(a.id)||typeof a.username!=='string'))throw Error('Invalid account search response.');
    result.replaceChildren();if(!data.accounts.length)result.textContent='No matching accounts.';
    for(const account of data.accounts){const choose=el('button','Select '+account.username);choose.type='button';choose.onclick=()=>{if(!authorized||submitting)return;selected=account;selection.textContent='Selected '+account.username;result.replaceChildren();};result.append(choose);}
   }catch(error){if(active&&current===generation&&!controller.signal.aborted)result.textContent=error.message||'Account search failed.';}
   finally{if(active&&current===generation)find.disabled=!authorized||submitting;}
  };
  const picker={id:()=>selected?.id,clear(){generation++;controller?.abort();selected=null;query.value='';selection.textContent='No account selected.';result.replaceChildren();},dispose(){generation++;controller?.abort();}};lookups.add(picker);return picker;
 }
 function makeForm(host,title,description){
  const form=el('form',undefined,'cp-v2-company-form'),fieldset=el('fieldset');fieldset.disabled=true;fieldset.append(el('legend',title),el('p',description));form.append(fieldset);host.append(form);
  const status=el('p');status.setAttribute('role','status');status.setAttribute('aria-live','polite');form.append(status);
  const state={form,fieldset,status};forms.push(state);return state;
 }
 const registration=makeForm(hosts.registry,'Register a company','New companies start pending. Registration does not issue shares or move funds.');
 const slug=field(registration.fieldset,'Company slug','slug',{required:true,pattern:'[a-z][a-z0-9-]{2,63}',maxLength:64,placeholder:'corrino-trading'});
 const name=field(registration.fieldset,'Company name','name',{required:true,maxLength:120});
 const description=field(registration.fieldset,'Description','description',{tag:'textarea',maxLength:1000,rows:4});
 const founder=accountPicker(registration.fieldset,'Founder');
 const register=el('button','Register company');register.type='submit';registration.fieldset.append(register);
 const appointment=makeForm(hosts.governance,'Appoint a CEO','Choose a registered company and a verified website account. This replaces the company’s current CEO.');
 const company=field(appointment.fieldset,'Company on this registry page','companyId',{tag:'select'});
 const advanced=el('details');advanced.append(el('summary','Use a known company reference'));appointment.fieldset.append(advanced);
 const reference=field(advanced,'Company reference','companyReference',{pattern:'[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}',placeholder:'Existing company reference'});
 company.onchange=()=>{reference.value='';};reference.oninput=()=>{company.value='';};
 const ceo=accountPicker(appointment.fieldset,'CEO');
 const appoint=el('button','Appoint CEO');appoint.type='submit';appointment.fieldset.append(appoint);
 function setAccess(allowed){authorized=allowed===true;for(const item of forms){item.form.hidden=!authorized;item.fieldset.disabled=!authorized||submitting||uncertain;}if(!authorized)for(const lookup of lookups)lookup.clear();}
 function updateCompanies(records){const prior=company.value;company.replaceChildren();const empty=el('option',records.length?'Choose a company':'Registry listing awaits API integration');empty.value='';company.append(empty);for(const record of records){if(!uuid.test(record.id))continue;const option=el('option',record.name+' ('+record.slug+')');option.value=record.id;company.append(option);}company.value=[...company.options].some(o=>o.value===prior)?prior:'';}
 async function submit(view,body){
  if(!active||!authorized||submitting||uncertain)return;
  submitting=true;for(const item of forms)item.fieldset.disabled=true;view.status.textContent='Submitting company change…';
  let response;
  try{
   response=await fetcher('/api/companies/manage',{method:'POST',credentials:'same-origin',cache:'no-store',headers:{'Content-Type':'application/json',Accept:'application/json'},body:JSON.stringify(body)});
   const result=await response.json();if(!active)return;
   if(!response.ok){if([401,403].includes(response.status)){setAccess(false);void onDenied();}if(response.status>=500){uncertain=true;throw Error('The result could not be confirmed. Refresh the registry and verify the company before retrying.');}throw Error(result.message||'Company change was rejected.');}
   if(body.action==='register'&&(!uuid.test(result.id)||result.status!=='pending')||body.action==='appoint-ceo'&&(result.companyId!==body.companyId||result.ceoId!==body.ceoId||typeof result.changed!=='boolean')){
    uncertain=true;throw Error('The result could not be confirmed. Refresh the registry before retrying.');
   }
   if(body.action==='register'){slug.value='';name.value='';description.value='';founder.clear();view.status.textContent='Company registered as pending. Reference: '+result.id;}
   else{ceo.clear();view.status.textContent=result.changed===false?'This account is already the company CEO.':'CEO appointment recorded.';}
   await onSaved();
  }catch(error){if(active){if(!response||response.ok||response.status>=500)uncertain=true;view.status.textContent=!response?'The connection ended before the result was confirmed. Refresh the registry and verify the company before retrying.':error.message||'Company change failed.';}}
  finally{if(active){submitting=false;for(const item of forms)item.fieldset.disabled=!authorized||uncertain;}}
 }
 registration.form.onsubmit=event=>{event.preventDefault();if(!registration.form.reportValidity())return;if(!uuid.test(founder.id()||'')){registration.status.textContent='Find and select the founder account first.';return;}void submit(registration,{action:'register',slug:slug.value.trim(),name:name.value.trim(),description:description.value.trim(),founderId:founder.id()});};
 appointment.form.onsubmit=event=>{event.preventDefault();if(!appointment.form.reportValidity())return;const companyId=company.value||reference.value.trim();if(!uuid.test(companyId)||!uuid.test(ceo.id()||'')){appointment.status.textContent='Choose a company or enter its reference, then select the CEO account.';return;}void submit(appointment,{action:'appoint-ceo',companyId,ceoId:ceo.id()});};
 setAccess(false);
 return {setAccess,updateCompanies,refreshConfirmed(){uncertain=false;setAccess(authorized);},dispose(){active=false;for(const lookup of lookups)lookup.dispose();for(const item of forms)item.form.remove();}};
}
