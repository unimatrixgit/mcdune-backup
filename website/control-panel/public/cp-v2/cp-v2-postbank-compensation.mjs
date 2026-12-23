import {element as el} from './cp-v2-page-template.mjs';
const field=(name,input)=>{const label=el('label',undefined,'pb-transfer-field');label.append(el('span',name),input);return label;};
export async function renderServiceCompensation(host,{api,original=null,canManage=false,isActive=()=>true}={}){
 host.replaceChildren(el('p','Loading the shared compensation reserve…'));
 try{const view=await api.request('/api/bank/admin/compensation');if(!isActive())return;host.replaceChildren();
  host.append(el('h2','Service compensation'),el('p','Correct a posted customer payment. The original remains in the ledger; a linked compensation is posted immediately. Available recipient funds are recovered first, otherwise the shared reserve pays.'));
  host.append(el('p',view.reserve?'Shared reserve: '+view.reserve.available+' DM available · '+view.reserve.number:'The service compensation reserve has not been configured.','pb-compensation-summary'));
  const form=el('form',undefined,'pb-transfer-form'),id=el('input'),amount=el('input'),reason=el('input');id.required=true;id.value=original?.paymentId||'';id.pattern='[a-fA-F0-9-]{36}';id.readOnly=!!original;amount.required=true;amount.inputMode='decimal';amount.pattern='(?:0|[1-9][0-9]{0,6})(?:[.][0-9]{1,2})?';reason.required=true;reason.minLength=5;reason.maxLength=100;
  if(original)form.append(el('p','Original payer: '+original.from.name+' · Original amount: '+original.amount+' DM · '+original.reference));
  const check=el('input');check.type='checkbox';check.required=true;const consent=el('label',undefined,'pb-consent');consent.append(check,el('span','I verified the disruption and confirm compensation to the original payer.'));
  form.append(field('Original payment reference',id),field('Compensation amount · DM',amount),field('Service disruption reason',reason),consent);host.append(form);
  submit(form,'Post service compensation','/api/bank/admin/compensation/pay',()=>({paymentId:id.value,amount:amount.value,reason:reason.value,confirmed:true}),result=>'Compensation posted immediately. Reference: '+result.paymentId);
  if(canManage){const standing=await api.request('/api/bank/admin/standing-instructions');if(!isActive()||!standing.instruction)return;const current=standing.instruction,box=el('details'),f=el('form',undefined,'pb-transfer-form'),monthly=el('input'),enabled=el('input'),why=el('input'),agree=el('input');box.append(el('summary','Monthly reserve funding · standing instruction'),f);host.append(box);
   monthly.value=current.amount;monthly.required=true;monthly.inputMode='decimal';enabled.type='checkbox';enabled.checked=current.enabled;why.required=true;why.minLength=5;why.maxLength=140;agree.type='checkbox';agree.required=true;
   const on=el('label',undefined,'pb-consent');on.append(enabled,el('span','Enable monthly funding from Website bank treasury'));const confirm=el('label',undefined,'pb-consent');confirm.append(agree,el('span','I confirm this monthly standing instruction.'));
   f.append(el('p','Unspent funds carry forward. Changing an already-funded month affects the next month. Top-ups and sweeps are available in Treasury Accounts.'),field('Monthly amount · DM',monthly),on,field('Reason for change',why),confirm);
   submit(f,'Save standing instruction','/api/bank/admin/standing-instructions',()=>({amount:monthly.value,enabled:enabled.checked,version:current.version,reason:why.value,confirmed:true}),()=> 'Monthly funding instruction saved.');
  }
 }catch(e){if(isActive())host.replaceChildren(el('p',e.message));}
 function submit(form,label,path,payload,success){const button=el('button',label),status=el('p');button.type='submit';status.setAttribute('role','status');form.append(button,status);let instruction=null,busy=false;
  form.onsubmit=async event=>{event.preventDefault();if(busy||!form.reportValidity())return;instruction??={...payload(),requestId:crypto.randomUUID()};busy=true;for(const control of form.elements)control.disabled=true;
   try{const result=await api.request(path,instruction);if(isActive()){status.textContent=success(result);button.textContent='Saved';}}
   catch(error){if(!isActive())return;status.textContent=error.uncertain?'The result is not confirmed. Retry this same instruction safely.':error.message;if(!error.uncertain)instruction=null;for(const control of form.elements)control.disabled=!!instruction;button.disabled=false;}
   finally{busy=false;}
  };
 }
}
