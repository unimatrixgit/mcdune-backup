import test from 'node:test';import assert from 'node:assert/strict';
import {advanceTracked,buildJournal,pickSelection,nextInArc,briefing,objectives,rewards,actions,currentObjective,completions,questStatus,orderArc} from '../control-panel/public/cp-v2/cp-v2-mission-journal-model.mjs';
const q=(id,over={})=>({id,title:id.toUpperCase(),branch:'a',metric:'m-'+id,target:1,progress:0,state:'not-started',canStart:false,canClaim:false,rewardConfigured:true,revision:1,xp:50,requires:[],objective:'Do the thing. Then do more.',...over});
const data=quests=>({state:'active',branches:[{id:'a',title:'Citizen path'},{id:'b',title:'Smuggler path'}],quests});

test('tracking advances a paid mission within its own arc and clears after its last mission',()=>{
 const journal=buildJournal(data([q('a1',{state:'claimed'}),q('a2',{requires:['a1'],state:'active'}),q('b1',{branch:'b',canStart:true})]));
 assert.equal(advanceTracked(journal,'a1'),'a2');
 assert.equal(advanceTracked(journal,'a2'),'a2');
 assert.equal(advanceTracked(buildJournal(data([q('a1',{state:'claimed'}),q('b1',{branch:'b',canStart:true})])),'a1'),null);
 assert.equal(advanceTracked(journal,null),null);
});

