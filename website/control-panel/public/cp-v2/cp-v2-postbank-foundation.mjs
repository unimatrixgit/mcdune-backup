import {element as el,createCPV2ContentPage} from './cp-v2-page-template.mjs';
import {createUserAPI} from './cp-v2-user-api.mjs';
const meta={
 'bank-information':['My Details','Your client identity, banking entities and package information.'],
 'bank-overview':['My Accounts','Your personal accounts and authorised banking entities, kept clearly separate.'],
 'personal-bank':['My Products','Activate your banking entities and view the accounts in each package.']
};
export const FOUNDATION_PAGES=Object.freeze(Object.keys(meta));
const number=value=>typeof value==='string'&&/^DR\d{14}$/.test(value)?value.match(/.{4}/g).join(' '):'Not activated';
const accountNames={'102':'Current','103':'Savings','104':'Savings+','105':'Corporate current','106':'Blocked collateral','107':'Civic current','108':'Current','979':'Official current'};
function box(title){const section=el('section',undefined,'pb-box');if(title)section.append(el('h4',title));return section;}
function datum(parent,label,value){const row=el('div',undefined,'pb-datum');row.append(el('span',label),el('strong',String(value)));parent.append(row);}
const packageClass=key=>'pb-plan-'+({pb_start:'start',pb_flow:'flow',pb_pro:'pro',pb_connect:'connect',pb_scale:'scale',pb_civic:'civic',pb_public:'public'}[key]||'start');
// Original vector package marks: a shared Postbank arch with a distinct product motif.
// These are package identities, not payment-card artwork.
export function packageBrand(choice,entity=null){
 const brand=el('div',undefined,'pb-package-brand'),svg=document.createElementNS('http://www.w3.org/2000/svg','svg');svg.setAttribute('viewBox','0 0 64 64');svg.setAttribute('role','img');svg.setAttribute('aria-label',choice.name+' package logo');svg.classList.add('pb-package-logo');
 const paths={pb_pro:'M17 44h30M19 39l-3-17 10 8 6-16 6 16 10-8-3 17z',pb_start:'M23 41V27a9 9 0 0 1 18 0v14M18 45h28M32 16v-5',pb_flow:'M17 27c8-12 22 12 30 0M17 37c8-12 22 12 30 0M21 47c6-8 16 8 22 0',pb_connect:'M28 25l-5 5a7 7 0 0 0 10 10l5-5M36 39l5-5a7 7 0 0 0-10-10l-5 5M26 38l12-12',pb_scale:'M17 45h30M21 40V29h8v11M35 40V19h8v21M18 21l10-7 6 3 12-8',pb_civic:'M17 27l15-11 15 11M21 30v13M32 30v13M43 30v13M17 47h30',pb_public:'M32 15l15 6v11c0 9-8 15-15 18-7-3-15-9-15-18V21zM25 32l5 5 10-11'};
 const arch=document.createElementNS(svg.namespaceURI,'path');arch.setAttribute('d','M6 32a26 26 0 0 1 52 0M6 39v7M58 39v7');arch.setAttribute('class','pb-logo-arch');
 const motif=document.createElementNS(svg.namespaceURI,'path');motif.setAttribute('d',paths[choice.key]||paths.pb_start);svg.append(arch,motif);
 const text=el('div');text.append(el('small','IMPERIAL POSTBANK'),el('h5',entity&&entity.kind!=='person'?choice.name+' — '+entity.name:choice.name));brand.append(svg,text);return brand;
}
export function mountPostbankFoundation(host,page,{fetcher=fetch,onAccountSelected=null}={}){
 const spec=meta[page];if(!spec)throw Error('Unknown foundation page.');
 const controller=new AbortController(),api=createUserAPI(fetcher,controller.signal);let active=true,busy=false,view=null,notice=null;
 const frame=createCPV2ContentPage({host,title:spec[0],description:spec[1],reload:()=>void load()});
 async function load(){if(busy)return;busy=true;frame.reloadButton.disabled=true;frame.status.hidden=false;frame.status.textContent='Loading your current banking authority…';frame.content.replaceChildren();try{view=await api.request('/api/bank/overview');if(!active)return;render();frame.status.hidden=!notice;if(notice){frame.status.textContent=notice;notice=null;}frame.diagnostics.textContent='GET /api/bank/overview · Confirmed by the central API · '+new Date().toLocaleString('en-GB')+' · Independent bank database';}catch(error){if(active){frame.status.hidden=false;frame.status.textContent=error.message;frame.diagnostics.textContent='GET /api/bank/overview · Not confirmed · No fallback to game accounts';}}finally{busy=false;if(active)frame.reloadButton.disabled=false;}}
 function activation(entity,currentPackage=null){
  const form=el('form',undefined,'pb-activation'),choices=view.catalogue.filter(p=>p.kinds.includes(entity.kind)&&(!currentPackage||p.key!==currentPackage.key));
  const fieldset=el('fieldset',undefined,'pb-package-choices'),legend=el('legend',currentPackage?'Choose your new package':entity.kind==='person'?'Choose your personal package':'Choose your entity package');fieldset.append(legend);
  const submit=el('button',currentPackage?'Confirm package change':'Accept & Generate');submit.type='submit';submit.disabled=!entity.canActivate;
  const radios=[],comparison=el('p',undefined,'pb-change-comparison');let selected=null;
  for(const choice of choices){
   const card=el('label',undefined,'pb-choice-card '+packageClass(choice.key)),radio=el('input');radio.type='radio';radio.name='bank-package-'+entity.id;radio.value=choice.key;radio.required=true;radio.disabled=!entity.canActivate;radio.setAttribute('aria-label',choice.name+' banking package');
   const selectedText=el('span','Select package','pb-choice-state');
   const price=el('div',undefined,'pb-choice-price');price.append(el('strong',choice.monthly==='0.00'?'Free':choice.monthly),el('span',choice.monthly==='0.00'?'No monthly package fee':'DM / month'));
   const list=el('ul',undefined,'pb-choice-features');
   const features=['One current account',choice.savings?'Savings account included':choice.key==='pb_start'?'A simple everyday account':'Dedicated entity banking'];
   features.push(choice.unlimitedInstant?'Unlimited instant payments · No per-transfer fee':choice.instant?choice.instant+' instant payments per month':'Standard payments only');
   if(choice.key==='pb_pro')features.push('No transfer amount cap · Subject to available funds','3× personal borrowing ceilings · Credit review applies','180 DM / year · Base package');
   if(choice.extra)features.push('Up to '+choice.extra+' additional current '+(choice.extra===1?'account':'accounts')+' · '+choice.extraFee+' DM each / month');
   else features.push('No additional current accounts');
   for(const feature of features)list.append(el('li',feature));
   card.append(radio,selectedText,packageBrand(choice,entity),price,list);fieldset.append(card);radios.push({radio,card,selectedText,choice});
   radio.onchange=()=>{selected=choice;for(const item of radios){item.card.dataset.selected=String(item.radio.checked);item.selectedText.textContent=item.radio.checked?'Selected':'Select package';}submit.textContent=currentPackage?'Change to '+choice.name:'Accept & Generate '+choice.name;comparison.textContent=currentPackage?'Current: '+currentPackage.name+' · '+currentPackage.monthly+' DM / month. New: '+choice.name+' · '+choice.monthly+' DM / month. Difference: '+(Number(choice.monthly)-Number(currentPackage.monthly)).toFixed(2)+' DM / month. Existing account numbers, balances and history are retained.':'';};
  }
  if(radios.length===1){radios[0].radio.checked=true;radios[0].radio.onchange();}
  const intro=el('p',currentPackage?'Review your new package and confirm its monthly price. Downgrading requires a zero balance and no pending payments on products that are no longer included. Empty excluded products are made dormant; no records are deleted.':entity.kind==='person'?'Your banking starts here. Select the package that fits you.':'Activate this existing entity with its eligible package. No old balance or financial history will be imported.','pb-muted');
  const consent=el('input');consent.type='checkbox';consent.required=true;consent.disabled=!entity.canActivate;const label=el('label',undefined,'pb-consent');label.append(consent,el('span',currentPackage?'I confirm this package change and accept the new monthly price.':'I accept the selected package and its disclosed monthly price.'));
  form.append(intro,fieldset,comparison,label,submit);if(!entity.canActivate)form.append(el('p','Activation requires the entity owner or an authorised bank administrator.','pb-muted'));
  form.onsubmit=async event=>{event.preventDefault();if(busy||!form.reportValidity()||!selected)return;busy=true;submit.disabled=true;fieldset.disabled=true;consent.disabled=true;frame.status.hidden=false;frame.status.textContent=currentPackage?'Confirming your package change…':'Confirming your package and generating the banking records…';try{const payload={entityId:entity.id,packageKey:selected.key,termsVersion:view.termsVersion,accepted:true,requestId:crypto.randomUUID()};if(currentPackage){payload.packageId=currentPackage.id;payload.expectedPackageKey=currentPackage.key;await api.request('/api/bank/packages/change',payload);notice='Package changed to '+selected.name+'. Account numbers and balances have been retained.';}else await api.request('/api/bank/activate',payload);}catch(error){notice=error.uncertain?'The package operation was not confirmed. The latest records are shown below; do not repeat acceptance until these records are confirmed.':error.message+' Select your package again.';}finally{busy=false;await load();}};
  return form;
 }

 function accountOptions(entity,account){
  const details=el('details',undefined,'pb-account-options');details.append(el('summary','+ Account options'));
  const form=el('form',undefined,'pb-guard-addon pb-plan-start'),brand=packageBrand({key:'pb_public',name:'Balance Guard'});brand.classList.add('pb-guard-brand');
  const header=el('div',undefined,'pb-guard-header'),price=el('div',undefined,'pb-guard-price');price.append(el('strong','1.00 DM'),el('small','per month / selected account'));header.append(brand,price);
  const guard=el('input');guard.type='checkbox';guard.checked=Boolean(account.options.balanceGuard);guard.disabled=!entity.canPay;
  const label=el('label',undefined,'pb-guard-toggle');label.append(guard,el('span','Select Balance Guard'));
  const status=el('span',guard.checked?'Selected · activation pending':'Not selected','pb-guard-state');
  const button=el('button','Save account');button.type='submit';button.disabled=true;
  guard.onchange=()=>{button.disabled=!entity.canPay||guard.checked===Boolean(account.options.balanceGuard);status.textContent=guard.checked?'Selected · activation pending':'Not selected';};
  form.append(header,el('h5','Keep control of your balance'),el('p','A safeguard against an account debit taking you below zero and triggering the related client-wide lockdown.','pb-guard-description'),label,status,el('p','Available to configure. Protection and monthly billing are not active yet; no charge is taken now.','pb-muted'),button);
  form.onsubmit=async event=>{event.preventDefault();if(busy||!form.reportValidity()||guard.checked===Boolean(account.options.balanceGuard))return;busy=true;button.disabled=true;guard.disabled=true;frame.status.hidden=false;frame.status.textContent='Saving your account option…';try{await api.request('/api/bank/accounts/options',{accountId:account.id,balanceGuard:guard.checked,expectedBalanceGuard:Boolean(account.options.balanceGuard),termsVersion:view.termsVersion,accepted:true,requestId:crypto.randomUUID()});notice='Balance Guard preference saved. Protection and monthly billing are not active yet.';}catch(error){notice=error.message;}finally{busy=false;await load();}};
  details.append(form);return details;
 }

 function render(){
  frame.content.replaceChildren();const entities=Array.isArray(view.entities)?view.entities:[];
  if(!entities.length)frame.content.append(el('p','No personal or organisational banking entity is currently available for this account.'));
  for(const entity of entities){
   const section=box(null);
   if(entity.bankingRequirement==='clan_key')section.append(el('p','Basic clans pay claim costs from the owner’s personal current account. A clan key unlocks clan banking. Existing account history is read-only.','pb-muted'));if(entity.bankingRequirement==='company_key')section.append(el('p','Basic Companies use their owner’s personal account. A COM founding key unlocks company banking. Existing account history is read-only.','pb-muted'));if(!entity.clientNumber){if(!entity.bankingRequirement)section.append(activation(entity));frame.content.append(section);continue;}
   for(const p of entity.packages||[]){
    const packageBox=el('div',undefined,'pb-package '+packageClass(p.key));packageBox.append(packageBrand(p,entity));if(page==='personal-bank')datum(packageBox,'Monthly package price',p.monthly+' DM');section.append(packageBox);
    if(page==='personal-bank'&&entity.canActivate&&view.catalogue.some(c=>c.kinds.includes(entity.kind)&&c.key!==p.key)){
     const toggle=el('button','Change package');toggle.type='button';toggle.setAttribute('aria-expanded','false');
     const panel=el('div',undefined,'pb-change-panel');panel.hidden=true;panel.id='package-change-'+p.id;toggle.setAttribute('aria-controls',panel.id);panel.append(activation(entity,p));
     toggle.onclick=()=>{panel.hidden=!panel.hidden;toggle.setAttribute('aria-expanded',String(!panel.hidden));toggle.textContent=panel.hidden?'Change package':'Cancel package change';};section.append(toggle,panel);
    }
   }
   if(page==='personal-bank'){
    const products=el('div',undefined,'pb-product-options');
    for(const a of entity.accounts||[]){const product=el('section',undefined,'pb-product-account');product.append(el('h5',accountNames[a.type]||'Account services'),el('code',number(a.number)));if(a.options?.balanceGuardEligible)product.append(accountOptions(entity,a));else product.append(el('p',a.type==='979'?'Official accounts are excluded from Balance Guard.':'No optional services are currently available for this account.','pb-muted'));products.append(product);}
    section.append(products);frame.content.append(section);continue;
   }
   const rows=el('div',undefined,'pb-account-list');
   for(const a of entity.accounts||[]){
    const card=el('article',undefined,'pb-account pb-account-'+a.type);card.tabIndex=0;card.setAttribute('role','link');card.setAttribute('aria-label','View transactions for '+a.name);const openTransactions=()=>{if(onAccountSelected)onAccountSelected(a.id);else location.hash='bank/bank-statements/'+a.id;};card.onclick=event=>{if(event.target.closest('details,a,button,input,select,textarea,label'))return;openTransactions();};card.onkeydown=event=>{if(event.target!==card||!['Enter',' '].includes(event.key))return;event.preventDefault();openTransactions();};card.append(el('strong',accountNames[a.type]||'Bank account'),el('code',number(a.number)));
    if(['planned','dormant','closed'].includes(a.state))card.append(el('span',a.state==='planned'?'Planned service · Not available for payments':a.state==='dormant'?'Dormant · Preserved after package change':'Closed','pb-muted'));
    else card.append(el('strong',a.balance+' DM','pb-balance'),el('small','Available: '+a.available+' DM'));
    const detail=el('details'),summary=el('summary','+ Account details');detail.append(summary);datum(detail,'Account holder',entity.name);datum(detail,'Client number',entity.clientNumber);datum(detail,'Banking entity',entity.kind);datum(detail,'Access',(a.canPay??entity.canPay)?'Account operator':'Read only');if(entity.expiresAt)datum(detail,'Authority expires',new Date(entity.expiresAt).toLocaleString('en-GB'));datum(detail,'Account state',a.state);datum(detail,'Package',entity.packages.find(p=>p.id===a.packageId)?.name||'Not available');card.append(detail);if(page==='personal-bank'&&a.options?.balanceGuardEligible)card.append(accountOptions(entity,a));rows.append(card);
   }
   section.append(rows);frame.content.append(section);
  }

  if(view.billing?.state==='planned'){const billing=box('Monthly billing');billing.append(el('p',view.billing.message),el('p','Automated fee collection is a separate function; no monthly charge has been executed by this page.','pb-muted'));frame.content.append(billing);}
  if(page==='personal-bank'){const link=el('a','Manage account authorisations →');link.href='#bank/bank-authorisations';frame.content.append(link);}
 }
 void load();return()=>{active=false;controller.abort();frame.root.remove();};
}
