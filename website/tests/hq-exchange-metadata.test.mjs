import test from 'node:test';
import assert from 'node:assert/strict';
import {createHmac} from 'node:crypto';
import {defaultItemDesign,itemDesignTemplate} from '../control-panel/public/item-design-model.mjs';
import {hqItemMetadata,minecraftItemMetadata} from '../node/minecraft-item-payload.mjs';
import {createMarketBridge} from '../control-panel/inventory/market-bridge.mjs';
import {handleExchange} from '../worker/exchange-api.mjs';
import {itemLoreModel} from '../control-panel/public/item-lore-model.mjs';

const secret='hq-test-credential-not-a-real-service-secret';
const template=itemDesignTemplate('dr_s1_pickaxe_mk14');
const design={...defaultItemDesign(template.id),name:"Paul's chopper",lore:[{text:'An old companion in the deep desert.',color:'#e5b95e',bold:false,italic:true}]};
function signed(definition={design,template},key=secret){
 const body=Buffer.from(JSON.stringify(definition)).toString('base64');
 return 'HQ1.'+body+'.'+createHmac('sha256',key).update('HQ1.'+body).digest('hex');
}

test('signed HQ custom items retain their saved quality, MK, lore and enchantments',()=>{
 const metadata=minecraftItemMetadata(signed(),'NETHERITE_PICKAXE',{hqSecret:secret});
 assert.equal(metadata.goodsFamily,"dunerealms");assert.equal(metadata.displayName,design.name);assert.equal(metadata.quality,design.quality);assert.equal(metadata.equipmentMark,design.equipmentMark);
 assert.deepEqual(metadata.lore,design.lore.map(line=>line.text));assert.deepEqual(metadata.enchantments,design.enchantments);
 assert.equal(itemLoreModel(metadata).markLabel,'MK XIV');assert.equal(metadata.season,'S1');
});

test('HQ presentation rejects invalid signatures, missing credentials and mismatched item templates',()=>{
 assert.deepEqual(hqItemMetadata(signed(),'NETHERITE_PICKAXE',''),{});
 assert.deepEqual(hqItemMetadata(signed(),'NETHERITE_PICKAXE','wrong-secret-that-is-long-enough-123'),{});
 assert.deepEqual(hqItemMetadata(signed().replace('HQ1.','HQ1.A'),'NETHERITE_PICKAXE',secret),{});
 assert.deepEqual(hqItemMetadata(signed(),'COBBLESTONE',secret),{});
 assert.deepEqual(hqItemMetadata(signed({design:{...design,quality:'common'},template}),'NETHERITE_PICKAXE',secret),{});
 assert.deepEqual(hqItemMetadata(signed({design,template:{...template,material:'cobblestone'}}),'NETHERITE_PICKAXE',secret),{});
});

test('HQ data survives the private bridge and public gateway without leaking its signature or credential',async()=>{
 const payload=signed(),bridge=createMarketBridge({readToken:secret,hqSecret:secret,pool:{async query(){return {rows:[{id:'9',material:'NETHERITE_PICKAXE',payload,origin:'jarvis-hq',seller:'J.A.R.V.I.S. HQ',quantity:1,price:'500'}]};}}});
 const previous=globalThis.fetch;globalThis.fetch=(url,options)=>bridge(new Request(url,options));
 try{
  const response=await handleExchange(new Request('https://www.dunerealms.com/api/exchange/listings'),{EXCHANGE_LISTINGS_URL:'https://cp.dunerealms.com/internal/exchange/listings',EXCHANGE_READ_TOKEN:secret});
  assert.equal(response.status,200);const body=await response.json(),row=body.listings[0];
  assert.equal(row.goodsFamily,"dunerealms");assert.equal(row.quality,design.quality);assert.equal(row.equipmentMark,14);assert.deepEqual(row.enchantments,design.enchantments);
  assert.equal(row.payload,undefined);assert.equal(row.template,undefined);assert(!JSON.stringify(body).includes(secret));assert(!JSON.stringify(body).includes('HQ1.'));
 }finally{globalThis.fetch=previous;}
});
