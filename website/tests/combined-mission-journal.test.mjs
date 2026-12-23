import test from 'node:test';
import assert from 'node:assert/strict';
import {mountPersonalProgression} from '../control-panel/public/cp-v2/cp-v2-personal-progression.mjs';
import {combineJournalData} from '../control-panel/public/cp-v2/cp-v2-mission-journal-model.mjs';

class Element {
 constructor(tag){this.tagName=tag;this.children=[];this.dataset={};this.attributes={};this.style={};}
 append(...nodes){this.children.push(...nodes);}
 replaceChildren(...nodes){this.children=nodes;}
 setAttribute(key,value){this.attributes[key]=value;}
 querySelector(){return null;}
}
const descendants=node=>[node,...node.children.flatMap(descendants)];
const flush=()=>new Promise(resolve=>setImmediate(resolve));
function laneData(kind,active=new Set(),paid=new Set()){
 const row=(id,requires)=>({id,branch:'c',title:kind+' '+id,requires,progress:id==='ready'?1:0,target:1,xp:15,revision:7,rewardConfigured:true,
  state:paid.has(id)?'claimed':id==='ready'?'completed':active.has(id)?'active':'not-started',canStart:id==='start'&&!active.has(id),canClaim:id==='ready'&&!paid.has(id)});
 return {state:'active',xpType:kind,profile:{level:2},season:{levelCap:100},branches:[{id:'c'}],quests:[row('start',[]),row('ready',['start'])]};
}

test('duplicate definitions and prerequisites are qualified by lane',()=>{
 const mixed=combineJournalData(['personal','pol'].map(kind=>[kind,laneData(kind)]));
 assert.deepEqual(mixed.quests.map(q=>[q.id,q.definitionId,q.branch,q.requires]),[
  ['personal:start','start','personal:c',[]],['personal:ready','ready','personal:c',['personal:start']],
  ['pol:start','start','pol:c',[]],['pol:ready','ready','pol:c',['pol:start']]
 ]);
});

async function withJournal(run,{unavailable}={}){
 const previous=globalThis.document,host=new Element('main'),calls=[];
 globalThis.document={createElement:tag=>new Element(tag),querySelector:()=>null,head:new Element('head')};
 const active={personal:new Set(),pol:new Set()},paid={personal:new Set(),pol:new Set()};
 const dispose=mountPersonalProgression(host,{combined:true,fetcher:async(url,request)=>{
  const lane=url.startsWith('/api/progression/pol')?'pol':'personal';
  if(lane===unavailable)return Response.json({}, {status:503});
  if(request.method==='POST'){
   const body=JSON.parse(request.body);calls.push({url,body});
   (url.endsWith('/claim')?paid:active)[lane].add(body.definitionId);
   return Response.json({});
  }
  return Response.json(laneData(lane,active[lane],paid[lane]));
 }});
 try{await flush();await run({nodes:()=>descendants(host),calls});}
 finally{dispose();globalThis.document=previous;}
}

test('one mounted page shows both arcs and each start and claim hits its original API',async()=>{
 await withJournal(async({nodes,calls})=>{
  for(const [lane,title,base] of [['personal','Personal Story Arcs','/api/progression'],['pol','Reputation Story Arcs','/api/progression/pol']]){
   const section=()=>nodes().find(node=>node.dataset.lane===lane&&node.className==='mj-story-lane');
   assert.equal(section().children[0].textContent,title);
   for(const [definitionId,action,label] of [['start','start','Start mission'],['ready','claim','Claim reward']]){
    const quest=descendants(section()).find(node=>node.tagName==='button'&&node.children.some(child=>child.textContent===lane+' '+definitionId));
    assert.ok(quest);quest.onclick();
    const button=nodes().find(node=>node.tagName==='button'&&node.textContent===label);
    assert.ok(button&&!button.disabled);button.onclick();await flush();
    const {url,body}=calls.at(-1);
    assert.equal(url,base+'/'+action);
    assert.equal(body.definitionId,definitionId);
    assert.equal(body.confirmed,true);
    if(action==='claim'){assert.equal(body.revision,7);assert.ok(body.requestId);}
   }
  }
  assert.equal(calls.length,4);
 });
});

test('one unavailable feed leaves the other visible and reports the outage',async()=>{
 await withJournal(async({nodes})=>{
  assert.ok(nodes().some(node=>node.textContent==='Reputation missions are temporarily unavailable.'));
  assert.ok(nodes().some(node=>node.textContent==='Personal Story Arcs'));
  assert.ok(!nodes().some(node=>node.textContent==='Reputation Story Arcs'));
 },{unavailable:'pol'});
});
