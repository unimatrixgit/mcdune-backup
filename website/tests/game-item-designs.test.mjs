import test from 'node:test';import assert from 'node:assert/strict';import {randomUUID} from 'node:crypto';
import {companyFixture} from './company-deed-fixture.mjs';import {createItemDesigns,initializeItemDesigns} from '../node/item-designs.mjs';import {createGameItemDesignAPI} from '../node/game-item-designs.mjs';import {defaultItemDesign} from '../control-panel/public/item-design-model.mjs';
test('ingame draft preview resolves the linked editor and sealed version without issuing inventory',async()=>{
 const f=await companyFixture();try{await initializeItemDesigns(f.db);const uuid=randomUUID(),id=randomUUID(),secret='test-game-secret-for-item-preview-123456';await f.db.query('UPDATE site_game_links SET minecraft_uuid=? WHERE user_id=?',[uuid,f.people.Owner.id]);
 const allowed=async actor=>actor.id===f.people.Owner.id,service=createItemDesigns(f.db,f.keys,{authorize:allowed});const saved=await service.save(f.people.Owner,{id,revision:0,design:defaultItemDesign('dr_s1_legendary_mk14_helmet')});const api=createGameItemDesignAPI(f.db,f.keys,{GAME_LINK_SECRET:secret},{allowed});
 const call=(changes={},token=secret)=>api(new Request('https://cp.dunerealms.com/internal/game/item-designs',{method:'POST',headers:{authorization:'Bearer '+token,'content-type':'application/json'},body:JSON.stringify({action:'preview',uuid,id,revision:1,...changes})}));
 assert.equal((await call({},'wrong')).status,401);assert.equal((await call({accountId:f.people.Owner.id})).status,400);assert.equal((await call({action:'give'})).status,400);assert.equal((await call({revision:2})).status,409);
 const response=await call();assert.equal(response.status,200);const view=await response.json();assert.equal(view.playerUuid,uuid);assert.equal(view.keyId,saved.keyId);assert.equal(view.design.enchantments.protection,6);assert.equal(view.state,'draft');
 await f.db.query('UPDATE organisation_keys SET revoked_at=? WHERE id=?',[Date.now(),saved.keyId]);assert.equal((await call()).status,409);
 await f.db.query('UPDATE site_game_links SET minecraft_uuid=? WHERE user_id=?',[randomUUID(),f.people.Owner.id]);assert.equal((await call()).status,403);
 assert.equal((await f.db.query("SELECT * FROM organisation_keys WHERE key_type='item-definition'")).length,1);
 }finally{f.db.close();}
});
