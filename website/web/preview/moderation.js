const root=document.querySelector('#moderation-records'),tabs=[...document.querySelectorAll('[data-records]')];let current='bans',serial=0;
const el=(tag,text,className)=>{const n=document.createElement(tag);if(text!==undefined)n.textContent=text;if(className)n.className=className;return n;};
async function load(kind){current=kind;const version=++serial;for(const tab of tabs)tab.setAttribute('aria-pressed',String(tab.dataset.records===kind));root.replaceChildren(el('p','Opening the latest '+(kind==='bans'?'bans':'appeal decisions')+'…','records-notice'));
 try{const r=await fetch('/api/public/'+kind,{cache:'no-store',signal:AbortSignal.timeout(8000)});if(!r.ok)throw Error();const data=await r.json();if(version!==serial)return;
  root.replaceChildren();for(const record of (data.bans||[]).slice(0,6)){
   const card=el('article',undefined,'record-card frame'),image=el('img');image.src='/assets/'+(kind==='bans'?'portal-ban-gate-v1.png':'portal-appeal-ledger-v1.png');image.alt='';card.append(image);
   const body=el('div'),state=record.demo?'Design example':record.appealStatus||(record.status||'Active'),badge=el('span',state,'record-state');badge.dataset.state=String(state).toLowerCase();body.append(badge,el('h2',record.player||record.player_name||'Recorded player'));
   const facts=el('dl');for(const [name,value]of [['Reason',record.reason],['Issued by',record.issuedBy||record.banned_by],['Scope',record.scope],['Duration',record.expires||record.expires_text]])if(value!=null&&value!=='')facts.append(el('dt',name),el('dd',String(value)));body.append(facts);
   const link=el('a',kind==='bans'?'View record & appeal →':'View decision →','text-link');link.href=kind==='bans'?'https://support.dunerealms.com/appeal.php?ban_id='+encodeURIComponent(record.id):'https://cp.dunerealms.com/?banId='+encodeURIComponent(record.id)+'#bans';if(record.demo){link.removeAttribute('href');link.textContent='Demonstration record · no real ban or appeal';}body.append(link);card.append(body);root.append(card);
  }
  if(!root.children.length)root.append(el('p',kind==='bans'?'No current ban records.':'No appeal decisions to display.','records-notice'));
 }catch{if(version===serial)root.replaceChildren(el('p','These records are temporarily unavailable. Please try again.','records-notice'));}}
for(const tab of tabs)tab.onclick=()=>load(tab.dataset.records);load(current);
