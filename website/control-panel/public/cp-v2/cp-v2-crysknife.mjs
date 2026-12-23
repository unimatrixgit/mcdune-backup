import {createCPV2Page,element as el} from './cp-v2-page-template.mjs';

const ASSETS='https://www.dunerealms.com/assets/';
const SEAL=ASSETS+'seals/order-crysknife-v1.png';
export function awardPayload({userId,citation,confirmed},candidates){
 if(typeof userId!=='string'||!/^[a-f0-9-]{36}$/i.test(userId)||!candidates.some(row=>row.id===userId))throw Error('Choose an eligible recipient from the current list.');
 if(typeof citation!=='string'||!citation.trim()||Array.from(citation).length>2000||citation.split(/\r?\n/).length>20||/[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]/.test(citation))throw Error('Write a citation of up to 2,000 characters and 20 lines.');
 if(confirmed!==true)throw Error('Confirm the recipient and citation before awarding this honour.');
 return {action:'award',userId,citation:citation.replaceAll('\r\n','\n').trim(),confirmed:true};
}
export function recipientPage(data){
 if(!Array.isArray(data?.recipients)||!Number.isSafeInteger(data.page)||data.page<1||!Number.isSafeInteger(data.pages)||data.pages<1||!Number.isSafeInteger(data.total)||data.total<0||data.recipients.length>9)throw Error('The honour register response could not be confirmed.');
 return {...data,recipients:data.recipients.map(row=>{
  if(typeof row.username!=='string'||!row.username)throw Error('Invalid recipient record.');
  const profile=new URL(row.profile);
  if(profile.origin!=='https://www.dunerealms.com'||!/^\/(people|memorial)\/[^/?#]+$/.test(profile.pathname)||profile.search||profile.hash||profile.username||profile.password)throw Error('Invalid recipient profile.');
  return {...row,profile:profile.href,avatar:typeof row.avatar==='string'&&/^\/api\/avatars\/roster\/[a-zA-Z0-9_-]+$/.test(row.avatar)?row.avatar:'/api/avatars/fallback'};
 })};
}
const picture=(src,alt,cls)=>{const img=el('img',undefined,cls);img.src=src;img.alt=alt;img.loading='lazy';return img;};
const button=text=>{const b=el('button',text);b.type='button';return b;};

export function mountCrysknife(host,{fetcher=fetch}={}){
 let active=true,loading=false,saving=false,uncertain=false,candidates=[],actor=null,authorised=false,page=1,serial=0;
 const controller=new AbortController();
 const status=el('p','Opening the Imperial register of honour…','cp-v2-news-status');status.setAttribute('role','status');
 const refresh=button('Refresh register'),tools=el('div',undefined,'cp-v2-company-actions');tools.append(refresh);
 const ceremony=el('section'),form=el('form',undefined,'cp-v2-order-bestow'),fields=el('fieldset');fields.disabled=true;
 form.append(el('small','A RECOGNITION THAT LASTS'),el('h4','Bestow the Crysknife'),el('p','Name the contribution. Honour the person. Preserve their story.'));
 const findLabel=el('label','Find a community member'),search=el('input');search.type='search';search.placeholder='Filter eligible non-recipients by name';findLabel.append(search);
 const recipientLabel=el('label','01 · Recipient'),select=el('select');select.name='recipient';select.required=true;recipientLabel.append(select);
 const citationLabel=el('label','02 · Honour citation'),citation=el('textarea');citation.name='citation';citation.required=true;citation.maxLength=4000;citation.rows=5;citation.placeholder='Describe their dedication and the difference they have made.';
 const count=el('small','0 / 2,000 characters · 0 / 20 lines');citationLabel.append(citation,count);
 const review=el('button','Review this honour');review.type='submit';fields.append(findLabel,recipientLabel,citationLabel,review);form.append(fields);
 const reviewBox=el('section',undefined,'cp-v2-order-review');reviewBox.hidden=true;reviewBox.setAttribute('aria-label','Review honour before awarding');
 const reviewCopy=el('div'),consent=el('input');consent.type='checkbox';const consentLabel=el('label',' Are you sure? I confirm this recipient and their honour citation.');consentLabel.prepend(consent);
 const award=button('Award the Crysknife'),edit=button('Edit citation');award.disabled=true;reviewBox.append(el('h4','The record to be inscribed'),reviewCopy,consentLabel,award,edit);form.append(reviewBox);
 const awardStatus=el('p');awardStatus.setAttribute('role','status');form.append(awardStatus);
 const access=el('p','Only unimatrix, unimatrix999, grmacken and existing members of the Order may bestow this honour. Existing recipients are excluded.','cp-v2-order-authority');
 const hall=el('section',undefined,'cp-v2-order-hall'),hallBanner=el('header');hallBanner.append(picture(SEAL,'','cp-v2-order-standard'),el('small','THE IMPERIAL REGISTER OF HONOUR'),el('h4','Hall of Fame'),el('p','The names endure. The desert remembers.'),picture(SEAL,'','cp-v2-order-standard'));
 const grid=el('div',undefined,'cp-v2-order-grid'),hallStatus=el('p'),pagination=el('nav',undefined,'cp-v2-company-actions');hallStatus.setAttribute('role','status');pagination.setAttribute('aria-label','Hall of Fame pages');hall.append(hallBanner,grid,hallStatus,pagination);
 ceremony.append(status,tools,access,form,hall);
 const heritage=el('section',undefined,'cp-v2-order-heritage'),lore=el('article'),portrait=el('figure');
 lore.append(el('small','WORDS FROM THE DEEP DESERT'),el('h4','A blade. A bond. A legacy.'),el('p','A crysknife carries the memory of the deep desert. In our Order, it stands for service: keeping faith through difficult seasons, standing beside the community, and leaving something worthy for those who follow.'),el('p','The Holy Order remembers dedication across Worldofterra, TheFlyingSmurfs, Axanar Squadron, Illuminate Assembly, YouSMP and DuneRealms. Its citation belongs to the person, and their legacy belongs to our shared history.'));
 portrait.append(picture(ASSETS+'stilgar-portrait-v1.png','Minecraft-style portrait of Stilgar'),el('blockquote','“As written!”'),el('figcaption','Stilgar · Dune: Part Two'));heritage.append(lore,portrait);
 const own=el('section',undefined,'cp-v2-order-own');
 const {root}=createCPV2Page({shellHost:host,title:'Order of the Crysknife',description:'Service remembered. A legacy inscribed in the Imperial register.',artwork:'seals/order-crysknife-v1.png',tabs:[{id:'bestow',label:'Bestow & Hall of Fame',content:ceremony,artwork:'seals/order-crysknife-v1.png'},{id:'heritage',label:'The legacy',content:heritage,artwork:'stilgar-portrait-v1.png'},{id:'my-honour',label:'My honour',content:own,artwork:'seals/order-crysknife-v1.png'}]});host.replaceChildren(root);

 async function request(path,body){
  const signal=AbortSignal.any([controller.signal,AbortSignal.timeout(20000)]);
  let response,data;
  try{response=await fetcher(path,{credentials:'same-origin',cache:'no-store',signal,...(body?{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)}:{})});data=await response.json();}
  catch(error){throw Object.assign(Error(signal.aborted?'The service did not confirm a result in time.':error.message||'The service could not be reached.'),{uncertain:!!body});}
  if(!response.ok)throw Object.assign(Error(data.message||'The honour service is unavailable.'),{uncertain:!!body&&response.status>=500});
  return data;
 }
 function controls(){refresh.disabled=loading||saving;fields.disabled=loading||saving||uncertain||!authorised||!candidates.length;award.disabled=loading||saving||uncertain||!consent.checked||reviewBox.hidden;edit.disabled=saving;}
 function closeReview(){reviewBox.hidden=true;reviewCopy.replaceChildren();consent.checked=false;controls();}
 function options(){const selected=select.value;select.replaceChildren();const empty=el('option','Choose a recipient');empty.value='';select.append(empty);for(const row of candidates.filter(row=>row.username.toLowerCase().includes(search.value.trim().toLowerCase()))){const option=el('option',row.username);option.value=row.id;select.append(option);}select.value=[...select.children].some(option=>option.value===selected)?selected:'';closeReview();}
 function renderHall(data){
  const model=recipientPage(data);page=model.page;grid.replaceChildren();pagination.replaceChildren();
  for(const member of model.recipients){const card=el('article',undefined,'cp-v2-order-recipient'),avatar=el('span',undefined,member.skin?'cp-v2-order-skin':'cp-v2-order-avatar');avatar.append(picture(member.avatar,member.username+' avatar'));if(member.skin)avatar.append(picture(member.avatar,'','cp-v2-order-hat'));const emblem=picture(SEAL,'Crysknife recipient','cp-v2-order-badge');const copy=el('div');copy.append(el('small','HOLY ORDER'),el('h5',member.username));const profile=el('a','View profile & honours →');profile.href=member.profile;copy.append(profile);card.append(avatar,emblem,copy);grid.append(card);}
  hallStatus.textContent=model.total?model.total+' honoured '+(model.total===1?'recipient':'recipients'):'The register awaits its first recipient.';
  if(model.pages>1){const previous=button('← Previous'),next=button('Next →');previous.disabled=page<=1;next.disabled=page>=model.pages;previous.onclick=()=>void load(page-1);next.onclick=()=>void load(page+1);pagination.append(previous,el('span','Page '+page+' of '+model.pages),next);}
 }
 async function load(to=page){
  if(loading||saving)return;loading=true;const token=++serial;controls();closeReview();status.textContent='Checking your authority and opening the honour register…';
  try{const session=await request('/api/auth/session');if(!active||token!==serial)return;if(!session.authenticated||!session.user)throw Error('Sign in to access the Order.');actor=session.user;
   authorised=false;form.hidden=hall.hidden=true;const authority=await request('/api/ranks/honour?access=1');if(!active||token!==serial)return;authorised=authority.canAward===true;
   if(!authorised){own.replaceChildren(el('p','Your account is not authorised to open the private Order register.'));throw Error('Only the named custodians and current members of the Order may access this register.');}
   form.hidden=hall.hidden=false;
   const results=await Promise.allSettled([request('/api/ranks/honour?candidates=1'),request('/api/ranks/honour?recipients=1&page='+to),request('/api/account/profile')]);if(!active||token!==serial)return;
   const [eligible,recipients,profile]=results;
   if(eligible.status==='fulfilled'&&Array.isArray(eligible.value.candidates)){candidates=eligible.value.candidates.filter(row=>typeof row.username==='string'&&typeof row.id==='string'&&row.id!==actor.id);options();uncertain=false;}else{candidates=[];select.replaceChildren();awardStatus.textContent=eligible.reason?.message||'Eligible recipients could not be loaded.';}
   if(recipients.status==='fulfilled'){try{renderHall(recipients.value);}catch(error){grid.replaceChildren();hallStatus.textContent=error.message;}}else{grid.replaceChildren();hallStatus.textContent=recipients.reason.message;}
   own.replaceChildren();if(profile.status==='fulfilled'){const honour=profile.value.profile?.honours?.find(row=>row.rank==='crysknife');if(honour){own.append(picture(SEAL,'Holy Order of the Crysknife seal'),el('h4',honour.title),el('p',honour.citation||'Honoured member of the Order.'));if(honour.updatedAt)own.append(el('small','Recorded '+new Date(honour.updatedAt).toLocaleDateString()));}else own.append(el('p','No Crysknife honour is recorded on your account.'));}else own.append(el('p',profile.reason.message));
   status.textContent=eligible.status==='fulfilled'&&recipients.status==='fulfilled'?'Register loaded from the current Order records.':'Some Order records could not be loaded. Refresh to retry.';
   if(!candidates.length&&eligible.status==='fulfilled')awardStatus.textContent='There are no eligible non-recipients.';
  }catch(error){if(active&&token===serial){status.textContent=error.message;candidates=[];grid.replaceChildren();}}finally{loading=false;if(active&&token===serial)controls();}
 }
 search.oninput=options;select.onchange=closeReview;citation.oninput=()=>{const text=citation.value;count.textContent=Array.from(text).length+' / 2,000 characters · '+(text?text.split(/\r?\n/).length:0)+' / 20 lines';closeReview();};
 form.onsubmit=event=>{event.preventDefault();if(fields.disabled||!form.reportValidity())return;try{const payload=awardPayload({userId:select.value,citation:citation.value,confirmed:true},candidates),recipient=candidates.find(row=>row.id===payload.userId);reviewCopy.replaceChildren(el('strong',recipient.username),el('p',payload.citation));reviewBox.hidden=false;consent.checked=false;awardStatus.textContent='Review the recipient and citation, then confirm below.';controls();}catch(error){awardStatus.textContent=error.message;}};
 consent.onchange=controls;edit.onclick=closeReview;
 award.onclick=async()=>{
  if(saving||loading||uncertain||reviewBox.hidden||!consent.checked)return;
  let payload;try{payload=awardPayload({userId:select.value,citation:citation.value,confirmed:consent.checked},candidates);}catch(error){awardStatus.textContent=error.message;return;}
  saving=true;controls();awardStatus.textContent='Recording this honour…';
  try{const result=await request('/api/ranks/honour',payload);if(result.ok!==true)throw Object.assign(Error('The award result was not confirmed.'),{uncertain:true});if(!active)return;form.reset();search.value='';saving=false;await load(1);if(active)awardStatus.textContent=(result.message||'The honour has been recorded.')+(result.nativeSyncPending?' Connected services are awaiting membership synchronisation.':'');}
  catch(error){if(active){uncertain=!!error.uncertain;awardStatus.textContent=error.message+(uncertain?' Refresh the register and check the recipient’s profile before attempting another award.':' Refresh the register before retrying.');if(!uncertain){candidates=[];closeReview();}}}
  finally{saving=false;if(active)controls();}
 };
 refresh.onclick=()=>void load();void load(1);return()=>{active=false;serial++;controller.abort();root.remove();};
}
