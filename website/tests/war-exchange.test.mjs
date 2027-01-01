import {WAR_SETTLEMENT_JOB_SCHEMA} from '../node/war-settlement-jobs.mjs';
import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {BankFixture} from './postbank-fixture.mjs';
import {WAR_EXCHANGE_SCHEMA,createWarExchange} from '../node/war-exchange.mjs';
import {WAR_CAMPAIGN_SCHEMA} from '../node/war-campaign-store.mjs';
import {EVENT_SCHEMA,createRealmEvents} from '../node/jarvis-events.mjs';
import {PUBLIC_OFFICES} from '../node/public-government.mjs';
import {agreedWarBlock} from '../control-panel/public/war-exchange-policy.mjs';
const now=3600000,start=now+3*3600000;
async function rig(kind='clan',count=2,options={}){
 const bank=new BankFixture();for(const sql of [...EVENT_SCHEMA,...WAR_EXCHANGE_SCHEMA,WAR_CAMPAIGN_SCHEMA,WAR_SETTLEMENT_JOB_SCHEMA])await bank.query(sql.replace(' ENGINE=InnoDB DEFAULT CHARSET=utf8mb4',''));
 const parties=Array.from({length:count},(_,i)=>({kind,id:kind==='clan'?randomUUID():PUBLIC_OFFICES[i].key})),actors=parties.map(()=>({id:randomUUID()})),rights=new Map(actors.map((a,i)=>[a.id,parties[i]]));let actor=actors[0];
 const central={prepare:()=>({all:async()=>({results:kind==='clan'?parties.map((p,i)=>({id:p.id,name:'Clan '+i})):[]})})};
 const authorize=async(a,k,id)=>rights.get(a.id)?.kind===k&&rights.get(a.id)?.id===id;
 const api=createWarExchange(central,bank,{authenticate:async()=>actor,authorize,clock:()=>now,...options});
 const post=async input=>{const response=await api(new Request('https://cp.dunerealms.com/api/war-exchange',{method:'POST',headers:{Origin:'https://cp.dunerealms.com','Content-Type':'application/json'},body:JSON.stringify(input)}));return {status:response.status,...await response.json()};};
 const publish=async()=>post({action:'publish',party:parties[0],parties,mode:count===3?'universal':'clan',title:'A fair contest',message:'The agreed campaign terms.',requestId:randomUUID()});
 const choose=(proposal,i,at=start,requestId=randomUUID())=>{actor=actors[i];return post({action:'select',id:proposal.id,revision:proposal.revision,party:parties[i],startsAt:at,endsAt:at+3600000,requestId});};
 return {bank,parties,actors,rights,authorize,post,publish,choose,api,setActor:a=>actor=a,close:()=>bank.close()};
}
test('two parties matching an hour schedule exactly one existing EVT record; replay and withdrawal are safe',async()=>{
 const r=await rig();try{
  let result=await r.publish();assert.equal(result.status,200);let p=result.proposal;
  result=await r.choose(p,0);assert.equal(result.proposal.state,'open');p=result.proposal;assert.equal((await r.bank.first('SELECT COUNT(*) n FROM jarvis_events')).n,0);
  const request=randomUUID();result=await r.choose(p,1,start,request);assert.equal(result.status,200);assert.equal(result.proposal.state,'scheduled');assert.equal(result.proposal.block.startsAt,start);
  const replay=await r.choose(p,1,start,request);assert.equal(replay.replayed,true);assert.equal((await r.bank.first('SELECT COUNT(*) n FROM jarvis_events')).n,1);
  const event=await r.bank.first('SELECT * FROM jarvis_events');assert.equal(event.starts_at,start);assert.equal(event.scope_id,r.parties[1].id);assert.equal(event.actor_id,r.actors[1].id);
  const ordinary=createRealmEvents(null,r.bank,{authenticate:async()=>r.actors[0],authorize:r.authorize,clock:()=>now,isManagedEvent:async id=>!!await r.bank.first('SELECT id FROM jarvis_war_proposals WHERE calendar_event_id=?',[id])});
  const change=await ordinary(new Request('https://cp.dunerealms.com/api/jarvis/events',{method:'POST',headers:{Origin:'https://cp.dunerealms.com','Content-Type':'application/json'},body:JSON.stringify({action:'cancel',id:event.id,revision:1,kind:'clan',scopeId:r.parties[0].id,requestId:randomUUID(),title:event.title,description:event.description,startsAt:start,endsAt:start+3600000,confirmed:true})}));assert.equal(change.status,409);
  r.setActor(r.actors[0]);const withdrawal={action:'withdraw',id:p.id,revision:result.proposal.revision,party:r.parties[0],requestId:randomUUID()};result=await r.post(withdrawal);assert.equal(result.proposal.state,'cancelled');assert.equal((await r.bank.first('SELECT state FROM jarvis_events')).state,'cancelled');assert.equal((await r.post(withdrawal)).replayed,true);
 }finally{r.close();}
});
test('three parties need the same block; different choices never imply agreement',async()=>{
 const r=await rig('politics',3);try{
  let p=(await r.publish()).proposal;p=(await r.choose(p,0)).proposal;p=(await r.choose(p,1)).proposal;assert.equal(p.state,'open');
  p=(await r.choose(p,2,start+3600000)).proposal;assert.equal(p.state,'open');assert.equal((await r.bank.first('SELECT COUNT(*) n FROM jarvis_events')).n,0);
  p=(await r.choose(p,2)).proposal;assert.equal(p.state,'scheduled');assert.equal((await r.bank.first('SELECT COUNT(*) n FROM jarvis_events')).n,1);
 }finally{r.close();}
});
test('expired authority removes prior consent, outsiders cannot select for another party, stale revisions cannot overwrite',async()=>{
 const r=await rig();try{
  let p=(await r.publish()).proposal;const first=await r.choose(p,0);assert.equal((await r.choose(p,0,start+3600000)).status,409);p=first.proposal;
  r.rights.delete(r.actors[0].id);const final=await r.choose(p,1);assert.equal(final.proposal.state,'open');assert.equal(final.proposal.selections.length,1);assert.equal((await r.bank.first('SELECT COUNT(*) n FROM jarvis_events')).n,0);
  r.setActor({id:randomUUID()});assert.equal((await r.post({action:'select',party:r.parties[0],id:p.id,revision:final.proposal.revision,startsAt:start,endsAt:start+3600000,requestId:randomUUID()})).status,403);
 }finally{r.close();}
});
test('a crafted client cannot skip third-party consent',()=>{
 const parties=[{kind:'clan',id:'a'},{kind:'clan',id:'b'},{kind:'clan',id:'c'}];assert.equal(agreedWarBlock(parties,[{partyKey:'clan:a',startsAt:start,endsAt:start+3600000},{partyKey:'clan:b',startsAt:start,endsAt:start+3600000}]),null);
});

