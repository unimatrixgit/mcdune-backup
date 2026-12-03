import test from 'node:test';
import assert from 'node:assert/strict';
import {renderMissionJournal} from '../control-panel/public/cp-v2/cp-v2-mission-journal.mjs';
import {buildJournal} from '../control-panel/public/cp-v2/cp-v2-mission-journal-model.mjs';

class Element {
 constructor(tag){this.tagName=tag;this.children=[];this.dataset={};this.attributes={};}
 append(...children){this.children.push(...children);}
 setAttribute(key,value){this.attributes[key]=value;}
}
const descendants=node=>[node,...node.children.flatMap(descendants)];

test('journal renders a separate mission-steps route and keeps claim bound to the displayed mission',()=>{
 const before=globalThis.document;globalThis.document={createElement:tag=>new Element(tag)};
 try{
  const mission={id:'fremen-turnin',title:'Deliver supplies',branch:'fremen',state:'completed',progress:1,target:1,canClaim:true,rewardConfigured:true,xp:50,requires:[]};
  const journal=buildJournal({branches:[{id:'fremen',title:'Fremen'}],quests:[mission]});
  const root=new Element('main'),calls=[];
  renderMissionJournal(root,{journal,selected:mission.id,tracked:null},{onSelect:()=>{},onTrack:()=>{},onAct:q=>calls.push(['claim',q.id]),onSteps:q=>calls.push(['steps',q.id])});
  const buttons=descendants(root).filter(e=>e.tagName==='button');
  buttons.find(e=>e.textContent==='Mission steps').onclick();
  buttons.find(e=>e.textContent==='Claim reward').onclick();
  assert.deepEqual(calls,[['steps',mission.id],['claim',mission.id]]);
  assert.equal(buttons.filter(e=>e.textContent==='Track').length,1);
 }finally{globalThis.document=before;}
});

test('busy journal prevents both mission steps and reward actions',()=>{
 const before=globalThis.document;globalThis.document={createElement:tag=>new Element(tag)};
 try{
  const mission={id:'ready',title:'Ready',branch:'a',state:'completed',progress:1,target:1,canClaim:true,rewardConfigured:true,requires:[]};
  const journal=buildJournal({quests:[mission]}),root=new Element('main');
  renderMissionJournal(root,{journal,selected:mission.id,busy:true},{onSelect:()=>{},onTrack:()=>{},onAct:()=>{},onSteps:()=>{}});
  for(const name of ['Mission steps','Claim reward'])assert.equal(descendants(root).find(e=>e.textContent===name).disabled,true);
 }finally{globalThis.document=before;}
});
