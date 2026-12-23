import {questGuidance,questVerification} from './cp-v2-quest-guidance.mjs';
import {createProgressionDialog} from './cp-v2-progression-dialog.mjs';
import {STARTER_REPAIR_PARTS,STARTER_KIT_POLICY} from '../starter-kit-policy.mjs';
import {questArtwork,questChannel} from './cp-v2-quest-channels.mjs';
import {renderProgressionHistory} from './cp-v2-progression-history.mjs';
import {element as el} from './cp-v2-page-template.mjs';
import {MISSION_BRANCHES} from './cp-v2-progression-catalogue.mjs';
import {categoryFor,categoryHero,groupBranches,orderChapters} from './cp-v2-quest-categories.mjs';
import {advanceTracked,buildJournal,combineJournalData,completions,JOURNAL_LANES,journalId,nextInArc,pickSelection} from './cp-v2-mission-journal-model.mjs';
import {renderMissionJournal} from './cp-v2-mission-journal.mjs';

const art='https://www.dunerealms.com/assets/';
const labels={claimed:'Reward claimed',completed:'Ready to claim',active:'In progress','not-started':'Not started'};
const branches=[...MISSION_BRANCHES.filter(b=>b.id!=='discoveries'),{id:'acquisitions',title:'Acquisitions'}];
const button=(text,fn)=>{const b=el('button',text);b.type='button';b.onclick=fn;return b;};
const image=file=>{const img=el('img');img.src=art+file;img.alt='';img.loading='lazy';return img;};
const date=n=>new Date(n).toLocaleString(undefined,{dateStyle:'medium',timeStyle:'short'});

