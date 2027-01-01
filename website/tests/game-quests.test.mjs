import test from 'node:test';import assert from 'node:assert/strict';
import {createGameQuestsAPI} from '../node/game-quests.mjs';
import {createPanel} from '../control-panel/server.mjs';
import {LocalD1} from './d1-adapter.mjs';
const uuid='11111111-1111-4111-8111-111111111111',userId='22222222-2222-4222-8222-222222222222',requestId='33333333-3333-4333-8333-333333333333',secret='example-game-secret-for-tests-only-1234';
function fixture(extra={}){let linked=true;const calls=[],user={id:userId,username:'player_one',role:'player'},quests=[{id:'GAME-1',executionRequirements:{website:true,minecraft:true}},{id:'WEB-1',executionRequirements:{website:true,minecraft:false}}];
 const db={query:async()=>linked?[user]:[]},runtime={collect:async actor=>{assert.equal(actor.id,userId);},quests:{list:async()=>({state:'active',quests}),start:async(actor,input)=>{assert.equal((await actor.revalidate())?.id,userId);calls.push(input);return{id:requestId,created:true};},claim:async(actor,input)=>{assert.equal((await actor.revalidate())?.id,userId);calls.push(input);return{keyId:requestId,replayed:false};}}};
 const api=createGameQuestsAPI(db,{GAME_LINK_SECRET:secret},{personal:runtime,pol:runtime,...extra});
 const request=(body,auth=secret)=>api(new Request('https://cp.dunerealms.com/internal/game/quests',{method:'POST',headers:{authorization:'Bearer '+auth,'content-type':'application/json'},body:JSON.stringify({action:'read',uuid,kind:'personal',...body})}));return {request,calls,unlink:()=>linked=false};
}
test('one existing game bridge reads both central journals and resolves the current player link',async()=>{const f=fixture();assert.equal((await f.request({},'wrong')).status,401);for(const kind of ['personal','pol']){const r=await f.request({kind});assert.equal(r.status,200);const data=await r.json();assert.equal(data.ok,true);if(kind==='personal')assert(data.branches.some(branch=>branch.id==='a'&&branch.title==='House Prologue & Onboarding'));}assert.equal(f.calls.length,0);f.unlink();assert.equal((await f.request({})).status,403);});
test('quest writes delegate only canonical definition and revision, never supplied XP or inventory counts',async()=>{const f=fixture();for(const input of [{xp:9999},{accountId:userId},{progress:1},{inventory:['item']}])assert.equal((await f.request({action:'claim',definitionId:'GAME-1',requestId,revision:1,confirmed:true,...input})).status,400);assert.equal(f.calls.length,0);const r=await f.request({action:'claim',definitionId:'GAME-1',requestId,revision:1,confirmed:true});assert.equal(r.status,200);assert.deepEqual(f.calls,[{definitionId:'GAME-1',requestId,revision:1}]);});
test('website-only quests, unknown definitions, missing consent and missing revisions cannot execute ingame',async()=>{const f=fixture();for(const input of [{definitionId:'WEB-1',revision:1},{definitionId:'unknown',revision:1},{definitionId:'GAME-1'},{definitionId:'GAME-1',revision:1,confirmed:false}])assert.notEqual((await f.request({action:'claim',requestId,confirmed:true,...input})).status,200);assert.equal(f.calls.length,0);assert.equal((await f.request({action:'start',definitionId:'GAME-1',requestId,confirmed:true})).status,200);});

test('the real panel routes game journals through the existing credential boundary',async()=>{const db=new LocalD1();try{const panel=createPanel(db,{GAME_LINK_SECRET:secret});const response=await panel(new Request('https://cp.dunerealms.com/internal/game/quests',{method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify({action:'read',uuid,kind:'personal'})}));assert.equal(response.status,401);assert.equal((await response.json()).message,'Unauthorized');}finally{db.close();}});

test('the workshop uses the same authenticated player route and rejects caller-supplied outcomes',async()=>{const calls=[],f=fixture({refits:{async list(actor){assert.equal(actor.id,userId);return {ok:true,owners:[]};},async prepare(actor,input){assert.equal((await actor.revalidate()).id,userId);calls.push(input);return{ok:true,allowed:true};}}}),input={action:'prepare_refit',kind:'pol',requestId,confirmed:true,owner:{kind:'clan',id:userId},snapshot:{},server:'caladan',npcUuid:requestId};
 assert.equal((await f.request({action:'read_refits',kind:'pol'})).status,200);
 for(const extra of [{xp:1000},{output:{quality:'legendary'}},{consumed:true},{confirmed:false}])assert.equal((await f.request({...input,...extra})).status,400);
 assert.equal(calls.length,0);assert.equal((await f.request(input)).status,200);assert.equal(calls.length,1);assert.equal(calls[0].uuid,uuid);f.unlink();assert.equal((await f.request(input)).status,403);
});


test('native claims receive the authoritative successor without accepting a client-selected next quest',async()=>{
 const autoNext={started:1,failed:0,pending:false,nextQuestId:'GAME-2',choices:[]};
 const runtime={collect:async()=>{},quests:{list:async()=>({state:'active',quests:[{id:'GAME-1',executionRequirements:{website:true,minecraft:true}}]}),claim:async()=>({keyId:requestId,autoNext}),processCompletions:async()=>{}}};
 const f=fixture({personal:runtime});
 const response=await f.request({action:'claim',definitionId:'GAME-1',requestId,revision:1,confirmed:true});assert.equal(response.status,200);
 const body=await response.json();assert.equal(body.nextQuestId,'GAME-2');assert.deepEqual(body.autoNext,autoNext);
 assert.equal((await f.request({action:'claim',definitionId:'GAME-1',requestId,revision:1,confirmed:true,nextQuestId:'forged'})).status,400);
});
