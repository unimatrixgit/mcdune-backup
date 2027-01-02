import test from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import {communityPayload,communityRegister,brusselsMonth} from '../control-panel/public/cp-v2/cp-v2-community-treasury.mjs';
import {itemCatalogue} from '../control-panel/public/cp-v2/cp-v2-item-register.mjs';
import {createCommunityRewards} from '../node/community-rewards.mjs';
import {createItemRegister} from '../control-panel/item-register.mjs';
const origin='https://cp.dunerealms.com';
test('V2 campaign creation meets the existing authenticated backend contract and retains fixed amounts',async()=>{
 const calls=[];const user={id:'owner',username:'owner',role:'owners'};
 const db={prepare(sql){return{bind(...values){return{async first(){return user;},async run(){return{};},sql,values};}};},async batch(statements){calls.push(...statements);return statements.map(()=>({meta:{changes:1}}));}};
 const input={month:brusselsMonth(),targetCents:'12345',rewardAmount:'250'};const payload=communityPayload('create',input);
 const handle=createCommunityRewards(db,{},origin);
 const response=await handle(new Request(origin+'/api/community/campaigns',{method:'POST',headers:{Origin:origin,Cookie:'__Host-dune_session='+'a'.repeat(43),'Content-Type':'application/json'},body:JSON.stringify(payload)}));
 assert.equal(response.status,201);assert.equal((await response.json()).ok,true);assert.equal(calls[0].values[1],12345);assert.equal(calls[0].values[2],250);
});
test('community form enforces current-month verified accounting and fixed target bounds',()=>{
 const month='2026-11';assert.deepEqual(communityPayload('verify',{month,receivedCents:'1234',reference:'ledger-123'},month),{month,receivedCents:1234,reference:'ledger-123'});
 for(const input of [{month:'2026-10',receivedCents:1,reference:'ledger'},{month,receivedCents:-1,reference:'ledger'},{month,receivedCents:1.5,reference:'ledger'},{month,receivedCents:1,reference:'x'}])assert.throws(()=>communityPayload('verify',input,month));
 for(const input of [{targetCents:99,rewardAmount:1},{targetCents:100,rewardAmount:10001}])assert.throws(()=>communityPayload('create',{month,...input},month));
 assert.throws(()=>communityRegister({paymentsOpen:true,campaigns:[]}));
});
test('published item route uses the actual catalogue, enforces permissions and rejects writes',async()=>{
 const raw=await readFile(new URL('../web/assets/items/catalogue-v1.json',import.meta.url),'utf8');const published=itemCatalogue(JSON.parse(raw));assert.ok(published.items.length>0);
 let reads=0;const build=(user,allowed)=>createItemRegister(null,{authenticate:async()=>user,allowed:async()=>allowed,readCatalogue:async()=>{reads++;return raw;}});
 const request=new Request(origin+'/api/items/catalogue');assert.equal((await build(null,true)(request)).status,401);assert.equal((await build({id:'member'},false)(request)).status,403);assert.equal(reads,0);
 const response=await build({id:'owner'},true)(request);assert.equal(response.status,200);assert.deepEqual(await response.json(),published);assert.equal(reads,1);
 assert.equal((await build({id:'owner'},true)(new Request(request,{method:'POST'}))).status,405);assert.equal(reads,1);
 const bad={...published,items:[{...published.items[0],image:'https://attacker.test/item.png'}]};assert.throws(()=>itemCatalogue(bad));
});
