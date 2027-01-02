import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {createGamePoliticalDecisionsAPI} from '../node/game-political-decisions.mjs';
const secret='native-politics-test-secret-at-least-32',uuid=randomUUID(),actor={id:randomUUID()};
const request=(body,token=secret)=>new Request('https://cp.dunerealms.com/internal/game/decisions',{method:'POST',headers:{authorization:'Bearer '+token,'content-type':'application/json'},body:JSON.stringify(body)});
test('native dashboard lists only executable decisions for its registered office, and links complex ones to website',async()=>{
 const called=[];const db={query:async()=>[actor]},service={read:async(user,id)=>{assert.equal(user,actor);called.push(id);return {canExecute:['ORD-02','ORD-03'].includes(id),accounts:[]};}};
 const api=createGamePoliticalDecisionsAPI(db,{GAME_LINK_SECRET:secret},service),input={action:'read',uuid,npcRole:'roma_atani'};
 assert.equal((await api(request(input,'wrong'))).status,401);assert.equal((await api(request({...input,actorId:actor.id}))).status,400);
 const response=await api(request(input));assert.equal(response.status,200);const result=await response.json();assert.ok(called.every(id=>id.startsWith('ORD-')));
 assert.deepEqual(result.decisions.map(d=>[d.id,d.kind]),[['ORD-02','website'],['ORD-03','report']]);
});
test('native execute delegates exact fixed decision and source account; no unsupported or foreign-office action',async()=>{
 const calls=[];const service={execute:async(user,input)=>{assert.equal(user,actor);calls.push(input);return {ok:true,keyId:randomUUID()};}};const api=createGamePoliticalDecisionsAPI({query:async()=>[actor]},{GAME_LINK_SECRET:secret},service);
 const body={action:'execute',uuid,npcRole:'roma_atani',decisionId:'ORD-03',requestId:randomUUID(),sourceAccount:'1',confirmed:true};
 assert.equal((await api(request({...body,decisionId:'SG-04'}))).status,400);assert.equal((await api(request({...body,decisionId:'ORD-02'}))).status,400);assert.equal((await api(request({...body,feeMinor:0}))).status,400);assert.equal(calls.length,0);
 assert.equal((await api(request(body))).status,200);assert.deepEqual(calls,[{decisionId:'ORD-03',requestId:body.requestId,sourceAccount:'1',confirmed:true}]);
});

