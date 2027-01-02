
import test from 'node:test';import assert from 'node:assert/strict';import {orderExchange,compareExchange,exchangeCategory,EXCHANGE_SORTS} from '../control-panel/public/exchange-order.mjs';
test('all eight orders use numeric grades, canonical rarity and unknown-last handling without mutating stock',()=>{
 const rows=[{id:'9007199254740993',material:'DIAMOND',equipmentMark:10,quality:'very_rare',price:3},{id:'9007199254740992',material:'DIAMOND',equipmentMark:2,quality:'rare',price:2},{id:'1',material:'DIAMOND',price:1},{id:'4',material:'DIAMOND',quality:'relic',equipmentMark:'infinite',price:4}],ids=rows.map(r=>r.id);
 for(const [sort]of EXCHANGE_SORTS)assert.equal(orderExchange(rows,{sort}).length,4);
 assert.equal(orderExchange(rows,{sort:'newest'})[0].id,ids[0]);assert.equal(orderExchange(rows,{sort:'oldest'})[0].id,'1');assert.equal(orderExchange(rows,{sort:'mk_desc'})[0].id,'4');assert.equal(orderExchange(rows,{sort:'mk_asc'})[0].equipmentMark,2);assert.equal(orderExchange(rows,{sort:'rarity_asc'}).at(-1).id,'1');assert.deepEqual(rows.map(r=>r.id),ids);assert.throws(()=>compareExchange('price DESC; DELETE'));
 assert.equal(exchangeCategory({material:'BREAD',category:'farming'}),'food');assert.equal(exchangeCategory({material:'POTION',category:'misc'}),'drinks');assert.equal(exchangeCategory({material:'DIAMOND_SWORD',category:'misc'}),'equipment');
});

test('logs and planks use the separate Wood category',()=>{
 assert.equal(exchangeCategory({material:'STRIPPED_CHERRY_LOG',category:'building'}),'wood');
 assert.equal(exchangeCategory({material:'OAK_PLANKS',category:'building'}),'wood');
 assert.equal(exchangeCategory({material:'OAK_DOOR',category:'building'}),'building');
});
test('colored construction materials are separated from building stock',()=>{
 assert.equal(exchangeCategory({material:'LIGHT_BLUE_STAINED_GLASS_PANE',category:'building'}),'colored');
 assert.equal(exchangeCategory({material:'RED_CONCRETE_POWDER',category:'building'}),'colored');
 assert.equal(exchangeCategory({material:'TERRACOTTA',category:'building'}),'building');
});
test('ornamental building items have a distinct designer category',()=>{
 assert.equal(exchangeCategory({material:'CHISELED_SANDSTONE',category:'building'}),'designer');
 assert.equal(exchangeCategory({material:'WAXED_OXIDIZED_COPPER_GRATE',category:'building'}),'designer');
 assert.equal(exchangeCategory({material:'SANDSTONE',category:'building'}),'building');
});