import {element as el} from './cp-v2-page-template.mjs';
const field=(label,input)=>{const row=el('label',undefined,'pb-transfer-field');row.append(el('span',label),input);return row;};
export async function renderClientManagement(host,entityId,{api,isActive=()=>true,onChanged=()=>{}}){
 host.replaceChildren(el('p','Loading client products…'));
 try{
  const view=await api.request('/api/bank/admin/client?entityId='+encodeURIComponent(entityId));if(!isActive())return;
  host.replaceChildren();const entity=view.entities[0];if(!entity)return;
  host.append(el('h3','Client product management'),el('p','Changes use the current product rules and retain the staff authoriser.'));
  if(!entity.clientNumber){host.append(el('p','The authorised representative must activate this banking client first.'));return;}
  if(!view.canManage){host.append(el('p','Product inspection only. Client management permission is required to make changes.'));return;}
  function form(title,makePayload,endpoint){
   const box=el('details'),body=el('form',undefined,'pb-transfer-form'),reason=el('input'),accept=el('input'),submit=el('button','Confirm change'),status=el('p');
   box.append(el('summary',title),body);reason.required=true;reason.minLength=5;reason.maxLength=200;accept.type='checkbox';accept.required=true;submit.type='submit';status.setAttribute('role','status');
   const consent=el('label',undefined,'pb-consent');consent.append(accept,el('span','I verified the client request and confirm the displayed product terms.'));
   let pending=null,inFlight=false;
   const footer=()=>body.append(field('Client service reason',reason),consent,submit,status);
   body.onsubmit=async e=>{e.preventDefault();if(inFlight||!body.reportValidity())return;const payload=makePayload();if(!payload)return;
    pending??={...payload,entityId,reason:reason.value,requestId:crypto.randomUUID(),accepted:true,termsVersion:view.termsVersion};inFlight=true;
    for(const c of body.elements)c.disabled=true;
    try{const result=await api.request(endpoint,pending);if(!isActive())return;pending=null;status.textContent=result.replayed?'This change was already saved.':'Change saved.';onChanged();await renderClientManagement(host,entityId,{api,isActive,onChanged});}
    catch(error){if(!isActive())return;status.textContent=error.uncertain?'The result is not confirmed. Retry this same instruction safely.':error.message;if(!error.uncertain)pending=null;for(const c of body.elements)c.disabled=!!pending;submit.disabled=false;}
    finally{inFlight=false;}
   };host.append(box);return {body,footer};
  }
  for(const pkg of entity.packages.filter(p=>p.state==='active')){
   const choices=view.catalogue.filter(p=>p.kinds.includes(entity.kind)&&p.key!==pkg.key);if(!choices.length)continue;
   let selected=null;const control=form('Change '+pkg.name+' package',()=>selected?{packageId:pkg.id,expectedPackageKey:pkg.key,packageKey:selected.key}:null,'/api/bank/admin/client/package');
   const set=el('fieldset'),legend=el('legend','Replacement package · monthly charge');set.append(legend);
   for(const choice of choices){const radio=el('input');radio.type='radio';radio.name='package-'+pkg.id;radio.required=true;radio.value=choice.key;radio.onchange=()=>{selected=choice;};const label=el('label',undefined,'pb-consent');label.append(radio,el('span',choice.name+' · '+choice.monthly+' DM / month'));set.append(label);}
   control.body.append(el('p','Current package: '+pkg.name+' · '+pkg.monthly+' DM / month. Account numbers and transaction history are retained.'),set);control.footer();
  }
  for(const account of entity.accounts.filter(a=>a.options?.balanceGuardEligible)){
   const guard=el('input');guard.type='checkbox';guard.checked=account.options.balanceGuard;
   const control=form('Options · '+account.name,()=>({accountId:account.id,balanceGuard:guard.checked,expectedBalanceGuard:account.options.balanceGuard}),'/api/bank/admin/client/options');
   const label=el('label',undefined,'pb-consent');label.append(guard,el('span','Balance Guard · 1.00 DM / month when billing is enabled'));control.body.append(label,el('p','Protection and automated monthly billing are not active yet.'));control.footer();
  }
 }catch(error){if(isActive())host.replaceChildren(el('p',error.message));}
}