// The server supplies all state, eligibility and rewards. The browser sends only
// the selected definition and its displayed revision, never XP or counters.
export function mountPersonalProgression(host,{view='missions',fetcher=fetch,apiBase='/api/progression',onData=()=>{},onBranches=()=>{},externalBranches=false,onCareerNavigate=null,initialBranch='a',allowedBranches=null,artwork=null,journal=true,combined=false,preferredLane=null}={}){
 const controller=new AbortController(),status=el('p','Opening your mission journal…','progression-notice'),body=el('div');
 status.setAttribute('role','status');host.replaceChildren(status,body);
 let active=true,data=null,branch=initialBranch,selected=null,busy=false,uncertain=false,page=1,loadSequence=0,connectorObserver=null;
 let requestedLane=combined&&Object.hasOwn(JOURNAL_LANES,preferredLane)?preferredLane:null,loadNotice='';
 let requestedArc=typeof initialBranch==='string'&&initialBranch!=='a'?initialBranch:null;
 const journalMode=journal!==false&&view==='missions';
 if(journalMode&&!document.querySelector('link[data-mission-journal]')){const link=el('link');link.rel='stylesheet';link.href=new URL('./cp-v2-mission-journal.css',import.meta.url).href;link.dataset.missionJournal='true';document.head.append(link);}
 const trackKey=()=>'dunerealms.tracked-mission:'+(combined?'combined':data?.xpType==='pol'?'pol':'personal');let tracked=null,trackedLoaded=false,lastJournal=null,lastData=null,banners=[];
 const rememberTrack=id=>{tracked=id;try{if(id)localStorage.setItem(trackKey(),id);else localStorage.removeItem(trackKey());const q=combined&&data?.quests.find(row=>row.id===id);if(q)localStorage.setItem('dunerealms.tracked-mission:'+q.lane,q.definitionId);}catch{}try{window.dispatchEvent(new CustomEvent('dunerealms:tracked-mission'));}catch{}};
 const track=id=>{rememberTrack(id);render();};
 let detailOpen=false;const dossier=createProgressionDialog(host,{onClose:()=>{detailOpen=false;if(journalMode&&active)render();}});
 const requestIds=new Map();
 async function api(path,options={},base=apiBase){
  const response=await fetcher(base+path,{credentials:'same-origin',cache:'no-store',signal:controller.signal,...options});
  const value=await response.json();if(!response.ok)throw Error(value.message||'The journal could not be loaded.');return value;
 }
 function message(text){if(active){status.hidden=false;status.textContent=text;}}
 async function load(){
  const sequence=++loadSequence;
  try{
   if(combined){
    const lanes=Object.keys(JOURNAL_LANES);
    const settled=await Promise.allSettled(lanes.map(lane=>api('',{},JOURNAL_LANES[lane].endpoint)));
    if(!active||sequence!==loadSequence)return;
    const available=[],unavailable=[];
    settled.forEach((result,index)=>{
     const lane=lanes[index];
     if(result.status==='fulfilled'){available.push([lane,result.value]);onData(result.value,lane);}
     else unavailable.push(JOURNAL_LANES[lane].label);
    });
    if(!available.length)throw Error('The mission journal could not be loaded.');
    loadNotice=unavailable.length?unavailable.join(' and ')+' missions are temporarily unavailable.':'';
    data=combineJournalData(available);uncertain=false;requestIds.clear();render();
    if(data.state!=='active')message(loadNotice||'The next season has not opened yet.');else status.hidden=true;
    return;
   }
   const fresh=await api(view==='history'?'/history?page='+page:'');if(!active||sequence!==loadSequence)return;
   data=allowedBranches&&Array.isArray(fresh.quests)?{...fresh,quests:fresh.quests.filter(q=>allowedBranches.includes(q.branch)),branches:fresh.branches?.filter(b=>allowedBranches.includes(b.id))}:fresh;uncertain=false;requestIds.clear();if(view!=='history')onData(fresh);render();
   message(view==='history'?'Your recorded J.A.R.V.I.S. activity.':data.state==='active'?'Only verified objectives can be claimed. Unconnected gameplay objectives remain pending.':'The next season has not opened yet.');status.hidden=data.state==='active'||view==='history';
  }catch(error){if(!active||sequence!==loadSequence)return;message(error.message);body.replaceChildren(button('Reload journal',load));}
 }
 async function act(row){
  if(busy||uncertain||!active)return;busy=true;render();
  const claim=row.canClaim,path=claim?'/claim':'/start';
  const id=requestIds.get(row.id)||crypto.randomUUID();requestIds.set(row.id,id);
  const definitionId=row.definitionId??row.id;
  const payload=claim?{definitionId,revision:row.revision,requestId:id,confirmed:true}:{definitionId,confirmed:true};
  try{const result=await api(path,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(payload)},combined?JOURNAL_LANES[row.lane].endpoint:apiBase);if(claim&&typeof result.nextQuestId==='string')selected=combined?journalId(row.lane,result.nextQuestId):result.nextQuestId;await load();}
  catch(error){if(active){uncertain=true;message(error.message+' Reload the journal to confirm the recorded result.');}}
  finally{busy=false;if(active)render();}
 }
 function render(){
  connectorObserver?.disconnect();
  body.replaceChildren();if(!data)return;
  if(!journalMode){const reload=button('Reload journal',load);reload.className='progression-reload';reload.disabled=busy;body.append(reload);}
  if(view==='history'){renderProgressionHistory(body,data,{page,busy,onPrevious:()=>{page--;load();},onNext:()=>{page++;load();}});return;}
  if(data.state!=='active')return;
  if(journalMode&&!detailOpen){
   if(!trackedLoaded){trackedLoaded=true;try{tracked=localStorage.getItem(trackKey());}catch{tracked=null;}}
   const model=buildJournal(data);
   if(requestedArc!==null){const scope=requestedArc;requestedArc=null;const [type,lane,category]=scope.split(':');const choices=model.all.filter(q=>type==='category'?category?categoryFor(q.branch).id===category&&q.lane===lane:categoryFor(q.branch).id===lane:q.branch===scope);if(choices.length)selected=pickSelection({all:choices},{tracked});}
   if(data!==lastData){banners=completions(lastJournal,model);lastData=data;lastJournal=model;const next=advanceTracked(model,tracked);if(next!==tracked)rememberTrack(next);}
   if(requestedLane){const choices=model.all.filter(q=>q.lane===requestedLane);requestedLane=null;if(!selected&&choices.length)selected=pickSelection({all:choices});}
   selected=pickSelection(model,{preferred:selected,tracked});
   branch=model.all.find(q=>q.id===selected)?.branch||branch;
   const stats=el('div',undefined,'progression-stats');
   const profiles=combined?data.profiles:[{lane:data.xpType==='pol'?'pol':'personal',profile:data.profile,season:data.season}];
   for(const {lane,profile,season} of profiles)if(profile&&season)stats.append(el('strong',JOURNAL_LANES[lane].label+' level '+profile.level+(season.levelCap===null?' · uncapped':' / '+season.levelCap)));
   body.append(stats);
   onBranches(model.arcs.map(a=>({id:a.id,title:a.title,lane:a.lane})),branch);
   renderMissionJournal(body,{journal:model,selected,tracked,banners,busy,xpType:data.xpType,notice:uncertain?status.textContent:loadNotice},{onSelect:id=>{selected=id;banners=[];render();body.querySelector?.('.mj-detail')?.scrollIntoView?.({block:'nearest'});},onTrack:track,onSteps:row=>{branch=row.branch;selected=row.id;detailOpen=true;render();},onAct:row=>{const arcNext=()=>nextInArc(buildJournal(data),row.id);act(row).then(()=>{if(!selected||selected===row.id)selected=arcNext()||selected;if(active)render();});}});
   return;
  }
  const shown=combined?data.profiles.find(p=>p.lane===data.quests.find(q=>q.id===selected)?.lane)??data.profiles[0]:data;
  const stats=el('div',undefined,'progression-stats');stats.append(el('strong',((shown.lane??data.xpType)==='pol'?'Reputation level ':'Personal level ')+shown.profile.level+(shown.season.levelCap===null?' · uncapped':' / '+shown.season.levelCap)),el('span',shown.profile.effectiveXP.toLocaleString()+((shown.lane??data.xpType)==='pol'?' reputation':' seasonal XP')),el('span','Season ends '+date(shown.season.endsAt)));
  const progress=el('progress');progress.max=shown.season.levelCap;progress.value=shown.profile.level;progress.setAttribute('aria-label','Season level');if(shown.season.levelCap!==null)stats.append(progress);body.append(stats);
  if(data.affiliations?.length){const affiliation=el('aside',undefined,'progression-intro');affiliation.append(el('strong','The Unmarked Caravan'),el('p','Your smuggler clan and company affiliations are secondary. Your ordinary affiliations stay in place.'));body.append(affiliation);}
  const select=el('select');select.setAttribute('aria-label','Mission branch');
  const availableBranches=(data.branches||branches).filter(b=>data.quests.some(q=>q.branch===b.id));const stepBranches=combined?availableBranches.filter(b=>b.lane===shown.lane):availableBranches;for(const group of groupBranches(stepBranches)){const option=el('option',group.category.title);option.value=group.category.id;select.append(option);}
  if(!data.quests.some(q=>q.branch===branch))branch=data.quests[0]?.branch;
  select.value=categoryFor(branch).id;select.onchange=()=>{branch=data.quests.find(q=>categoryFor(q.branch).id===select.value&&(!combined||q.lane===shown.lane))?.branch||branch;selected=null;render();};onBranches(availableBranches,branch);body.append(categoryHero(categoryFor(branch),el));if(!externalBranches)body.append(select);
  if(branch==='e'&&typeof onCareerNavigate==='function'){const careers=el('section',undefined,'progression-toolbar');careers.append(el('h3','Reputation careers'),button('Official Spice Harvesting',()=>onCareerNavigate('spice-harvesting')),button('Smuggling Jobs',()=>onCareerNavigate('smugglers')),button('Bounty Jobs',()=>onCareerNavigate('bounty-jobs')));body.append(careers);}
  const rows=orderChapters(data.quests.filter(q=>categoryFor(q.branch).id===categoryFor(branch).id&&(!combined||q.lane===shown.lane))).map(q=>({...q,channel:questChannel(q.executionRequirements)}));selected=rows.find(q=>q.id===selected)?.id||null;
  const layout=el('div',undefined,'progression-layout'),tree=el('div',undefined,'progression-tree');tree.setAttribute('aria-label','Mission tree');
  for(const row of rows){const card=button('',()=>{selected=row.id;detailOpen=true;render();});card.className='progression-mission';card.dataset.missionId=row.id;card.dataset.channel=row.channel==='website'?'website':'shared';card.setAttribute('aria-pressed',String(row.id===selected));card.setAttribute('aria-haspopup','dialog');card.append(image(artwork||questArtwork(row.channel)),el('strong',row.title),el('span',labels[row.state]||'Awaiting verification','progression-badge'));tree.append(card);}
  layout.append(tree);const row=rows.find(q=>q.id===selected);
  if(row&&detailOpen){const pane=el('aside',undefined,'progression-detail');pane.setAttribute('aria-label','Selected mission');pane.append(image(artwork||questArtwork(row.channel)),el('small',row.definitionId??row.id),el('h3',row.title),el('small',row.channel==='website'?'Website quest':'Website / Minecraft quest'));
   if(uncertain){const feedback=el('p',status.textContent,'progression-notice');feedback.setAttribute('role','alert');pane.append(feedback);}const guide=questGuidance(row);pane.append(el('h4','How to complete'),el('p',guide.objective),el('h4','Where'),el('p',guide.where));if(guide.connected===false&&row.state!=='claimed')pane.append(el('p',guide.verification,'progression-notice'));if(row.issuerName)pane.append(el('small','Questgiver · '+row.issuerName));if(row.recipe){pane.append(el('h4','Recipe · '+row.recipe.world));const table=el('table',undefined,'progression-recipe');table.setAttribute('aria-label','Elytra crafting recipe');for(const cells of row.recipe.grid){const tr=el('tr');for(const cell of cells)tr.append(el('td',cell));table.append(tr);}pane.append(table,el('p','Very Rare · MK XI · Craft on Arrakis'));}
   const source=row.verificationSource??data.sources?.sources?.find(s=>s.metrics?.includes(row.metric));
   const quantity=value=>row.metric?.endsWith('-minor')?(value/100).toLocaleString(undefined,{minimumFractionDigits:2,maximumFractionDigits:2})+' DM':value.toLocaleString();
   const dl=el('dl');for(const [label,value]of [['Progress',quantity(row.progress)+' / '+quantity(row.target)],['Status',labels[row.state]||'Awaiting verification'],['Verification',questVerification(row,source)],[(row.lane??data.xpType)==='pol'?'Reputation':'XP',row.xp===null?'Not configured':String(row.xp)],['Participation',row.optional?'Optional':'Required']])dl.append(el('dt',label),el('dd',value));if(Number.isSafeInteger(row.personalXP))dl.append(el('dt','Base Personal XP'),el('dd',String(row.personalXP)));if(Number.isSafeInteger(row.baseDMMinor))dl.append(el('dt','Base funded reward'),el('dd',(row.baseDMMinor/100).toLocaleString(undefined,{minimumFractionDigits:2,maximumFractionDigits:2})+' DM'));pane.append(dl);
   if(row.title==='Repair Your Starter Kit'){const parts=el('div',undefined,'progression-repair');for(const item of STARTER_REPAIR_PARTS){const part=el('figure');part.append(image(item.art),el('figcaption',item.name+' × '+item.quantity));parts.append(part);}pane.append(el('p','Your '+STARTER_KIT_POLICY.tier+' faction kit starts with '+STARTER_KIT_POLICY.remainingDurabilityBps/100+'% durability. Collect all four parts and return that damaged kit to receive one intact replacement. Verified Minecraft collection and surrender are required.'),parts);}
   if(row.branch==='acquisitions')pane.append(el('p','Settled purchases and clan submissions or conquests count. Founding an organisation does not count.'));
   if(row.cooldownUntil>Date.now())pane.append(el('p','Next available: '+date(row.cooldownUntil),'progression-notice'));const action=button(row.cooldownUntil>Date.now()?'Cooldown active':row.state==='claimed'?'Reward claimed':row.canClaim?'Claim reward':row.state==='active'?'Awaiting verified progress':row.canStart?'Start mission':'Complete the previous mission',()=>act(row));action.disabled=busy||uncertain||row.state==='claimed'||!row.canClaim&&(!row.canStart||row.state==='active');pane.append(action);
   if(row.keyId)pane.append(el('small','J.A.R.V.I.S. reference: '+row.keyId));dossier.show(pane,{title:row.title,channel:row.channel,returnFocus:()=>[...tree.querySelectorAll('[data-mission-id]')].find(card=>card.dataset.missionId===row.id)});
  }else dossier.close();body.append(layout);
  const svg=document.createElementNS('http://www.w3.org/2000/svg','svg');svg.classList.add('progression-connectors');svg.setAttribute('aria-hidden','true');tree.prepend(svg);
  const connect=()=>{if(!active||!tree.isConnected)return;const box=tree.getBoundingClientRect();svg.setAttribute('viewBox','0 0 '+box.width+' '+box.height);svg.replaceChildren();const cards=new Map([...tree.querySelectorAll('[data-mission-id]')].map(n=>[n.dataset.missionId,n]));for(const row of rows)for(const dependency of row.requires||[]){if(!cards.has(dependency))continue;const a=cards.get(dependency).getBoundingClientRect(),b=cards.get(row.id).getBoundingClientRect(),line=document.createElementNS(svg.namespaceURI,'path'),sameRow=Math.abs(a.top-b.top)<5,x1=(sameRow?a.right:a.left+a.width/2)-box.left,y1=(sameRow?a.top+a.height/2:a.bottom)-box.top,x2=(sameRow?b.left:b.left+b.width/2)-box.left,y2=(sameRow?b.top+b.height/2:b.top)-box.top;line.setAttribute('d',sameRow?`M ${x1} ${y1} H ${x2}`:`M ${x1} ${y1} V ${y1+14} H ${x2} V ${y2}`);svg.append(line);}};
  connectorObserver=new ResizeObserver(connect);connectorObserver.observe(tree);requestAnimationFrame(connect);
 }
 load();const poll=journalMode?setInterval(()=>{if(active&&!busy&&!document.hidden)load();},30000):null;const dispose=()=>{active=false;if(poll)clearInterval(poll);dossier.dispose();connectorObserver?.disconnect();controller.abort();};dispose.selectBranch=id=>{if(!active||typeof id!=='string')return;requestedArc=id;if(data?.quests){selected=null;render();}};return dispose;
}
