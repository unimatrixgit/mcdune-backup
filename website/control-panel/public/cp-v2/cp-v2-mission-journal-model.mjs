// Pure view-model for the mission journal: story arcs on the left, one mission on the right.
// The server decides state, eligibility and rewards; nothing here grants anything.
export const STATUS_LABEL=Object.freeze({done:'Done',ready:'Ready to claim',active:'Active',available:'Available',locked:'Locked'});

export const JOURNAL_LANES=Object.freeze({
 personal:{endpoint:'/api/progression',label:'Personal'},
 pol:{endpoint:'/api/progression/pol',label:'Reputation'}
});
export const journalId=(lane,id)=>lane+':'+id;

/** Preserve each definition and source lane while making selection IDs unambiguous. */
export function combineJournalData(results){
 const active=results.filter(([,data])=>data.state==='active');
 return {
  state:active.length?'active':'season-not-configured',
  profiles:active.map(([lane,data])=>({lane,profile:data.profile,season:data.season})),
  branches:active.flatMap(([lane,data])=>(data.branches||[]).map(b=>({...b,id:journalId(lane,b.id),lane}))),
  quests:active.flatMap(([lane,data])=>(data.quests||[]).map(q=>({
   ...q,id:journalId(lane,q.id),definitionId:q.id,branch:journalId(lane,q.branch),lane,
   requires:(q.requires||[]).map(id=>journalId(lane,id)),
   requiresAny:(q.requiresAny||[]).map(id=>journalId(lane,id)),
   verificationSource:data.sources?.sources?.find(source=>source.metrics?.includes(q.metric))
  })))
 };
}
export function questStatus(q){
 if(q.state==='claimed')return 'done';
 if(q.canClaim&&q.progress>=q.target)return 'ready';
 if(q.state==='completed')return 'ready';
 if(q.state==='active')return 'active';
 return q.canStart?'available':'locked';
}
const money=(q,v)=>q.metric?.endsWith('-minor')?(v/100).toLocaleString('en-US',{minimumFractionDigits:2,maximumFractionDigits:2})+' DM':Number(v).toLocaleString('en-US');

/** Orders an arc so a quest never appears before the quests it requires; ties keep catalogue order. */
export function orderArc(quests){
 const byId=new Map(quests.map(q=>[q.id,q])),placed=new Set(),out=[];
 const place=q=>{if(placed.has(q.id))return;placed.add(q.id);for(const id of [...(q.requires||[]),...(q.requiresAny||[])]){const parent=byId.get(id);if(parent)place(parent);}out.push(q);};
 quests.forEach(place);return out;
}

export function buildJournal(data,{arcTitles={}}={}){
 const quests=Array.isArray(data?.quests)?data.quests:[],order=[],groups=new Map();
 for(const q of quests){if(!groups.has(q.branch)){groups.set(q.branch,[]);order.push(q.branch);}groups.get(q.branch).push(q);}
 const titles=new Map([...(data?.branches||[]).map(b=>[b.id,b.title]),...Object.entries(arcTitles)]);
 const names=new Map(quests.map(q=>[q.id,q.title]));
 const arcs=order.map(id=>{
  const list=orderArc(groups.get(id)).map(q=>{
   const status=questStatus(q),missing=(q.requires||[]).filter(r=>names.has(r)&&quests.find(x=>x.id===r)?.state!=='claimed');
   return {...q,status,statusLabel:STATUS_LABEL[status],lockedBy:status==='locked'&&missing.length?'Complete '+names.get(missing[0])+' first.':null};
  });
  const done=list.filter(q=>q.status==='done').length;
  return {id,lane:list[0]?.lane,title:titles.get(id)||String(id).toUpperCase(),quests:list,done,total:list.length,complete:done===list.length};
 });
 return {arcs,all:arcs.flatMap(a=>a.quests)};
}