test('separate political controllers expose native parameters and preserve complex referendum workflow',async()=>{
 const service={read:async()=>({canExecute:false})};
 let passage=true,ready=true,referendum=true;
 const imperialPassage={read:async()=>({canExecute:passage})},worldTrade={read:async(_actor,id)=>({canExecute:id==='FRE-TRADE',bankReady:ready})};
 const api=createGamePoliticalDecisionsAPI({query:async()=>[actor]},{GAME_LINK_SECRET:secret},service,{imperialPassage,worldTrade,houseFaith:{read:async(_actor,id)=>({canPropose:id==="FRE-FAITH"&&referendum})}});
 const list=async npcRole=>(await(await api(request({action:'read',npcRole,uuid}))).json()).decisions.map(d=>[d.id,d.kind]);
 assert.deepEqual(await list('imperial_attendant'),[['IMP-10','imperial-passage']]);
 assert.deepEqual(await list('stilgar'),[['FRE-TRADE','trade-tax'],['FRE-FAITH','website']]);
 passage=false;ready=false;referendum=false;
 assert.deepEqual(await list('imperial_attendant'),[]);
 assert.deepEqual(await list('stilgar'),[['FRE-TRADE','trade-tax']]);const repeal=(await(await api(request({action:'read',npcRole:'stilgar',uuid}))).json()).decisions[0];assert.deepEqual(repeal.parameters,[{value:'0',label:'0%'}]);
});
test('faith and independent Naib decisions use their own eligible current authorities and cooldowns',async()=>{
 const service={read:async()=>({canExecute:false})};
 const api=createGamePoliticalDecisionsAPI({query:async()=>[actor]},{GAME_LINK_SECRET:secret},service,{
  clanFaith:{eligibleClans:async(_actor,office)=>office==='muad_dib'?[{id:uuid,name:'Eligible clan'}]:[]},
  faithBlessings:{read:async()=>({clans:[{id:uuid,name:'Eligible clan',decisions:[{office:'muad_dib',catalogueId:'NF-08',title:'Holy Day',available:true},{office:'muad_dib',catalogueId:'NF-09',title:'Sacred Bounty',available:false}]},{id:uuid,name:'Eligible clan',decisions:[{office:'muad_dib',catalogueId:'NF-08',title:'Holy Day',available:true}]}]})},
  naibCouncil:{context:async()=>({proposalKinds:[{decisionId:'FRE-01',canPropose:true},{decisionId:'FRE-02',canPropose:false},{decisionId:null,canPropose:true}]})},
  naibPetitions:{context:async()=>({id:'FRE-07',title:'Voice of Arrakis',level:15,feeMinor:100000,xp:250,canExecute:true})}
 });
 const list=async npcRole=>(await(await api(request({action:'read',npcRole,uuid}))).json()).decisions.map(d=>d.id);
 assert.deepEqual(await list('alia_atreides'),['NF-CONVERT','NF-08']);
 assert.deepEqual(await list('gaius_helen_mohiam'),[]);
 assert.deepEqual(await list('stilgar'),['FRE-01','FRE-07']);
});
test('native passage and trade confirm only exact approved parameters without a fictitious funding account',async()=>{
 const calls=[],service={read:async()=>({canExecute:false})},imperialPassage={grant:async(user,input)=>{calls.push(['passage',user,input]);return {ok:true};}},worldTrade={execute:async(user,input)=>{calls.push(['trade',user,input]);return {ok:true};}};
 const api=createGamePoliticalDecisionsAPI({query:async()=>[actor]},{GAME_LINK_SECRET:secret},service,{imperialPassage,worldTrade});
 const input={action:'execute',npcRole:'imperial_attendant',uuid,decisionId:'IMP-10',requestId:randomUUID(),confirmed:true,parameter:'atreides'};
 assert.equal((await api(request({...input,parameter:'atreides,ordos'}))).status,400);
 assert.equal((await api(request({...input,npcRole:'stilgar'}))).status,400);
 assert.equal((await api(request({...input,sourceAccount:'1'}))).status,400);
 assert.equal((await api(request(input))).status,200);
 assert.deepEqual(calls[0],['passage',actor,{houses:['atreides'],requestId:input.requestId}]);
 assert.equal((await api(request({...input,parameter:'none',requestId:randomUUID()}))).status,200);
 assert.deepEqual(calls[1][2].houses,[]);
 const tax={...input,npcRole:'stilgar',decisionId:'FRE-TRADE',parameter:'5',requestId:randomUUID()};
 assert.equal((await api(request({...tax,parameter:'6'}))).status,400);
 assert.equal((await api(request(tax))).status,200);
 assert.deepEqual(calls[2][2],{decisionId:'FRE-TRADE',requestId:tax.requestId,confirmed:true,percent:5});
 const embargo={...input,npcRole:'edric',decisionId:'SG-EMBARGO',parameter:'caladan',requestId:randomUUID()};
 assert.equal((await api(request(embargo))).status,200);
 assert.deepEqual(calls[3][2],{decisionId:'SG-EMBARGO',requestId:embargo.requestId,confirmed:true,world:'caladan'});
});
test('faith selection delegates only the exact clan and existing conversion or blessing operation',async()=>{
 const calls=[],service={read:async()=>({canExecute:false})};
 const api=createGamePoliticalDecisionsAPI({query:async()=>[actor]},{GAME_LINK_SECRET:secret},service,{
  clanFaith:{offer:async(user,body)=>{calls.push(['offer',user,body]);return {ok:true};}},
  faithBlessings:{grant:async(user,body)=>{calls.push(['blessing',user,body]);return {ok:true};}}
 });
 const base={action:'execute',npcRole:'alia_atreides',uuid,decisionId:'NF-CONVERT',requestId:randomUUID(),confirmed:true,parameter:randomUUID()};
 assert.equal((await api(request({...base,npcRole:'thufir_hawat'}))).status,400);
 assert.equal((await api(request({...base,parameter:'all'}))).status,400);
 assert.equal((await api(request(base))).status,200);
 assert.deepEqual(calls[0],['offer',actor,{decisionId:'NF-CONVERT',requestId:base.requestId,clanId:base.parameter,confirmed:true}]);
 const blessing={...base,decisionId:'NF-08',requestId:randomUUID()};
 assert.equal((await api(request(blessing))).status,200);
 assert.deepEqual(calls[1],['blessing',actor,{decisionId:'holy-day',requestId:blessing.requestId,clanId:blessing.parameter}]);
});