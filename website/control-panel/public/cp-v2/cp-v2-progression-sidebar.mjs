import {MISSION_BRANCHES} from './cp-v2-progression-catalogue.mjs';
import {groupBranches,bannerUrl,iconUrl,ensureStyles,storyLanes} from './cp-v2-quest-categories.mjs';
import {element as el} from './cp-v2-page-template.mjs';
import {mentatFromDeeds,mentatFromCharacterChoice,systemPortrait,MENTAT_NAMES} from './cp-v2-mentat-portraits.mjs';
export function xpReport(data,{tracked=null}={}){
 if(data?.state!=='active'||!data.profile||!data.season)return null;
 const p=data.profile,s=data.season,level=p.level,xp=p.effectiveXP,base=s.curveBase;
 if(!Number.isSafeInteger(level)||level<1||!Number.isSafeInteger(xp)||xp<0)return null;
 const capped=Number.isSafeInteger(s.levelCap)&&level>=s.levelCap;
 const start=Number.isSafeInteger(base)&&base>0?base*level*(level-1)/2:null;
 const next=capped?null:start===null?null:base*level*(level+1)/2;
 const percent=capped?100:Number.isSafeInteger(start)&&Number.isSafeInteger(next)&&next>start?Math.max(0,Math.min(100,(xp-start)/(next-start)*100)):null;
 const quests=(data.quests||[]).filter(q=>q.keyId&&['active','completed'].includes(q.state));
 return {level,cap:s.levelCap,xp,totalXP:p.totalXP,reserveXP:p.reserveXP,nextXP:Number.isSafeInteger(next)?next:null,percent,capped,quest:quests.find(q=>q.id===tracked)||quests[0]||null,activeCount:quests.length,season:s.id};
}
export function createProgressionSidebar(host,{fetcher=fetch,onBranch=()=>{},onNavigate=()=>{}}={}){
 const right=host.closest('#content')?.parentElement?.querySelector('#sidebar-right');
 if(!right)return {available:false,setJournal(){},setBranches(){},showBranches(){},setNavigation(){},dispose(){}};
 const controller=new AbortController(),summary=el('section',undefined,'mentat-report'),directory=el('section',undefined,'category-block progression-directory-menu');directory.setAttribute('aria-label','Mission branches');
 const journalMenu=el('section',undefined,'category-block progression-journal-menu');journalMenu.setAttribute('aria-label','Journal views');let currentKind='personal',currentView='missions';const href=(kind,view)=>(location.hash.split('?')[0]||'#quests/quests')+'?'+new URLSearchParams(kind==='all'?{view}:{xp:kind,view});const closeMenus=()=>{right.classList.remove('open');right.parentElement?.querySelector('#sidebar')?.classList.remove('open');document.querySelector('#mobile-menu')?.setAttribute('aria-expanded','false');};const open=(event,kind,view)=>{event.preventDefault();history.replaceState(null,'',href(kind,view));onNavigate(kind,view);closeMenus();};
 const journals=new Map(),failures=new Set(),pending=new Set();let alive=true,player=null,mentat=null,houseState='loading',branchRows=[],branchId=null;
 const directoryBanner=right.querySelector(':scope > .side-hero'),bannerNext=directoryBanner?.nextSibling;right.prepend(summary);const left=right.parentElement?.querySelector('#sidebar');(left||right).append(journalMenu);if(left&&directoryBanner)left.append(directoryBanner);(left||right).append(directory);
 const format=n=>Number.isSafeInteger(n)?n.toLocaleString('en-GB'):'—';
 function portrait(value,label){const span=el('span',undefined,'mentat-portrait');span.setAttribute('role','img');span.setAttribute('aria-label',label);span.style.backgroundImage='url('+value.atlas+')';span.style.backgroundSize='400% 200%';span.style.backgroundPosition=(value.cell%4*100/3)+'% '+(Math.floor(value.cell/4)*100)+'%';return span;}
 function render(){if(!alive)return;summary.replaceChildren();const heading=el('header');heading.append(el('small','J.A.R.V.I.S. · PERSONAL BRIEFING'),el('h3','Mentat Report'));summary.append(heading);
  const adviser=el('div',undefined,'mentat-adviser'),name=mentat?MENTAT_NAMES[mentat.username]:'House adviser';adviser.append(portrait(mentat?.portrait||systemPortrait(''),'Portrait of '+name));
  const caption=el('div');if(mentat){const link=el('a',name);link.href='https://www.dunerealms.com/people/'+mentat.username;link.target='_top';caption.append(link,el('small',mentat.house));}else caption.append(el('strong',name),el('small',houseState==='loading'?'Opening House deed…':'House deed pending'));adviser.append(caption);summary.append(adviser);
  const citizen=el('div',undefined,'mentat-citizen');if(player?.username){const avatar=el('img');avatar.src='https://cp.dunerealms.com/api/avatars/face/member/'+encodeURIComponent(player.username);avatar.alt=player.username+' avatar';avatar.width=avatar.height=36;avatar.loading='lazy';avatar.onerror=()=>{avatar.replaceWith(portrait(systemPortrait(''),'Player portrait placeholder'));};citizen.append(avatar,el('span',player.name||player.username));}else citizen.append(portrait(systemPortrait(''),'Player portrait placeholder'),el('span','Your account'));summary.append(citizen);
  for(const [kind,label]of [['personal','Personal level'],['pol','Reputation level']]){const block=el('section',undefined,'mentat-xp mentat-xp-'+kind),data=journals.get(kind),report=xpReport(data,{tracked:(()=>{try{return localStorage.getItem('dunerealms.tracked-mission:'+kind);}catch{return null;}})()});const title=el('h4'),link=el('a',label);link.href=href(kind,'missions');link.setAttribute('aria-current',currentKind===kind?'page':'false');link.onclick=event=>open(event,kind,'missions');title.append(link);block.append(title);
   const level=el('strong',report?String(report.level)+(report.cap===null?' · uncapped':' / '+report.cap):'—','mentat-level');block.append(level);
   const progress=el('progress');progress.max=100;progress.value=report?.percent??0;progress.setAttribute('aria-label',label+' progress towards next level');if(report?.percent===null||!report)progress.className='mentat-placeholder';block.append(progress);
   block.append(el('p',report?format(report.xp)+(report.nextXP!==null?' / '+format(report.nextXP):'')+(kind==='pol'?' reputation':' XP')+(report.capped?' · season cap reached':''):(kind==='pol'?'Reputation —':'XP —'),'mentat-xp-value'));
   if(report?.reserveXP>0)block.append(el('small',format(report.reserveXP)+' XP in reserve'));
   const quest=el('div',undefined,'mentat-current-quest');quest.append(el('small','ACTIVE QUEST'),el('span',report?.quest?.title||(report?'No active quest':'Quest —')));
   if(report?.quest)quest.append(el('small',format(report.quest.progress)+' / '+format(report.quest.target)+(report.quest.state==='completed'?' · ready to claim':'')));
   if(report?.activeCount>1)quest.append(el('small','+'+(report.activeCount-1)+' other active quests'));
   if(!report)quest.append(el('small',failures.has(kind)?'Report temporarily unavailable':data?.state==='season-not-configured'?'Season not configured':'Awaiting progression data'));block.append(quest);summary.append(block);
  }
 }
 function menuIcon(key){const img=el('img');img.src=typeof globalThis.uniqueMenuIcon==='function'?globalThis.uniqueMenuIcon('quests/'+key):'https://www.dunerealms.com/assets/nav-account-v2.webp';img.alt='';img.width=img.height=24;return img;}
 function menuHeading(label,count){const title=el('div',undefined,'category-heading');title.setAttribute('role','heading');title.setAttribute('aria-level','2');title.append(menuIcon('category/'+label),el('span',label,'category-name'),el('span',String(count),'category-count'));return title;}
 function renderViews(){journalMenu.replaceChildren(menuHeading('Journal views',3));const links=el('div',undefined,'category-links');for(const [view,label]of [['missions','Missions'],['decisions','Decisions'],['history','History']]){const link=el('a',undefined,'navitem');link.append(menuIcon('view/'+view),el('span',label));link.href=href(currentKind,view);link.setAttribute('aria-current',view===currentView?'page':'false');link.onclick=event=>open(event,currentKind,view);links.append(link);}journalMenu.append(links);}
 function renderBranches(){
  directory.replaceChildren();ensureStyles();
  const lanes=storyLanes(branchRows);
  for(const lane of lanes){
   const groups=groupBranches(lane.rows);
   if(!groups.length)continue;
   const section=el('section',undefined,'progression-story-lane');
   if(lane.lane)section.dataset.lane=lane.lane;
   section.append(menuHeading(lane.title,groups.length));
   const links=el('div',undefined,'category-links');
   for(const group of groups){
    const button=el('button',undefined,'navitem quest-arc-link');button.type='button';
    button.setAttribute('aria-current',group.rows.some(row=>row.id===branchId)?'page':'false');
    button.style.backgroundImage='linear-gradient(90deg,rgba(24,34,25,.75),rgba(24,34,25,.2)),url("'+bannerUrl(group.category)+'")';
    const icon=el('img');icon.src=iconUrl(group.category);icon.alt='';icon.width=icon.height=28;
    button.append(icon,el('span',group.category.title));
    button.onclick=()=>{onBranch('category:'+(lane.lane?lane.lane+':':'')+group.category.id);closeMenus();};
    links.append(button);
   }
   section.append(links);directory.append(section);
  }
  directory.hidden=!directory.children.length;
 }
 async function read(path){const r=await fetcher(path,{credentials:'same-origin',cache:'no-store',signal:controller.signal});if(!r.ok)throw Error('Report unavailable');return r.json();}
 function updateBranches(){const data=journals.get(currentKind);const rows=data?.branches||[...MISSION_BRANCHES.filter(b=>b.id!=='discoveries'),{id:'acquisitions',title:'Acquisitions'}];branchRows=data?.quests?rows.filter(b=>data.quests.some(q=>q.branch===b.id)):[];if(!branchRows.some(b=>b.id===branchId))branchId=branchRows[0]?.id;renderBranches();}
 function ensureJournal(kind){if(journals.has(kind)||pending.has(kind))return;pending.add(kind);void read(kind==='pol'?'/api/progression/pol':'/api/progression').then(data=>setJournal(kind,data)).catch(()=>{if(alive){failures.add(kind);render();}}).finally(()=>pending.delete(kind));}
 function setJournal(kind,data){if(!alive)return;journals.set(kind,data);if(kind===currentKind)updateBranches();failures.delete(kind);if(data.player?.username)player=data.player;render();}
 render();renderViews();directory.hidden=true;
 ensureJournal('pol');
 void (async()=>{try{let choice=null;try{choice=await read('/api/account/character');}catch{}if(!alive)return;mentat=mentatFromCharacterChoice(choice);if(!mentat){const deeds=await read('/api/politics/workspace');if(!alive)return;mentat=mentatFromDeeds(deeds.organisations);}houseState='loaded';render();}catch{if(alive){houseState='unavailable';render();}}})();
 const onTracked=()=>render();if(typeof window!=='undefined')window.addEventListener('dunerealms:tracked-mission',onTracked);
 return {available:true,setJournal,setBranches(rows,id){branchRows=rows;branchId=id;renderBranches();},showBranches(show){directory.hidden=!show||!branchRows.length;if(directoryBanner)directoryBanner.hidden=!show;},setNavigation(kind,view){currentKind=kind;currentView=view;updateBranches();if(view!=='missions')ensureJournal(kind);render();renderViews();},dispose(){alive=false;if(typeof window!=='undefined')window.removeEventListener('dunerealms:tracked-mission',onTracked);controller.abort();summary.remove();journalMenu.remove();directory.remove();if(directoryBanner&&left&&right.isConnected){directoryBanner.hidden=false;right.insertBefore(directoryBanner,bannerNext?.parentNode===right?bannerNext:null);}}};
}
