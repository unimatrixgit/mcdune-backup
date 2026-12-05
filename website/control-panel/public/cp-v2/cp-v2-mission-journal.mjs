import {element as el} from './cp-v2-page-template.mjs';
import {actions,briefing,currentObjective,nextInArc,objectives,rewards,pickSelection} from './cp-v2-mission-journal-model.mjs';

import {categoryFor,categoryHero,groupJournalArcs,bannerUrl,iconUrl,ensureStyles} from './cp-v2-quest-categories.mjs';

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

 const layout=el('div',undefined,'mj-layout'),nav=el('nav',undefined,'mj-arcs');nav.setAttribute('aria-label','Story arcs');
 ensureStyles();
 for(const arc of groupJournalArcs(journal.arcs)){
  const group=el('details',undefined,'mj-arc');group.dataset.categoryId=arc.category.id;group.open=arc.quests.some(q=>q.id===selected)||(!arc.complete&&arc.quests.some(q=>q.status==='active'||q.status==='ready'));
  const head=el('summary',undefined,'quest-category-heading');head.style.backgroundImage='linear-gradient(90deg,rgba(24,34,25,.75),rgba(24,34,25,.15)),url("'+bannerUrl(arc.category)+'")';
  const icon=el('img');icon.src=iconUrl(arc.category);icon.alt='';icon.width=icon.height=24;
  head.append(icon,el('span',arc.category.title),el('small',arc.done+' / '+arc.total));
  head.onclick=event=>{if(!arc.quests.some(q=>q.id===selected)){event.preventDefault();onSelect(pickSelection({all:arc.quests},{tracked}));}};
  group.append(head,el('p',arc.category.tagline,'mj-arc-tagline'),bar(arc.total?arc.done/arc.total*100:0,arc.category.title+' progress'));
  if(arc.ready)group.append(el('small',arc.ready+' reward'+(arc.ready===1?'':'s')+' ready','mj-arc-ready'));
  const list=el('ol');
  for(const q of arc.quests){
   const item=el('li'),pick=button('',()=>onSelect(q.id));pick.className='mj-mission';pick.dataset.status=q.status;pick.setAttribute('aria-pressed',String(q.id===selected));
   pick.append(el('span',q.title),el('small',q.statusLabel));if(q.id===tracked&&q.status!=='done')pick.append(el('small','Tracked','mj-tracked'));
   item.append(pick);list.append(item);
  }
  group.append(list);nav.append(group);
 }
 layout.append(nav);

 const q=journal.all.find(x=>x.id===selected),pane=el('section',undefined,'mj-detail');pane.setAttribute('aria-label','Selected mission');
 if(!q)pane.append(el('p','No missions are available yet.'));
 else{
  pane.append(categoryHero(categoryFor(q.branch),el));
  pane.append(el('h3',q.title),el('span',q.statusLabel,'mj-status'),el('p',briefing(q),'mj-briefing'));
  if(q.lockedBy)pane.append(el('p',q.lockedBy,'progression-notice'));
  if(q.cooldownUntil>Date.now())pane.append(el('p','Next available: '+new Date(q.cooldownUntil).toLocaleString(),'progression-notice'));
  pane.append(el('h4','Objectives'));const goals=el('ul',undefined,'mj-objectives');
  for(const o of objectives(q)){const row=el('li');row.dataset.done=String(o.done);row.append(el('span',o.label),el('small',o.text),bar(o.percent,o.label));goals.append(row);}
  pane.append(goals,el('h4','Rewards'));const prizes=el('dl',undefined,'mj-rewards');
  for(const r of rewards(q,{xpType})){prizes.append(el('dt',r.label),el('dd',r.value));}
  pane.append(prizes);
  const row=el('div',undefined,'mj-actions');
  for(const a of actions(q,{tracked})){
   row.append(button(a.label,a.kind==='track'?()=>onTrack(q.id):()=>onAct(q),a.disabled||busy||(a.kind==='track'&&q.id===tracked)));
  }
  if(onSteps)row.append(button("Mission steps",()=>onSteps(q),busy));
  pane.append(row);
 }
 layout.append(pane);root.append(layout);body.append(root);
}
