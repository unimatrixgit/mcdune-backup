import test from 'node:test';import assert from 'node:assert/strict';
import {createGameQuestsAPI} from '../node/game-quests.mjs';
const uuid='11111111-1111-4111-8111-111111111111',userId='22222222-2222-4222-8222-222222222222',secret='example-game-secret-for-tests-only-1234';
function fixture({personal,pol}){let linked=true;const user={id:userId,username:'player_one',role:'player'};
 const api=createGameQuestsAPI({query:async()=>linked?[user]:[]},{GAME_LINK_SECRET:secret},{personal,pol});
 const request=(body,auth=secret)=>api(new Request('https://cp.dunerealms.com/internal/game/quests',{method:'POST',headers:{authorization:'Bearer '+auth,'content-type':'application/json'},body:JSON.stringify({action:'login_settle',uuid,...body})}));
 return {request,unlink:()=>{linked=false;}};
}
test('login settle pays through the game credential, accepts no client-supplied outcomes and needs no consent flag',async()=>{
 const calls=[],paid=[];const personal={collect:async()=>{},quests:{settleCompleted:async actor=>{calls.push(actor.id);return {settled:[{id:'GAME-1',title:'Game one',xp:50,branch:'a'}],failed:0};}, processCompletions:async()=>{paid.push('personal');}}};
 const pol={collect:async()=>{},quests:{settleCompleted:async()=>({settled:[],failed:0})}};
 const f=fixture({personal,pol});
 assert.equal((await f.request({},'wrong')).status,401);
 for(const extra of [{xp:99},{accountId:userId},{definitionId:'GAME-1'},{kind:'pol'},{confirmed:true}])assert.equal((await f.request(extra)).status,400);
 assert.equal((await f.request({uuid:'not-a-uuid'})).status,400);
 const response=await f.request({});assert.equal(response.status,200);
 const body=await response.json();assert.equal(body.ok,true);assert.equal(body.failed,0);assert.deepEqual(body.settled.map(q=>q.id),['GAME-1']);assert.equal(body.settled[0].kind,'personal');assert.deepEqual(calls,[userId]);assert.deepEqual(paid,['personal']);
 f.unlink();assert.equal((await f.request({})).status,403);
});
test('one failing journal does not block the other and is reported, not thrown',async()=>{
 const personal={collect:async()=>{throw Error('down');},quests:{settleCompleted:async()=>({settled:[],failed:0})}};
 const pol={collect:async()=>{},quests:{settleCompleted:async()=>({settled:[{id:'POL-1',title:'Pol one',xp:10,branch:'b'}],failed:0}),processCompletions:async()=>{}}};
 const body=await (await fixture({personal,pol}).request({})).json();
 assert.equal(body.ok,true);assert.equal(body.failed,1);assert.deepEqual(body.settled.map(q=>q.kind+':'+q.id),['pol:POL-1']);
});
