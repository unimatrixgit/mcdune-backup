import {element as el} from './cp-v2-page-template.mjs';
import {createUserAPI} from './cp-v2-user-api.mjs';
const names={veiled_concord:'Old Faith · Veiled Concord',muad_dib:'New Faith · Church of Muad’Dib'};
export function mountHouseFaith(host,decisionId,{fetcher=fetch}={}){
 const api=createUserAPI(fetcher),endpoint='/api/politics/house-faith',status=el('p','Reading House referendums…'),form=el('section'),ballots=el('section'),review=el('p'),confirm=el('button','Confirm'),cancel=el('button','Cancel');status.setAttribute('role','status');confirm.hidden=cancel.hidden=true;for(const b of [confirm,cancel])b.type='button';host.append(status,form,ballots,review,confirm,cancel);let pending=null,busy=false;
 function controls(){for(const b of [...form.querySelectorAll('button,select'),...ballots.querySelectorAll('button')])b.disabled=busy||!!pending;confirm.disabled=cancel.disabled=busy;}
 function prepare(payload,message){pending={...payload,confirmed:true,requestId:crypto.randomUUID()};review.textContent=message;confirm.hidden=cancel.hidden=false;controls();}
 async function load(){busy=true;controls();try{
  const data=await api.request(endpoint+'?decisionId='+encodeURIComponent(decisionId));if(!host.isConnected)return;
  status.textContent='One personal vote per verified House citizen. Voting lasts 48 hours; a majority of the recorded electorate must participate and more than half of votes must agree. Existing clan faith and earned rewards stay unchanged.';
  form.replaceChildren();if(data.canManage){form.append(el('p','Reputation '+data.levelNow+'/5. '+(data.cooldownUntil>Date.now()?'Next proposal: '+new Date(data.cooldownUntil).toLocaleString()+'.':'This House can propose once every seven days.')));
   const faith=el('select'),policy=el('select');faith.setAttribute('aria-label','Faith');policy.setAttribute('aria-label','Missionary law');for(const [key,name]of Object.entries(names)){const o=el('option',name);o.value=key;faith.append(o);}for(const [value,name]of [['prohibit','Prohibit new conversions'],['allow','Allow new conversions']]){const o=el('option',name);o.value=value;policy.append(o);}
   const b=el('button','Review referendum');b.type='button';b.disabled=!data.canPropose;b.dataset.unavailable=String(!data.canPropose);b.onclick=()=>prepare({action:'propose',decisionId,faith:faith.value,prohibited:policy.value==='prohibit'},'Open a 48-hour vote: '+policy.selectedOptions[0].textContent+' to '+names[faith.value]+'. A passed law lasts at most seven days and ends when the source mandate ends. No funds or XP are issued.');form.append(faith,policy,b);
  }
  ballots.replaceChildren(el('h4','House referendums'));for(const ballot of data.ballots){const card=el('article',undefined,'organisation-settings-card');card.append(el('h4',(ballot.prohibited?'Prohibit':'Allow')+' new conversions · '+names[ballot.faith]),el('p',ballot.state==='open'?'Closes '+new Date(ballot.closesAt).toLocaleString(): 'Result: '+ballot.result.replaceAll('_',' ')),el('p',ballot.electorate+' verified citizens in the recorded electorate'));
   if(ballot.state==='open'&&Date.now()>=ballot.closesAt)card.append(el('p','Voting has closed. The next scheduled reconciliation records the result.'));
   if(ballot.ownVote)card.append(el('p','Your vote: '+ballot.ownVote));if(ballot.tally)card.append(el('p',ballot.tally.yes+' yes · '+ballot.tally.no+' no · quorum '+ballot.tally.quorum));if(ballot.expiresAt)card.append(el('p','Law expires '+new Date(ballot.expiresAt).toLocaleString()+'. A revoked or ended mandate makes it inactive sooner.'));
   if(ballot.canVote)for(const choice of ['yes','no']){const b=el('button',choice==='yes'?'Review support':'Review opposition');b.type='button';b.onclick=()=>prepare({action:'vote',ballotId:ballot.id,choice},'Record your definitive '+choice+' vote. It does not spend candidate-election votes or change your personal voting rights.');card.append(b);}ballots.append(card);
  }if(!data.ballots.length)ballots.append(el('p','No House referendums have been recorded.'));
 }catch(e){status.textContent=e.message;}finally{busy=false;controls();for(const b of form.querySelectorAll('button[data-unavailable="true"]'))b.disabled=true;}}
 cancel.onclick=()=>{pending=null;confirm.hidden=cancel.hidden=true;review.textContent='';void load();};
 confirm.onclick=async()=>{if(!pending||busy)return;busy=true;controls();try{await api.request(endpoint,pending);pending=null;confirm.hidden=cancel.hidden=true;review.textContent='Confirmed and recorded.';}catch(e){review.textContent=e.message+(e.uncertain?' Retry this same confirmation to check its result.':'');if(!e.uncertain){pending=null;confirm.hidden=cancel.hidden=true;}}finally{busy=false;await load();}};
 void load();
}
