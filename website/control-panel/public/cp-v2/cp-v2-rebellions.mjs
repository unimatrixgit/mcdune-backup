import {createProgressionDialog} from './cp-v2-progression-dialog.mjs';
import {questChannel} from './cp-v2-quest-channels.mjs';
import {element as el,createCPV2Page} from './cp-v2-page-template.mjs';
import {createUserAPI} from './cp-v2-user-api.mjs';
import {warSummary} from './cp-v2-war-summary.mjs';
const endpoint='/api/clans/decisions/rebellion';
const money=n=>new Intl.NumberFormat('en-GB',{maximumFractionDigits:2}).format(n/100)+' DM';
const date=n=>new Date(n).toLocaleString('en-GB');

// The browser declares intent. Only a registered game producer can attest victory.
export function mountClanRebellions(host,{fetcher=fetch,clanId=null,embedded=false,view='decisions',onDecisions=null}={}){
 const controller=new AbortController(),api=createUserAPI(fetcher,controller.signal);let active=true,busy=false;
 const decisions=el('div'),journal=el('div'),status=el('p','Reading your clan decisions…');status.setAttribute('role','status');
 const {root}=embedded?{root:el('section',undefined,'rebellion-workspace')}:createCPV2Page({title:'Clan decisions',description:'Declare open rebellion. Capture the incumbent main-clan Home Block to claim the remaining office term.',artwork:'nav-clan-v2.webp',shellHost:host,tabs:[{id:'rebellion-decisions',label:'Open rebellion',content:decisions},{id:'rebellion-journal',label:'Quest journal',content:journal}]});
 const css=el('link');css.rel='stylesheet';css.href=new URL('./cp-v2-rebellions.css',import.meta.url).href;
 const refresh=el('button','Refresh decisions');refresh.type='button';if(embedded)root.append(view==='decisions'?decisions:journal);root.prepend(css,status);root.append(refresh);host.replaceChildren(root);
 const dossier=createProgressionDialog(root);
 async function write(body){if(busy)return;busy=true;root.setAttribute('aria-busy','true');for(const b of root.querySelectorAll('button'))b.disabled=true;try{await api.request(endpoint,body);if(active)await load();}catch(error){if(active){status.textContent=error.message+(error.uncertain?' Refresh the journal before submitting again.':'');dossier.message(status.textContent);}}finally{busy=false;if(active){root.removeAttribute('aria-busy');for(const b of root.querySelectorAll('button'))b.disabled=b.dataset.denied==='true';}}}
 function decorate(card,definition){card.dataset.channel=questChannel(definition.executionRequirements);const copy=el('div',undefined,'rebellion-copy');copy.append(...card.childNodes);const art=el('img',undefined,'rebellion-art');art.src='https://www.dunerealms.com/assets/'+(definition.art||'nav-clan-v2.webp');art.alt='';art.loading='lazy';card.replaceChildren(art,copy);return dossier.card(card,{title:definition.title,art:art.src,summary:view==='decisions'?'View decision':'View quest',channel:card.dataset.channel});}
 function render(data){dossier.close();
  decisions.replaceChildren(warSummary(data.quests));journal.replaceChildren(warSummary(data.quests));if(data.firstSuccessBonusAvailable){for(const pane of [decisions,journal])pane.append(el('p','IGNITE THE REALM · The first successful rebellion earns its normal reward plus 5× extra, once across the realm.','rebellion-inaugural'));}
  const notice=el('p','Declare rebellion at any time. Capture the incumbent Home Block to take office. If office forces capture your clan Home Block, your clan can be brought under that office.','rebellion-notice');decisions.append(notice);
  const grid=el('div',undefined,'rebellion-grid');decisions.append(grid);
  for(const choice of data.choices){
   const card=el('article',undefined,'rebellion-card'),heading=el('h3',choice.title);card.append(heading,el('p','Capture the incumbent main-clan Home Block in open rebellion.'));
   const facts=el('dl');for(const [label,value]of [['Reputation',choice.reward.reputationXP.toLocaleString('en-GB')+' XP'],['Clan reward',money(choice.reward.amountMinor)],['Reward limit','Once per office, clan and season']])facts.append(el('dt',label),el('dd',value));card.append(facts);
   if(!choice.eligible){card.append(el('p',choice.reason,'rebellion-unavailable'));if(choice.cooldownUntil)card.append(el('p','Next rebellion: '+date(choice.cooldownUntil)));const denied=el('button','Declare open rebellion');denied.type='button';denied.disabled=true;denied.dataset.denied='true';card.append(denied);grid.append(decorate(card,choice));continue;}
   const target=choice.target;
   // Service returns the pinned target as an object on eligible choices.
   card.append(el('p','Target: '+target.defenderName),el('p','Office term ends '+date(target.expiresAt)));
   const open=data.quests.some(q=>q.officeKey===choice.officeKey&&q.sourceTermId===target.sourceTermId&&q.state==='issued'&&q.expiresAt>Date.now());
   if(open){card.append(el('p','A rebellion quest is already open for this office.'));grid.append(decorate(card,choice));continue;}
   const form=el('form'),label=el('label'),confirm=el('input'),submit=el('button','Declare open rebellion');confirm.type='checkbox';confirm.required=true;label.append(confirm,document.createTextNode(' I confirm this clan decision and the current target.'));submit.type='submit';form.append(label,submit);let requestId=crypto.randomUUID();
   form.onsubmit=e=>{e.preventDefault();if(confirm.checked)void write({action:'declare',clanId:data.clanId,officeKey:choice.officeKey,expectedTermId:target.sourceTermId,expectedHomeBlockId:target.homeBlockId,requestId,confirmed:true});};card.append(form);grid.append(decorate(card,choice));
  }
  if(embedded&&view==='missions')for(const choice of data.choices){if(data.quests.some(q=>q.officeKey===choice.officeKey&&q.sourceTermId===choice.target?.sourceTermId&&['issued','defeat-recorded'].includes(q.state)))continue;const card=el('article',undefined,'rebellion-card');card.append(el('small','CLAN MISSION · REPUTATION'),el('h3',choice.title),el('p','Capture the incumbent Home Block. Victory grants the office; defeat can place your clan under that office.'),el('p','Not started · '+choice.reward.reputationXP.toLocaleString('en-GB')+' Reputation XP · '+money(choice.reward.amountMinor)));if(choice.counterChallengeOf)card.append(el('p','Counterchallenge · Double reward'));if(choice.reason)card.append(el('p',choice.reason));const open=el('button','Open clan decisions');open.type='button';open.onclick=()=>onDecisions?.();card.append(open);journal.append(decorate(card,choice));}
  const visibleQuests=view==='history'?data.quests.filter(q=>q.state!=='issued'):data.quests;if(!visibleQuests.length&&!(embedded&&view==='missions'&&data.choices.length))journal.append(el('p','No rebellion quests have been declared.'));
  for(const quest of visibleQuests){const card=el('article',undefined,'rebellion-card');card.append(el('h3',quest.quest.title),el('p','Target: '+quest.defenderName),el('p','State: '+quest.state),el('p','Declared '+date(quest.declaredAt)),el('p','Office term ends '+date(quest.expiresAt)));card.append(el('p',(quest.receipt?.reputationXP??quest.quest.reward.reputationXP).toLocaleString('en-GB')+' Reputation XP · '+money(quest.receipt?.amountMinor??quest.quest.reward.amountMinor)));if(quest.receipt?.firstSuccessBonus)card.append(el('strong','First successful rebellion · 6× original reward'));if(quest.counterChallengeOf)card.append(el('p','Counterchallenge · Double reward'));if(quest.receipt)card.append(el('p',quest.receipt.outcome==='defender-victory'?'Defeated · Clan brought under '+quest.officeKey:'Office transferred · Reward: '+quest.receipt.rewardState));else if(quest.pendingDefeat)card.append(el('p','Your Home Block was captured. The office holder may take control of the clan.'));else if(quest.state==='issued'&&data.canDeclare!==false){const cancel=el('button','Withdraw rebellion');cancel.type='button';cancel.onclick=()=>void write({action:'cancel',questKeyId:quest.keyId});card.append(cancel);}const progress=el('progress');progress.max=1;progress.value=quest.receipt?1:0;progress.setAttribute('aria-label','Verified rebellion progress');card.append(el('p','Objective: capture '+quest.defenderName+' Home Block.'),progress,el('p',quest.receipt?'Verified result recorded.':'Waiting for verified Minecraft capture evidence.'));journal.append(decorate(card,quest.quest));}
  status.textContent='Clan decisions are up to date. DM rewards require a funded quest account and ordinary bank processing.';
 }
 async function load(){refresh.disabled=true;try{const data=await api.request(endpoint+(clanId?'?clanId='+encodeURIComponent(clanId):''));if(active)render(data);}catch(error){if(active){status.textContent=error.message;dossier.message(status.textContent);}}finally{if(active)refresh.disabled=false;}}
 refresh.onclick=()=>{if(!busy)void load();};void load();return()=>{active=false;dossier.dispose();controller.abort();root.remove();};
}

