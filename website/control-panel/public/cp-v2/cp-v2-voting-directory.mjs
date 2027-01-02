import {element as el} from './cp-v2-page-template.mjs';
import {ELECTIONS} from '../political-catalog.mjs';
export function mountVotingDirectory(host,selected=''){
 const controller=new AbortController();let active=true,page=0,serial=0,timer,busy=false;
 const filters=el('form',undefined,'campaign-filters'),search=el('input'),election=el('select'),phase=el('select'),status=el('p','Opening the candidate register…'),grid=el('div',undefined,'campaign-grid'),pages=el('nav',undefined,'campaign-pagination');
 search.type='search';search.placeholder='Search players, biographies and campaign messages';search.setAttribute('aria-label','Search candidates');
 for(const [select,label,items]of [[election,'Election',[['','All elections'],...ELECTIONS.map(e=>[e.id,e.label])]],[phase,'Election status',[['','All statuses'],['upcoming','Applications open'],['voting','Voting open'],['closed','Closed']]]]){select.setAttribute('aria-label',label);for(const[value,text]of items){const option=el('option',text);option.value=value;select.append(option);}}
 election.value=selected;status.setAttribute('role','status');filters.append(search,election,phase);host.replaceChildren(filters,status,grid,pages);
 const dialog=el('dialog',undefined,'campaign-confirm');dialog.setAttribute('aria-label','Confirm your vote');host.append(dialog);
 function card(candidate){
  const scope=ELECTIONS.find(e=>e.kind===candidate.kind&&e.faction===candidate.faction);if(!scope)return null;
  const card=el('article',undefined,'campaign-card'),portrait=el('div',undefined,'campaign-portrait'),avatar=el('img'),seal=el('img',undefined,'campaign-seal');
  avatar.src='/api/avatars/face/roster/'+encodeURIComponent(candidate.username);avatar.alt=candidate.username+' Minecraft avatar';avatar.loading='lazy';avatar.onerror=()=>{avatar.onerror=null;avatar.src='/api/avatars/fallback';};avatar.width=avatar.height=128;
  seal.src='https://www.dunerealms.com/assets/seals/'+scope.seal;seal.alt=scope.label+' seal';seal.width=seal.height=64;portrait.append(avatar,seal,el('span','Meet your candidate','campaign-kicker'));
  const body=el('div',undefined,'campaign-body'),profile=el('a',candidate.name||candidate.username);profile.href='https://www.dunerealms.com/people/'+encodeURIComponent(candidate.username);profile.target='_top';const name=el('h2');name.append(profile);
  const date=new Date(candidate.start).toLocaleDateString('en-GB',{timeZone:'UTC',dateStyle:'medium'});
  body.append(el('small',scope.chamber+' · '+date),name,el('strong',scope.label,'campaign-office'),el('p',candidate.bio||'This player has not added a public biography.','campaign-bio'));
  const history=el('a','View public office history →');history.href=profile.href+'#office-history';history.target='_top';body.append(history);
  const message=el('details',undefined,'campaign-message'),summary=el('summary','Campaign message');message.open=true;message.append(summary,el('p',candidate.motivation));body.append(message);
  const footer=el('div',undefined,'campaign-footer'),label=candidate.phase==='voting'&&candidate.round?.eligible?'Vote':candidate.phase==='upcoming'?'Voting opens at election time':'Voting closed',vote=el('button',label);vote.type='button';vote.disabled=label!=='Vote';vote.onclick=()=>confirm(candidate,scope);footer.append(el('span',candidate.publicId),vote);body.append(footer);card.append(portrait,body);return card;
 }
 async function confirm(candidate,scope){
  if(busy)return;busy=true;dialog.replaceChildren(el('h2','Vote for '+candidate.username+'?'),el('p',scope.label+' · Your submitted vote is final.'));
  const feedback=el('p','Checking your eligibility and remaining votes…'),cancel=el('button','Cancel'),submit=el('button','Confirm vote'),amount=el('input'),label=el('label','Votes');amount.type='number';amount.min='1';amount.step='1';amount.value='1';amount.setAttribute('aria-label','Number of votes');label.append(amount);submit.disabled=true;cancel.type=submit.type='button';feedback.setAttribute('role','status');dialog.append(label,feedback,cancel,submit);dialog.showModal();
  cancel.onclick=()=>dialog.close();dialog.onclose=()=>{busy=false;};let ballot,clanId=null,sequence=0;const clanSelect=el('select');clanSelect.setAttribute('aria-label','Voting clan');if(candidate.kind==='clan_delegate')dialog.insertBefore(clanSelect,label);
  async function verify(){const request=++sequence;submit.disabled=true;
  try{const response=await fetch('/api/politics/ballot/'+candidate.kind+(clanId?'?clan='+encodeURIComponent(clanId):''),{credentials:'same-origin',cache:'no-store',signal:controller.signal});const current=await response.json();if(!active||request!==sequence||!dialog.open)return;ballot=current;if(!response.ok)throw Error(ballot.message||'Could not verify your ballot.');
   if(ballot.faction!==candidate.faction||ballot.start!==candidate.start||ballot.round?.id!==candidate.round?.id||ballot.round?.status!=='open'||Date.now()<ballot.round.opensAt||Date.now()>=ballot.round.closesAt||!ballot.candidates.some(c=>c.id===candidate.id))throw Error('This candidate is outside your current eligible ballot.');
   if(candidate.kind==='clan_delegate'){clanId=ballot.clanId;clanSelect.replaceChildren();for(const clan of ballot.clans||[]){const option=el('option',clan.name);option.value=clan.id;clanSelect.append(option);}clanSelect.value=clanId||'';}
   if(ballot.remaining<1)throw Error('You have no votes remaining for this election.');amount.max=String(ballot.remaining);feedback.textContent=ballot.remaining+' vote(s) available.';submit.disabled=false;
  }catch(error){if(request===sequence)feedback.textContent=error.message;}
  }
  let requestId=crypto.randomUUID(),sending=false,payload=null;clanSelect.onchange=()=>{clanId=clanSelect.value;requestId=crypto.randomUUID();payload=null;void verify();};await verify();
  submit.onclick=async()=>{if(submit.disabled||sending)return;const votes=Number(amount.value);if(!Number.isInteger(votes)||votes<1||votes>ballot.remaining){feedback.textContent='Choose a whole number within your remaining allowance.';return;}
   sending=true;submit.disabled=true;cancel.disabled=true;amount.disabled=true;clanSelect.disabled=true;dialog.oncancel=event=>event.preventDefault();
   payload||={kind:candidate.kind,start:ballot.start,roundId:ballot.round.id,requestId,confirmed:true,allocations:[{applicationId:candidate.id,votes}]};
   try{const response=await fetch('/api/politics/ballot/'+candidate.kind+(clanId?'?clan='+encodeURIComponent(clanId):''),{method:'POST',credentials:'same-origin',headers:{'Content-Type':'application/json'},body:JSON.stringify(payload),signal:controller.signal}),result=await response.json();if(!active)return;if(!response.ok)throw Error(result.message||'Vote not accepted.');feedback.textContent='Your vote is recorded. '+result.ballot.remaining+' vote(s) remain.';submit.remove();cancel.textContent='Close';await load();}
   catch(error){feedback.textContent=error.message+' Check your ballot before retrying.';submit.textContent='Retry same submission';submit.disabled=false;}
   finally{sending=false;cancel.disabled=false;dialog.oncancel=null;}
  };
 }
 async function load(){const request=++serial;status.textContent='Loading candidates…';try{const query=new URLSearchParams({q:search.value,election:election.value,status:phase.value,page:String(page)}),response=await fetch('/api/politics/directory?'+query,{cache:'no-store',credentials:'same-origin',signal:controller.signal}),data=await response.json();if(!active||request!==serial)return;if(!response.ok)throw Error(data.message||'Directory unavailable.');grid.replaceChildren();for(const candidate of data.applications){const item=card(candidate);if(item)grid.append(item);}status.textContent=data.total?data.total+' application(s) · grouped by election, newest first.':'No applications match these filters.';pages.replaceChildren();for(const[label,delta]of [['Previous',-1],['Next',1]]){const button=el('button',label);button.type='button';button.disabled=delta<0?page===0:(page+1)*data.pageSize>=data.total;button.onclick=()=>{page+=delta;void load();};pages.append(button);}pages.append(el('span','Page '+(page+1)));}
  catch(error){if(active&&request===serial)status.textContent=error.message;}}
 filters.onsubmit=event=>{event.preventDefault();page=0;void load();};search.oninput=()=>{clearTimeout(timer);timer=setTimeout(()=>{page=0;void load();},250);};election.onchange=phase.onchange=()=>{page=0;void load();};void load();
 return()=>{active=false;clearTimeout(timer);controller.abort();if(dialog.open)dialog.close();};
}
