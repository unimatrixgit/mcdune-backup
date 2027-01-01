import {element as el} from './cp-v2-page-template.mjs';
const money=v=>{const n=BigInt(v);return(n/100n)+'.'+String(n%100n).padStart(2,'0')+' DM';};
export function createHomeRelocationControl({request,kind,id:initialId,onApplied}){
 let id=initialId;
 const root=el('details',undefined,'claims-card claims-reference');root.hidden=true;root.append(el('summary','Move Home Block'));
 const text=el('p','Moving releases the old estate. Your charter, members, accounts and history stay with the organisation. The fee is 10% of its treasury; Basic uses the owner’s personal accounts.');
 const world=el('select'),account=el('select'),worldLabel=el('label','Destination world'),accountLabel=el('label','Pay from'),review=el('button','Review relocation'),confirm=el('input'),consent=el('label'),submit=el('button','Confirm relocation'),status=el('p');
 worldLabel.append(world);accountLabel.append(account);confirm.type='checkbox';consent.append(confirm,el('span','Pay the quoted fee and release the old estate.'));submit.disabled=true;accountLabel.hidden=true;consent.hidden=true;submit.hidden=true;status.setAttribute('role','status');root.append(text,worldLabel,review,accountLabel,consent,submit,status);
 let quote=null,busy=false,requestId=crypto.randomUUID();const query=()=>'/api/v1/claims/home-relocation?'+new URLSearchParams({kind,id,...(world.value?{worldKey:world.value}:{})});
 const pending=q=>q.phase==='cleanup'?'The old server is releasing the estate. Refresh this quote to check progress.':'The old estate has been released. Travel to the destination world and use Set Home Block in the organisation menu.';
 function reset(){quote=null;requestId=crypto.randomUUID();confirm.checked=false;submit.disabled=true;submit.hidden=true;consent.hidden=true;accountLabel.hidden=true;status.textContent='';}
 world.onchange=reset;account.onchange=()=>{confirm.checked=false;submit.disabled=true;};confirm.onchange=()=>{submit.disabled=busy||!confirm.checked||!account.value;};
 review.onclick=async()=>{if(busy)return;busy=true;review.disabled=true;reset();try{
  const q=await request(query());if(q.pending){status.textContent=pending(q);return;}
  quote=q;world.replaceChildren();for(const w of q.worlds){const option=el('option',w.name);option.value=w.key;option.selected=w.key===q.worldKey;world.append(option);}world.disabled=kind==='clan';
  account.replaceChildren();for(const a of q.accounts){const option=el('option',a.name+' · '+a.number+' · '+money(a.availableMinor));option.value=a.id;account.append(option);}
  status.textContent=q.fromWorld+' → '+q.worldName+' · '+money(q.feeMinor)+' from '+q.funding+'.';accountLabel.hidden=false;consent.hidden=false;submit.hidden=false;
 }catch(e){status.textContent=e.message;}finally{busy=false;review.disabled=false;}};
 submit.onclick=async()=>{if(busy||!quote||!confirm.checked)return;busy=true;submit.disabled=true;review.disabled=true;try{
  const result=await request('/api/v1/claims/home-relocation',{kind,id,worldKey:quote.worldKey,requestId,quoteHash:quote.quoteHash,sourceAccount:account.value,confirmed:true});status.textContent=pending(result);quote=null;consent.hidden=true;accountLabel.hidden=true;submit.hidden=true;await onApplied?.();
 }catch(e){status.textContent=e.message;}finally{busy=false;review.disabled=false;submit.disabled=!confirm.checked;}};
 return{root,setState(data){const resolved=data[kind]?.id;if(resolved&&id!==resolved){id=resolved;reset();}root.hidden=!id||!['clan','company'].includes(kind)||data.canUpgrade!==true;if(!world.options.length)for(const w of data.worlds||[]){const option=el('option',w.name);option.value=w.key;world.append(option);}if(kind==='clan')worldLabel.hidden=true;}};
}