export function mountOfficeRebellionDecisions(host,{fetcher=fetch,officeKey=null}={}){
 const controller=new AbortController(),api=createUserAPI(fetcher,controller.signal),root=el('section',undefined,'rebellion-workspace'),css=el('link'),status=el('p','Reading verified House challenges…'),cards=el('div',undefined,'rebellion-grid');let active=true,busy=false;
 css.rel='stylesheet';css.href=new URL('./cp-v2-rebellions.css',import.meta.url).href;status.setAttribute('role','status');root.append(css,el('h3','Rebellion victories'),status,cards);host.replaceChildren(root);
 const dossier=createProgressionDialog(root);
 async function load(){try{
  const data=await api.request('/api/politics/decisions/rebellion'+(officeKey?'?officeKey='+encodeURIComponent(officeKey):''));if(!active)return;dossier.close();cards.replaceChildren();
  for(const quest of data.decisions){const card=el('article',undefined,'rebellion-card'),art=el('img',undefined,'rebellion-art'),copy=el('div',undefined,'rebellion-copy');card.dataset.channel=questChannel(quest.quest.executionRequirements);art.src='https://www.dunerealms.com/assets/'+quest.quest.art;art.alt='';copy.append(el('small','VERIFIED DEFENDER VICTORY'),el('h3','Take control of '+quest.attackerName),el('p','Your forces captured the rebelling clan’s Home Block. Bring this clan under the '+quest.officeKey+' office. Its local leader and roster remain in place.'));
   const form=el('form'),confirm=el('input'),label=el('label'),button=el('button','Bring clan under this office');confirm.type='checkbox';confirm.required=true;label.append(confirm,document.createTextNode(' I confirm this decision for the office.'));button.type='submit';form.append(label,button);const requestId=crypto.randomUUID();
   form.onsubmit=async e=>{e.preventDefault();if(busy||!confirm.checked)return;busy=true;button.disabled=true;try{await api.request('/api/politics/decisions/rebellion',{action:'claim-defeated-clan',evidenceKeyId:quest.pendingDefeat.evidenceKeyId,requestId,confirmed:true});if(active)await load();}catch(error){if(active)status.textContent=error.message;}finally{busy=false;if(active)button.disabled=false;}};
   copy.append(form);card.append(art,copy);cards.append(dossier.card(card,{title:'Take control of '+quest.attackerName,art:art.src,summary:'View verified defender victory',channel:card.dataset.channel}));
  }
  status.textContent=data.decisions.length?'Only verified victories for your current office are shown.':'No defeated rebel clans await your decision.';
 }catch(error){if(active)status.textContent=error.message;}}
 void load();return()=>{active=false;dossier.dispose();controller.abort();root.remove();};
}
