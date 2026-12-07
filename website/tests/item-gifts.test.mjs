import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {companyFixture} from './company-deed-fixture.mjs';
import {initializeItemDesigns,createItemDesigns} from '../node/item-designs.mjs';
import {createGameItemRedeem,issueItemGift,ITEM_GIFT_SCHEMA,pendingItemGifts} from '../node/item-gifts.mjs';
import {defaultItemDesign} from '../control-panel/public/item-design-model.mjs';

test('only the named linked UUID may redeem the sealed revision, and native receipt stops redelivery',async()=>{
 const f=await companyFixture();
 try{
  await initializeItemDesigns(f.db);
  await f.db.query(ITEM_GIFT_SCHEMA);
  await f.db.query('ALTER TABLE site_game_links ADD COLUMN minecraft_name TEXT');
  const uuid=randomUUID();
  await f.db.query('UPDATE site_game_links SET minecraft_uuid=?,minecraft_name=? WHERE user_id=?',[uuid,'Yooshi',f.people.Other.id]);
  let now=1000;
  const clock=()=>now,service=createItemDesigns(f.db,f.keys,{authorize:async()=>true,clock});
  const id=randomUUID(),design=defaultItemDesign('dr_s1_spice_shovel_mk1');
  await service.save(f.people.Owner,{id,revision:0,design});
  const gift=await issueItemGift(f.db,service,f.people.Owner,{id,revision:1,recipient:'Yooshi',quantity:1},{clock});
  const key=gift.command.split(' ').at(-1),settings={GAME_LINK_SECRET:'item-gift-bridge-secret-for-tests'};
  const route=createGameItemRedeem(f.db,settings,{clock});
  const use=(player,token=key)=>route(new Request('https://cp.dunerealms.com/internal/game/item-redeem',{method:'POST',headers:{authorization:'Bearer '+settings.GAME_LINK_SECRET},body:JSON.stringify({uuid:player,key:token})}));
  let delivered=[];
  const pool={query:async()=>({rows:delivered})};
  assert.deepEqual(await pendingItemGifts(f.db,uuid,'arrakis',settings,pool,{clock}),[]);
  assert.equal((await use(randomUUID())).status,409);
  assert.equal((await use(uuid)).status,200);
  assert.equal((await use(uuid)).status,200);
  const [signed]=await pendingItemGifts(f.db,uuid,'arrakis',settings,pool,{clock});
  const payload=JSON.parse(Buffer.from(signed.payload,'base64'));
  assert.equal(payload.action,'items.design-gift');
  assert.equal(payload.recipients[0].uuid,uuid);
  assert.equal(payload.items[0].design.name,design.name);
  delivered=[{id:payload.recipients[0].receiptId}];
  assert.deepEqual(await pendingItemGifts(f.db,uuid,'arrakis',settings,pool,{clock}),[]);
  assert.equal((await f.db.first('SELECT delivered_at FROM jarvis_item_gifts WHERE id=?',[gift.giftId])).delivered_at,now);
  const expired=await issueItemGift(f.db,service,f.people.Owner,{id,revision:1,recipient:'Yooshi',quantity:1},{clock});
  now=expired.expiresAt;
  assert.equal((await use(uuid,expired.command.split(' ').at(-1))).status,409);
 } finally {f.db.close();}
});
