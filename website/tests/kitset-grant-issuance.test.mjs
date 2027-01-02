import {test} from 'node:test';import assert from 'node:assert/strict';import {createHash} from 'node:crypto';
import {issueKitsetGrant,pendingKitsetGrants,kitGrantReceipt} from '../node/kitset-grants.mjs';import {defaultItemDesign} from '../control-panel/public/item-design-model.mjs';
const actor='f3ffda37-01e4-41ea-b89d-fbeda82e453e',player='49d2fe76-7977-4d49-bd39-e48fc8c648b8',kit='f8f7f370-de8d-4f48-bf7b-ee15310f3a81',request='1fa03954-62cf-440a-b762-8b45924c3061',key='8d38f674-2155-44ba-b5dd-d1430f5c584b',settings={GAME_LINK_SECRET:'c'.repeat(64)};
function fixture(){
 const raw=JSON.stringify({version:1,name:'Test',owner:{kind:'office',id:'emperor'},items:[{id:request,quantity:1,design:defaultItemDesign('dr_s1_legendary_mk14_helmet')}]}),version={key_id:key,kitset_id:kit,revision:1,design_json:raw,fingerprint:createHash('sha256').update(raw).digest('hex'),revoked_at:null,expires_at:null,key_type:'kit-definition'},events=new Map();
 const db={async transaction(work){const prior=new Map(events);try{return await work(db);}catch(e){events.clear();for(const [k,v]of prior)events.set(k,v);throw e;}},async query(sql,args){
  if(sql.startsWith('INSERT')){assert.ok(sql.startsWith('INSERT INTO organisation_key_events'));const [id,key_id,account_id,event_type,target_id,created_at]=args;events.set(id,{id,key_id,account_id,event_type,target_id,created_at});return{affectedRows:1};}
  assert.ok(sql.startsWith('SELECT'));
  if(sql.includes("e.event_type='kit-grant'"))return [...events.values()].filter(e=>e.target_id===args[0]).map(e=>({...version,grant_id:e.id,actor_id:e.account_id}));
  if(sql.includes('organisation_key_events'))return events.has(args[0])?[events.get(args[0])]:[];
  if(sql.includes('jarvis_kitset'))return [version];
  return [{id:actor,username:'unimatrix999',role:'owner'}];
 }};
 return {db,events,version,input:{actorId:actor,kitsetId:kit,requestId:request,recipients:[player],serverKey:'lobby'},options:{allowed:async()=>true,clock:()=>1000}};
}
test('once-only gifts reuse the key event register without bank mutations',async()=>{const f=fixture(),first=await issueKitsetGrant(f.db,f.input,settings,f.options),again=await issueKitsetGrant(f.db,f.input,settings,f.options);assert.equal(first.state,'issued');assert.equal(first.chargedMinor,0);assert.equal(again.gifts[0].replayed,true);assert.equal(f.events.size,1);});
test('an offline gift can obtain a fresh destination-bound proof after the initial token expires',async()=>{const f=fixture();await issueKitsetGrant(f.db,f.input,settings,f.options);const results=await pendingKitsetGrants(f.db,player,'arrakis',settings,{clock:()=>10000000});assert.equal(results.length,1);const data=JSON.parse(Buffer.from(results[0].payload,'base64'));assert.equal(data.serverKey,'arrakis');assert.equal(data.issuedAt,10000000);assert.equal(data.requestId,kitGrantReceipt(request,player));assert.equal(data.recipients[0].uuid,player);});
test('a request cannot be repurposed for another source key',async()=>{const f=fixture();await issueKitsetGrant(f.db,f.input,settings,f.options);f.version.key_id=actor;await assert.rejects(issueKitsetGrant(f.db,f.input,settings,f.options),/reference already used/);assert.equal(f.events.size,1);});
test('revoking the source key prevents physical delivery without replacing it',async()=>{const f=fixture();await issueKitsetGrant(f.db,f.input,settings,f.options);f.version.revoked_at=1001;assert.deepEqual(await pendingKitsetGrants(f.db,player,'lobby',settings,{clock:()=>2000}),[]);assert.equal(f.events.size,1);});
test('lost issuer permission prevents new gifts but does not cancel already issued ones',async()=>{const f=fixture();await issueKitsetGrant(f.db,f.input,settings,f.options);await assert.rejects(issueKitsetGrant(f.db,{...f.input,requestId:actor},settings,{...f.options,allowed:async()=>false}),/authority/);assert.equal((await pendingKitsetGrants(f.db,player,'lobby',settings,{clock:()=>3000})).length,1);});