test('company scope is rejected by both read and mutation routes',async()=>{
 const r=await rig();try{
  const read=await r.api(new Request('https://cp.dunerealms.com/api/war-exchange?kind=company&id='+randomUUID()));assert.equal(read.status,403);
  const result=await r.post({action:'publish',party:{kind:'company',id:randomUUID()},requestId:randomUUID()});assert.equal(result.status,400);
  assert.equal((await r.bank.first('SELECT COUNT(*) n FROM jarvis_war_proposals')).n,0);
 }finally{r.close();}
});

test('calendar conflicts roll back consent; adjacent hours remain bookable',async()=>{
 const r=await rig();try{
  let first=(await r.publish()).proposal;
  let second=(await r.publish()).proposal;
  first=(await r.choose(first,0)).proposal;first=(await r.choose(first,1)).proposal;
  second=(await r.choose(second,0)).proposal;
  const conflict=await r.choose(second,1);assert.equal(conflict.status,409);
  assert.equal((await r.bank.first('SELECT COUNT(*) n FROM jarvis_events')).n,1);
  assert.equal((await r.bank.query('SELECT * FROM jarvis_war_slots WHERE proposal_id=?',[second.id])).length,1);
  second=(await r.choose(second,0,start+3600000)).proposal;
  second=(await r.choose(second,1,start+3600000)).proposal;assert.equal(second.state,'scheduled');
 }finally{r.close();}
});

test('withdrawal replay must match its original actor and request',async()=>{
 const r=await rig();try{
  const p=(await r.publish()).proposal,request={action:'withdraw',id:p.id,revision:p.revision,party:r.parties[0],requestId:randomUUID()};
  assert.equal((await r.post(request)).status,200);
  assert.equal((await r.post(request)).replayed,true);
  assert.equal((await r.post({...request,requestId:randomUUID()})).status,409);
 }finally{r.close();}
});

test('political sides display their registered organisation names',async()=>{
 const r=await rig('politics',3);try{
  const response=await r.api(new Request('https://cp.dunerealms.com/api/war-exchange'));
  const view=await response.json();for(const office of PUBLIC_OFFICES)assert.equal(view.parties.find(p=>p.id===office.key)?.name,office.scope||office.name||office.key);
 }finally{r.close();}
});

