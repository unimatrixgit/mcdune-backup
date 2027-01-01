import test from 'node:test';import assert from 'node:assert/strict';
import {createClaimUpgrades} from '../control-panel/claim-upgrades.mjs';
const origin='https://cp.dunerealms.com',clanId='11111111-1111-4111-8111-111111111111';
test('claim payment route enforces identity, origin, size and method before writes',async()=>{
 let user=null,calls=0;const api=createClaimUpgrades({}, {quote:async()=>({clanId}),purchase:async()=>{calls++;return {ok:true};}}, {}, {authenticate:async()=>user,access:async()=>({nodes:['web.menu.game']})});
 const send=(headers,body='{}')=>api(new Request(origin+'/api/v1/claims/upgrades',{method:'POST',headers,body}));
 assert.equal((await send({origin,'content-type':'application/json'})).status,401);user={id:'owner'};
 assert.equal((await send({origin:'https://example.com','content-type':'application/json'})).status,403);
 assert.equal((await send({origin,'content-type':'text/plain'})).status,415);
 assert.equal((await send({origin,'content-type':'application/json'},'x'.repeat(4097))).status,413);
 assert.equal((await send({origin,'content-type':'application/json'},'{')).status,400);
 assert.equal((await api(new Request(origin+'/api/v1/claims/upgrades?clanId='+clanId))).status,200);
 assert.equal((await api(new Request(origin+'/api/v1/claims/upgrades?clanId='+clanId+'&clanId='+clanId))).status,400);
 assert.equal((await send({origin,'content-type':'application/json'})).status,200);assert.equal(calls,1);
});