/** Chosen mission: the player's pick, else the tracked one, else whatever needs attention first. */
export function pickSelection(journal,{preferred=null,tracked=null}={}){
 const has=id=>id&&journal.all.some(q=>q.id===id);
 if(has(preferred))return preferred;if(has(tracked))return tracked;
 for(const status of ['ready','active','available'])for(const q of journal.all)if(q.status===status)return q.id;
 return journal.all[0]?.id||null;
}
/** The next unfinished mission in the same arc after the given one. */
export function nextInArc(journal,id){
 const arc=journal.arcs.find(a=>a.quests.some(q=>q.id===id));if(!arc)return null;
 const index=arc.quests.findIndex(q=>q.id===id);
 return arc.quests.slice(index+1).find(q=>q.status!=='done')?.id||arc.quests.find(q=>q.status!=='done'&&q.id!==id)?.id||null;
}
export function advanceTracked(journal,id){
 return journal.all.find(q=>q.id===id)?.status==='done'?nextInArc(journal,id):id;
}
export function briefing(q,limit=220){
 const text=String(q.objective||'').replace(/\s+/g,' ').trim();if(!text)return 'Follow your objective below.';
 const sentence=text.match(/^.*?[.!?](?:\s|$)/)?.[0].trim()||text;
 return sentence.length>limit?sentence.slice(0,limit-1).trimEnd()+'…':sentence;
}
export function objectives(q){
 const target=Math.max(1,Number(q.target)||1),progress=Math.min(Number(q.progress)||0,target);
 return [{label:q.objective?briefing(q,120):q.title,progress,target,percent:Math.floor(progress*100/target),done:progress>=target,text:money(q,progress)+' / '+money(q,target)}];
}
export function rewards(q,{xpType='personal'}={}){
 const rows=[];
 if(Number.isSafeInteger(q.xp))rows.push({label:xpType==='pol'?'Reputation':'Experience',value:q.xp.toLocaleString('en-US')+' XP'});
 if(Number.isSafeInteger(q.personalXP))rows.push({label:'Personal experience',value:q.personalXP.toLocaleString('en-US')+' XP'});
 if(Number.isSafeInteger(q.baseDMMinor))rows.push({label:'Base funded reward',value:(q.baseDMMinor/100).toLocaleString('en-US',{minimumFractionDigits:2,maximumFractionDigits:2})+' DM'});
 if(!q.rewardConfigured)rows.push({label:'Reward',value:'Not configured yet'});
 return rows;
}
/** Which single button the selected mission offers: Track always, Claim only when something is unpaid, Start when it can begin. */
export function actions(q,{tracked=null}={}){
 const list=[{kind:'track',label:tracked===q.id?'Tracking':'Track',disabled:q.status==='done'||q.status==='locked'}];
 if(q.status==='ready'&&q.canClaim)list.push({kind:'claim',label:'Claim reward'});
 else if(q.status==='available'&&q.canStart)list.push({kind:'start',label:'Start mission'});
 return list;
}
/** The sidebar shows the tracked mission's current objective, or the first active one when nothing is tracked. */
export function currentObjective(journal,tracked){
 const q=journal.all.find(x=>x.id===tracked&&x.status!=='done')||journal.all.find(x=>x.status==='active')||journal.all.find(x=>x.status==='ready')||null;
 if(!q)return null;const o=objectives(q)[0];return {id:q.id,title:q.title,objective:o.label,text:o.text,percent:o.percent,ready:q.status==='ready'};
}
/** Missions that moved forward between two loads, for the objective-complete banner. */
export function completions(previous,journal){
 if(!previous)return [];const before=new Map(previous.all.map(q=>[q.id,q.status])),out=[];
 for(const q of journal.all){const was=before.get(q.id);if(was&&was!=='ready'&&was!=='done'&&(q.status==='ready'||q.status==='done'))out.push({id:q.id,title:q.title,claimed:q.status==='done'});}
 return out;
}