test('roster changes clear all prior calendar consent; replay is exact and agreed rosters freeze',async()=>{
 const players=[randomUUID(),randomUUID()],seen=[];
 const resolveRoster=async(party,mode,selection=players)=>{if(selection.some(id=>!players.includes(id)))throw Object.assign(Error('Player left the branch'),{status:409});return {capacity:8,selected:selection,candidates:players.map(uuid=>({uuid,name:'Member'}))};};
 const r=await rig('clan',2,{resolveRoster,resolveCampaign:async p=>{seen.push(p.rosters);return null;}});try{
  let p=(await r.publish()).proposal;p=(await r.choose(p,0)).proposal;
  const request={action:'roster',id:p.id,revision:p.revision,party:r.parties[0],requestId:randomUUID(),players:[players[1]]};r.setActor(r.actors[0]);
  const saved=await r.post(request);assert.equal(saved.status,200);p=saved.proposal;assert.equal(p.selections.length,0);
  assert.equal((await r.post(request)).replayed,true);assert.equal((await r.post({...request,players:[players[0]]})).status,409);
  assert.equal((await r.post({...request,revision:p.revision,requestId:randomUUID(),players:[randomUUID()]})).status,409);
  const view=await (await r.api(new Request('https://cp.dunerealms.com/api/war-exchange'))).json();assert.deepEqual(view.proposals[0].roster.selected,[players[1]]);
  p=(await r.choose(p,0)).proposal;p=(await r.choose(p,1)).proposal;assert.equal(p.state,'scheduled');assert.deepEqual(seen[0]['clan:'+r.parties[0].id],[players[1]]);
  r.setActor(r.actors[0]);assert.equal((await r.post({...request,revision:p.revision,requestId:randomUUID()})).status,409);
 }finally{r.close();}
});

test('a player leaving a saved roster prevents agreement and rolls back the final calendar choice',async()=>{
 const player=randomUUID();let eligible=true;
 const r=await rig('clan',2,{resolveRoster:async(p,m,selection)=>{if(selection&&!eligible)throw Object.assign(Error('Membership changed'),{status:409});return {capacity:8,selected:[player],candidates:[{uuid:player,name:'Member'}]};}});try{
  let p=(await r.publish()).proposal;p=(await r.post({action:'roster',id:p.id,revision:p.revision,party:r.parties[0],requestId:randomUUID(),players:[player]})).proposal;
  p=(await r.choose(p,0)).proposal;eligible=false;assert.equal((await r.choose(p,1)).status,409);
  assert.equal((await r.bank.first('SELECT COUNT(*) n FROM jarvis_events')).n,0);assert.equal((await r.bank.query('SELECT * FROM jarvis_war_slots WHERE proposal_id=?',[p.id])).length,1);
 }finally{r.close();}
});
test('the central peace policy can reject a proposed matching calendar block without rewriting existing consent or creating an event',async()=>{const calls=[];const r=await rig('clan',2,{allowBlock:async(parties,block)=>{calls.push({parties,block});return false;}});try{let p=(await r.publish()).proposal;p=(await r.choose(p,0)).proposal;const refused=await r.choose(p,1);assert.equal(refused.status,409);assert.match(refused.message,/Pax Imperialis/);assert.equal(calls.length,1);assert.equal((await r.bank.first('SELECT COUNT(*) n FROM jarvis_events')).n,0);assert.equal((await r.bank.first('SELECT COUNT(*) n FROM jarvis_war_slots')).n,1);assert.equal((await r.bank.first('SELECT state FROM jarvis_war_proposals')).state,'open');}finally{r.close();}});

test('paid raid reservation blocks final calendar agreement without pretending Pax or losing prior consent',async()=>{const r=await rig('clan',2,{reserveBlock:async()=>false});try{let p=(await r.publish()).proposal;p=(await r.choose(p,0)).proposal;const refused=await r.choose(p,1);assert.equal(refused.status,409);assert.match(refused.message,/paid Imperial raid/);assert.equal((await r.bank.first('SELECT COUNT(*) n FROM jarvis_events')).n,0);assert.equal((await r.bank.first('SELECT COUNT(*) n FROM jarvis_war_slots')).n,1);}finally{r.close();}});
test('Emperor can decline an ordinary direct Imperial challenge but cannot withdraw a challenger-invoked Universal Conflict',async()=>{const r=await rig('politics',3);try{const emperor=r.parties.findIndex(p=>p.id==='emperor'),challenger=r.parties.findIndex(p=>p.id!=='emperor');assert.ok(emperor>=0&&challenger>=0);r.setActor(r.actors[challenger]);let result=await r.post({action:'publish',party:r.parties[challenger],parties:[r.parties[challenger],r.parties[emperor]],mode:'world',title:'Imperial challenge',message:'Ordinary declared contest.',requestId:randomUUID()});assert.equal(result.status,200);r.setActor(r.actors[emperor]);assert.equal((await r.post({action:'withdraw',party:r.parties[emperor],id:result.proposal.id,revision:result.proposal.revision,requestId:randomUUID()})).proposal.state,'cancelled');r.setActor(r.actors[challenger]);result=await r.post({action:'publish',party:r.parties[challenger],parties:r.parties,mode:'universal',title:'Universal challenge',message:'Rebel coalitions.',requestId:randomUUID()});assert.equal(result.status,200);r.setActor(r.actors[emperor]);const deny=await r.post({action:'withdraw',party:r.parties[emperor],id:result.proposal.id,revision:result.proposal.revision,requestId:randomUUID()});assert.equal(deny.status,409);assert.match(deny.message,/cannot veto/);}finally{r.close();}});
