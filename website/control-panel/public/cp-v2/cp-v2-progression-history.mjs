import {POL_QUEST_DEFINITIONS} from './cp-v2-pol-quest-catalogue.mjs';
import {element as el} from './cp-v2-page-template.mjs';
import {MISSION_BRANCHES} from './cp-v2-progression-catalogue.mjs';
const titles=new Map([...MISSION_BRANCHES.flatMap(b=>b.missions.map(q=>[q.id,q.title])),...POL_QUEST_DEFINITIONS.map(q=>[q.id,q.title])]);
export function progressionHistoryRows(records){return records.map(record=>({
 id:record.id||record.keyId||null,keyId:record.keyId||null,
 action:String(record.action||'Recorded activity').replaceAll('-',' ').replace(/^./,c=>c.toUpperCase()),
 date:Number.isFinite(Number(record.createdAt))?new Intl.DateTimeFormat('en-GB',{dateStyle:'medium',timeStyle:'short',timeZone:'Europe/Brussels'}).format(new Date(Number(record.createdAt))):'Not recorded',
 definitionId:record.details?.definitionId||null,
 title:titles.get(record.details?.definitionId)||record.details?.definitionId||'Progression record',
 xp:Number.isSafeInteger(record.details?.xp)?record.details.xp:null,
 season:record.details?.seasonId||null
}));}
export function renderProgressionHistory(host,data,{page=1,busy=false,onPrevious,onNext}={}){
 const panel=el('section',undefined,'progression-history-panel'),heading=el('header',undefined,'progression-history-heading'),copy=el('div');
 copy.append(el('small','J.A.R.V.I.S. · VERIFIED RECORDS'),el('h3','Progression history'),el('p','Your recorded missions, rewards and progression changes.'));heading.append(copy);panel.append(heading);
 const rows=progressionHistoryRows(data.records||[]);
 if(!rows.length)panel.append(el('p','No recorded progression activity yet.','progression-history-empty'));
 else{
  const scroll=el('div',undefined,'progression-history-scroll'),table=el('table',undefined,'progression-history-table'),caption=el('caption','Recorded activity · Europe/Brussels'),head=el('thead'),header=el('tr'),body=el('tbody');
  for(const label of ['Recorded','Activity','Mission / record','XP','Reference']){const cell=el('th',label);cell.scope='col';header.append(cell);}head.append(header);
  for(const row of rows){const tr=el('tr'),date=el('td',row.date),action=el('td'),mission=el('td'),xp=el('td',row.xp===null?'—':(row.xp>0?'+':'')+row.xp.toLocaleString('en-GB')+' XP','progression-history-xp'),reference=el('td');
   action.append(el('span',row.action,'progression-history-badge'));mission.append(el('strong',row.title));if(row.definitionId)mission.append(el('small',row.definitionId));
   if(row.keyId){const details=el('details'),summary=el('summary','Key reference');details.append(summary,el('code',row.keyId));if(row.season)details.append(el('small','Season '+row.season));reference.append(details);}else reference.append(el('span','—'));
   tr.append(date,action,mission,xp,reference);body.append(tr);
  }
  table.append(caption,head,body);scroll.append(table);panel.append(scroll);
 }
 const nav=el('nav',undefined,'progression-history-pagination');nav.setAttribute('aria-label','Progression history pages');
 const previous=el('button','← Previous'),next=el('button','Next →'),position=el('span','Page '+page);previous.type=next.type='button';previous.disabled=busy||page<=1;next.disabled=busy||!data.hasMore;previous.onclick=onPrevious;next.onclick=onNext;position.setAttribute('aria-live','polite');nav.append(previous,position,next);panel.append(nav);host.append(panel);
}
