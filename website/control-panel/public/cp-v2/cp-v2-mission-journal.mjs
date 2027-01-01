import {element as el} from './cp-v2-page-template.mjs';
import {actions,briefing,currentObjective,JOURNAL_LANES,nextInArc,objectives,rewards,pickSelection} from './cp-v2-mission-journal-model.mjs';

import {categoryFor,categoryHero,groupJournalArcs,bannerUrl,iconUrl,ensureStyles,storyLanes} from './cp-v2-quest-categories.mjs';

const bar=(percent,label)=>{const p=el('progress');p.max=100;p.value=percent;p.setAttribute('aria-label',label);return p;};
const button=(text,fn,disabled=false)=>{const b=el('button',text);b.type='button';b.disabled=disabled;b.onclick=fn;return b;};

/** Draws the journal. Pure presentation: every action goes back through the handlers to the server. */
export function renderMissionJournal(body,{journal,selected,tracked,banners=[],busy=false,xpType='personal',notice=''},{onSelect,onAct,onTrack,onSteps}){
 const root=el('div',undefined,'mj');
 for(const banner of banners){
  const note=el('div',undefined,'mj-banner');note.setAttribute('role','status');
  note.append(el('strong',(banner.claimed?'Mission complete: ':'Objective complete: ')+banner.title));
  const next=nextInArc(journal,banner.id);if(next)note.append(button('Next mission',()=>onSelect(next)));
  root.append(note);
 }
 if(notice){const n=el('p',notice,'progression-notice');n.setAttribute('role','alert');root.append(n);}
 const current=currentObjective(journal,tracked);
 const strip=el('div',undefined,'mj-current');
 if(current){strip.append(el('small','Current objective'),el('strong',current.title),el('span',current.objective+' — '+current.text),bar(current.percent,'Current objective progress'));if(current.ready)strip.append(el('em','Ready to claim'));}
 else strip.append(el('small','Current objective'),el('span','No active mission. Pick one from the list.'));
 root.append(strip);

 const layout=el('div',undefined,'mj-layout');
 ensureStyles();
 const sections=[];
 for(const lane of storyLanes(journal.arcs)){
  const section=el('section',undefined,'mj-story-lane');
  const nav=el('nav',undefined,'mj-arcs');nav.setAttribute('aria-label',lane.title);
  if(lane.lane){section.dataset.lane=lane.lane;section.append(el('h3',lane.title));}
  section.append(nav);sections.push(section);
  for(const arc of groupJournalArcs(lane.rows)){
  const group=el('details',undefined,'mj-arc');group.dataset.categoryId=arc.category.id;group.open=arc.quests.some(q=>q.id===selected)||(!arc.complete&&arc.quests.some(q=>q.status==='active'||q.status==='ready'));
  const head=el('summary',undefined,'quest-category-heading');head.style.backgroundImage='linear-gradient(90deg,rgba(24,34,25,.75),rgba(24,34,25,.15)),url("'+bannerUrl(arc.category)+'")';
  const icon=el('img');icon.src=iconUrl(arc.category);icon.alt='';icon.width=icon.height=24;
  head.append(icon,el('span',arc.category.title),el('small',arc.done+' / '+arc.total));
  head.onclick=event=>{if(!arc.quests.some(q=>q.id===selected)){event.preventDefault();onSelect(pickSelection({all:arc.quests},{tracked}));}};
  group.append(head,el('p',arc.category.tagline,'mj-arc-tagline'),bar(arc.total?arc.done/arc.total*100:0,arc.category.title+' progress'));
  if(arc.ready)group.append(el('small',arc.ready+' reward'+(arc.ready===1?'':'s')+' ready','mj-arc-ready'));
  const table=el('table',undefined,'mj-mission-table');
  table.setAttribute('aria-label',arc.category.title+' missions');
  const thead=el('thead'),titles=el('tr');
  for(const label of ['Mission','Status']){
   const column=el('th',label);column.scope='col';titles.append(column);
  }
  thead.append(titles);table.append(thead);
  const rows=el('tbody');
  for(const q of arc.quests){
   const row=el('tr'),mission=el('td'),status=el('td',q.statusLabel,'mj-mission-status');
   status.id='mission-status-'+q.id;
   const pick=button('',()=>onSelect(q.id));pick.className='mj-mission';row.dataset.status=q.status;
   pick.setAttribute('aria-pressed',String(q.id===selected));pick.setAttribute('aria-describedby',status.id);
   pick.append(el('span',q.title));if(q.id===tracked&&q.status!=='done')pick.append(el('small','Tracked','mj-tracked'));
   mission.append(pick);row.append(mission,status);rows.append(row);
  }
  const tableFrame=el('div',undefined,'table-wrap mj-mission-table-frame');
  table.append(rows);tableFrame.append(table);group.append(tableFrame);nav.append(group);
  }
 }


 const q=journal.all.find(x=>x.id===selected),pane=el('section',undefined,'mj-detail');pane.setAttribute('aria-label','Selected mission');
 if(!q)pane.append(el('p','No missions are available yet.'));
 else{
  pane.append(categoryHero(categoryFor(q.branch),el));
  pane.append(el('h3',q.title),el('span',q.statusLabel,'mj-status'));if(q.lane)pane.append(el('small',JOURNAL_LANES[q.lane].label+' mission'));pane.append(el('p',briefing(q),'mj-briefing'));
  if(q.lockedBy)pane.append(el('p',q.lockedBy,'progression-notice'));
  if(q.cooldownUntil>Date.now())pane.append(el('p','Next available: '+new Date(q.cooldownUntil).toLocaleString(),'progression-notice'));
  pane.append(el('h4','Objectives'));const goals=el('ul',undefined,'mj-objectives');
  for(const o of objectives(q)){const row=el('li');row.dataset.done=String(o.done);row.append(el('span',o.label),el('small',o.text),bar(o.percent,o.label));goals.append(row);}
  pane.append(goals,el('h4','Rewards'));const prizes=el('dl',undefined,'mj-rewards');
  for(const r of rewards(q,{xpType:q.lane??xpType})){prizes.append(el('dt',r.label),el('dd',r.value));}
  pane.append(prizes);
  const row=el('div',undefined,'mj-actions');
  for(const a of actions(q,{tracked})){
   row.append(button(a.label,a.kind==='track'?()=>onTrack(q.id):()=>onAct(q),a.disabled||busy||(a.kind==='track'&&q.id===tracked)));
  }
  if(onSteps)row.append(button("Mission steps",()=>onSteps(q),busy));
  pane.append(row);
 }
 layout.append(pane,...sections);root.append(layout);body.append(root);
}
