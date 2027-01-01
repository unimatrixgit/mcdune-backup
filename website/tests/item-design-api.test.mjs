import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {companyFixture} from './company-deed-fixture.mjs';import {initializeItemDesigns} from '../node/item-designs.mjs';
import {createItemDesignAPI} from '../control-panel/item-design-api.mjs';import {defaultItemDesign} from '../control-panel/public/item-design-model.mjs';
test('item editor saves only authenticated, authorised and confirmed-origin draft data',async()=>{
 const f=await companyFixture();try{await initializeItemDesigns(f.db);let actor=f.people.Owner,allow=true;const api=createItemDesignAPI(f.db,f.keys,{}, {authenticate:async()=>actor,allowed:async()=>allow});
 const payload={action:'save',id:randomUUID(),revision:0,design:defaultItemDesign('dr_s1_spice_shovel_mk1')};
 const call=(body,origin='https://cp.dunerealms.com')=>api(new Request('https://cp.dunerealms.com/api/items/designs',body?{method:'POST',headers:{origin,'content-type':'application/json'},body:JSON.stringify(body)}:{}));
 assert.equal((await call(payload,'https://another.example')).status,403);assert.equal((await call({...payload,accountId:f.people.Other.id})).status,400);
 allow=false;assert.equal((await call(payload)).status,403);allow=true;actor=null;assert.equal((await call(payload)).status,401);actor=f.people.Owner;
 const created=await call(payload);assert.equal(created.status,201);const saved=await created.json();assert.equal(saved.state,'draft');assert(saved.keyId);assert.equal(saved.code,undefined);
 assert.equal((await call(payload)).status,200);assert.equal((await (await call()).json()).definitions.length,1);
 assert.equal((await call({...payload,action:'publish'})).status,400);
 }finally{f.db.close();}
});