test('reward panel includes the server-provided funded reward and personal XP',()=>{
 assert.deepEqual(rewards(q('x',{xp:50,personalXP:25,baseDMMinor:15000}),{xpType:'pol'}),[
  {label:'Reputation',value:'50 XP'},{label:'Personal experience',value:'25 XP'},{label:'Base funded reward',value:'150.00 DM'}
 ]);
});
test('missions group by story arc in prerequisite order with done, active and locked marked',()=>{
 const journal=buildJournal(data([q('a3',{requires:['a2']}),q('a1',{state:'claimed',canStart:true}),q('a2',{requires:['a1'],state:'active',progress:0}),q('b1',{branch:'b',canStart:true})]));
 assert.deepEqual(journal.arcs.map(a=>a.title),['Citizen path','Smuggler path']);
 assert.deepEqual(journal.arcs[0].quests.map(x=>x.id+':'+x.status),['a1:done','a2:active','a3:locked']);
 assert.equal(journal.arcs[0].done,1);assert.equal(journal.arcs[0].total,3);assert.equal(journal.arcs[0].quests[2].lockedBy,'Complete A2 first.');
});
test('statuses never promote a locked or unclaimable mission',()=>{
 assert.equal(questStatus(q('x',{state:'completed',canClaim:true,progress:1})),'ready');
 assert.equal(questStatus(q('x',{state:'not-started'})),'locked');assert.equal(questStatus(q('x',{canStart:true})),'available');assert.equal(questStatus(q('x',{state:'claimed'})),'done');
});
test('selection prefers the pick, then the tracked mission, then what needs attention',()=>{
 const journal=buildJournal(data([q('a1',{state:'claimed'}),q('a2',{requires:['a1'],state:'active'}),q('a3',{requires:['a2'],state:'completed',canClaim:true,progress:1})]));
 assert.equal(pickSelection(journal,{preferred:'a2'}),'a2');assert.equal(pickSelection(journal,{preferred:'zzz',tracked:'a2'}),'a2');assert.equal(pickSelection(journal,{}),'a3');
 assert.equal(pickSelection(buildJournal(data([])),{}),null);
});
test('the next unfinished mission in the same arc is chosen, never one from another arc',()=>{
 const journal=buildJournal(data([q('a1',{state:'claimed'}),q('a2',{requires:['a1'],state:'claimed'}),q('a3',{requires:['a2'],canStart:true}),q('b1',{branch:'b',canStart:true})]));
 assert.equal(nextInArc(journal,'a2'),'a3');assert.equal(nextInArc(journal,'a3'),null);assert.equal(nextInArc(journal,'nope'),null);
});
test('briefing is one short sentence and objectives carry a progress bar and money formatting',()=>{
 assert.equal(briefing(q('x')),'Do the thing.');assert.equal(briefing(q('x',{objective:'x'.repeat(400)}),50).length,50);assert.equal(briefing(q('x',{objective:''})),'Follow your objective below.');
 const [o]=objectives(q('x',{metric:'spent-minor',target:50000,progress:12500}));assert.equal(o.percent,25);assert.equal(o.text,'125.00 DM / 500.00 DM');assert.equal(o.done,false);
 assert.equal(objectives(q('x',{target:4,progress:99}))[0].percent,100);
});
test('rewards panel shows XP or reputation and flags an unconfigured reward',()=>{
 assert.deepEqual(rewards(q('x',{xp:250})),[{label:'Experience',value:'250 XP'}]);assert.equal(rewards(q('x',{xp:10}),{xpType:'pol'})[0].label,'Reputation');
 assert.equal(rewards(q('x',{xp:null,rewardConfigured:false})).at(-1).value,'Not configured yet');
});
test('one Track button always, Claim only when unpaid, Start only when it can begin',()=>{
 const ready=buildJournal(data([q('r',{state:'completed',canClaim:true,progress:1})])).all[0];
 assert.deepEqual(actions(ready,{tracked:null}).map(a=>a.kind),['track','claim']);
 const active=buildJournal(data([q('p',{state:'active'})])).all[0];assert.deepEqual(actions(active,{tracked:'p'}).map(a=>a.kind+':'+a.label),['track:Tracking']);
 const open=buildJournal(data([q('o',{canStart:true})])).all[0];assert.deepEqual(actions(open).map(a=>a.kind),['track','start']);
 const done=buildJournal(data([q('d',{state:'claimed'})])).all[0];assert.equal(actions(done)[0].disabled,true);assert.equal(actions(done).length,1);
});
test('the sidebar objective follows the tracked mission and falls back to the first active one',()=>{
 const journal=buildJournal(data([q('a1',{state:'active',progress:0,target:4}),q('a2',{state:'active',progress:2,target:4,requires:['a1']})]));
 assert.equal(currentObjective(journal,'a2').percent,50);assert.equal(currentObjective(journal,null).id,'a1');assert.equal(currentObjective(buildJournal(data([])),null),null);
});
test('completion banners fire once when a mission becomes ready or paid between loads',()=>{
 const before=buildJournal(data([q('a1',{state:'active'}),q('a2',{requires:['a1']})]));
 const after=buildJournal(data([q('a1',{state:'claimed'}),q('a2',{requires:['a1'],canStart:true,state:'active'})]));
 assert.deepEqual(completions(before,after),[{id:'a1',title:'A1',claimed:true}]);assert.deepEqual(completions(after,after),[]);assert.deepEqual(completions(null,after),[]);
});
test('ordering keeps catalogue order for independent missions and survives cycles',()=>{
 assert.deepEqual(orderArc([q('z'),q('y')]).map(x=>x.id),['z','y']);
 assert.equal(orderArc([q('a',{requires:['b']}),q('b',{requires:['a']})]).length,2);
});
test('the sidebar report shows the tracked quest when it is still open, else the first open one',async()=>{
 const {xpReport}=await import('../control-panel/public/cp-v2/cp-v2-progression-sidebar.mjs');
 const open=(id,state='active')=>({id,keyId:'k-'+id,state,progress:0,target:1});
 const data={state:'active',profile:{level:3,effectiveXP:100,totalXP:100,reserveXP:0},season:{id:'S01',curveBase:25,levelCap:100},quests:[open('a'),open('b')]};
 assert.equal(xpReport(data).quest.id,'a');assert.equal(xpReport(data,{tracked:'b'}).quest.id,'b');assert.equal(xpReport(data,{tracked:'gone'}).quest.id,'a');
});
