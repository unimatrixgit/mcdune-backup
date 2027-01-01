import {startCPAuthentication} from './cp-v2-auth.mjs';
import {element as el,createCPV2ContentPage} from './cp-v2-page-template.mjs';
import {createUserAPI} from './cp-v2-user-api.mjs';
const host=document.querySelector('#content'),url=new URL(location.href),listingId=url.searchParams.get('listing'),abort=new AbortController(),api=createUserAPI(fetch,abort.signal);
const validId=v=>/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(v||'');
const css=el('link');css.rel='stylesheet';css.href=new URL('./cp-v2-jarvis.css',import.meta.url).href;document.head.append(css);
window.addEventListener('pagehide',()=>abort.abort(),{once:true});
startCPAuthentication(async()=>{
 for(const selector of ['#portals','#sidebar','#sidebar-right','.mobile-tools']){const node=document.querySelector(selector);if(node)node.hidden=true;}
 document.querySelector('.layout').style.display='block';
 const frame=createCPV2ContentPage({host,title:'Deed purchase',description:'Acquire clan or company patronage through J.A.R.V.I.S.',reload:()=>location.reload()});frame.root.classList.add('jarvis-application');
 const back=el('a','← Return to deed offers');back.href='https://www.dunerealms.com/exchange.html?type=deeds';
 async function showStatus(id){
  const result=await api.request('/api/jarvis/deed-purchase/status?id='+encodeURIComponent(id));
  frame.content.replaceChildren(el('h2',result.complete?'Acquisition completed':result.state==='failed'?'Acquisition not completed':'Purchase reserved'),el('p',result.message),el('p','Reference: '+result.purchaseId));
  if(!result.complete&&result.state!=='failed')frame.content.append(el('p','Next bank processing: '+new Date(result.nextProcessingAt).toLocaleString()));
  const refresh=el('button','Refresh purchase status');refresh.type='button';refresh.onclick=async()=>{refresh.disabled=true;try{await showStatus(id);}catch(error){frame.status.hidden=false;frame.status.textContent=error.message;refresh.disabled=false;}};
  frame.content.append(refresh,back);frame.status.hidden=true;
 }
 try{
  const purchaseId=url.searchParams.get('purchase');if(validId(purchaseId)){await showStatus(purchaseId);return;}
  if(!validId(listingId)){frame.status.textContent='Choose a deed offer from Starport.';return;}
  const quote=await api.request('/api/jarvis/deed-purchase?listing='+encodeURIComponent(listingId));
  const card=el('section',undefined,'jarvis-listing-card'),art=el('img');art.src='https://cp.dunerealms.com/assets/organisation-deeds-'+quote.kind+'-tiers-v1.png';art.alt='';
  card.append(art,el('small','J.A.R.V.I.S. · DEED TRANSFER'),el('h2',quote.name),el('p',(quote.priceMinor/100).toFixed(2)+' DM'),el('p',quote.terms),el('p','Seller account: '+quote.recipientName+' · '+quote.recipientNumber));frame.content.append(card);frame.status.hidden=true;
  if(!quote.parents.length||!quote.accounts.length){frame.content.append(el('p','An Original or Royal organisation deed and its active payment account are required.'),back);return;}
  const form=el('form',undefined,'jarvis-form'),parentLabel=el('label','Purchasing organisation'),parent=el('select'),accountLabel=el('label','Payment account'),account=el('select');parent.required=account.required=true;
  quote.parents.forEach((p,i)=>{const option=el('option',p.name+' · '+p.kind);option.value=String(i);parent.append(option);});parentLabel.append(parent);accountLabel.append(account);
  function accounts(){const selected=quote.parents[Number(parent.value)];account.replaceChildren();for(const a of quote.accounts.filter(a=>a.entityId===selected?.entityId)){const option=el('option',a.name+' · '+a.number+' · available '+a.available+' DM');option.value=a.id;account.append(option);}send.disabled=!account.options.length;}
  const confirmation=el('label',undefined,'jarvis-confirm'),check=el('input');check.type='checkbox';check.required=true;confirmation.append(check,el('span','Confirm this price and the stated patronage terms. The organisation payment is reserved now and processed at the ordinary bank window.'));
  const send=el('button','Confirm purchase'),feedback=el('p');send.type='submit';feedback.setAttribute('role','status');form.append(parentLabel,accountLabel,confirmation,send,feedback);frame.content.append(form,back);parent.onchange=()=>{check.checked=false;accounts();};accounts();
  // Keep one immutable reference through an uncertain response; never retry a
  // different purchase automatically or silently accept a changed quote.
  const requestId=crypto.randomUUID();let input=null;
  form.onsubmit=async event=>{event.preventDefault();if(send.disabled||!form.reportValidity()||!check.checked)return;const chosen=quote.parents[Number(parent.value)];input||={listingId,revision:quote.revision,parentKind:chosen.kind,parentId:chosen.id,sourceAccount:account.value,recipientAccount:quote.recipientAccount,expectedPriceMinor:quote.priceMinor,requestId,confirmed:true};send.disabled=parent.disabled=account.disabled=check.disabled=true;feedback.textContent='Confirming your purchase…';try{const result=await api.request('/api/jarvis/deed-purchase',input);url.searchParams.set('purchase',requestId);history.replaceState(null,'',url);await showStatus(result.purchaseId);}catch(error){feedback.textContent=error.message;if(error.uncertain){send.textContent='Check the same purchase';send.disabled=false;}else{send.hidden=true;feedback.append(el('span',' Reload to review the current offer before trying again.'));}}};
 }catch(error){if(!abort.signal.aborted){frame.status.hidden=false;frame.status.textContent=error.message;frame.content.append(back);}}
});
