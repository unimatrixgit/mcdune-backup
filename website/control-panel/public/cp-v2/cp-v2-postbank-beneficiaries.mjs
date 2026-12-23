import {element as el,createCPV2ContentPage} from './cp-v2-page-template.mjs';
import {createUserAPI} from './cp-v2-user-api.mjs';
const number=s=>s.match(/.{1,4}/g)?.join(' ')||s;
export function mountPostbankBeneficiaries(host,{fetcher=fetch}={}){
 const controller=new AbortController(),api=createUserAPI(fetcher,controller.signal);let active=true,busy=false,version=0;
 const frame=createCPV2ContentPage({host,title:'Beneficiaries',description:'Your saved payment recipients. Saving an account never grants access to its funds.',reload:()=>void load()});
 const status=text=>{frame.status.hidden=false;frame.status.textContent=text;};
 async function load(){if(busy)return;busy=true;status('Loading saved beneficiaries…');try{const data=await api.request('/api/bank/beneficiaries');if(!active)return;render(data.beneficiaries);frame.status.hidden=true;}catch(e){if(active)status(e.message);}finally{busy=false;}}
 function render(items){
  frame.content.replaceChildren();const form=el('form',undefined,'pb-beneficiary-form'),query=el('input'),search=el('button','Find account'),results=el('div'),label=el('input'),save=el('button','Save beneficiary');let selected=null,pending=null;
  query.type='search';query.required=true;query.minLength=3;query.maxLength=80;query.placeholder='Name or full DR account number';query.setAttribute('aria-label','Find beneficiary');label.required=true;label.maxLength=80;label.placeholder='Saved name';label.setAttribute('aria-label','Saved beneficiary name');search.type='button';save.type='submit';save.disabled=true;form.append(el('h4','Add a beneficiary'),query,search,results,label,save);frame.content.append(form);
  query.oninput=()=>{version++;selected=null;results.replaceChildren();save.disabled=true;};
  search.onclick=async()=>{if(busy)return;const ticket=++version;search.disabled=true;results.textContent='Searching account register…';try{const data=await api.request('/api/bank/recipients?q='+encodeURIComponent(query.value));if(!active||ticket!==version)return;results.replaceChildren();for(const account of data.recipients){const choose=el('button',account.holder+' · '+number(account.number));choose.type='button';choose.onclick=()=>{selected=account;label.value=account.holder;save.disabled=false;results.textContent=account.holder+' · '+number(account.number);};results.append(choose);}if(!data.recipients.length)results.textContent='No active matching account was found.';}catch(e){if(active&&ticket===version)results.textContent=e.message;}finally{if(active)search.disabled=false;}};
  form.onsubmit=async event=>{event.preventDefault();if(busy||!selected||!form.reportValidity())return;pending??={requestId:crypto.randomUUID(),number:selected.number,label:label.value};busy=true;for(const n of form.querySelectorAll('input,button'))n.disabled=true;try{await api.request('/api/bank/beneficiaries/save',pending);busy=false;await load();}catch(e){if(active){status(e.message);save.disabled=false;save.textContent='Retry same save';}}finally{busy=false;}};
  const list=el('section');list.append(el('h4','Saved beneficiaries · '+items.length+' / 100'));if(!items.length)list.append(el('p','No saved beneficiaries yet.'));
  for(const item of items){const card=el('article',undefined,'pb-beneficiary-card');card.append(el('h5',item.label),el('p',item.holder),el('code',number(item.number)));if(!item.active)card.append(el('p','Account unavailable for payments.'));
   const pay=el('a','Make a transfer');pay.href='#bank/bank-transfers';if(item.active)card.append(pay);
   const remove=el('button','Remove');remove.type='button';let request=null;remove.onclick=async()=>{if(busy)return;request??={requestId:crypto.randomUUID(),beneficiaryId:item.id};busy=true;remove.disabled=true;try{await api.request('/api/bank/beneficiaries/remove',request);busy=false;await load();}catch(e){if(active){status(e.message);remove.textContent='Retry same removal';remove.disabled=false;}}finally{busy=false;}};card.append(remove);list.append(card);
  }frame.content.append(list);frame.diagnostics.textContent='Saved recipients are private to your signed-in account. Transfers recheck the beneficiary before posting.';
 }
 void load();return()=>{active=false;controller.abort();frame.root.remove();};
}
