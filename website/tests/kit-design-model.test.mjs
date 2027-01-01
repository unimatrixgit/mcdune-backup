import test from 'node:test';import assert from 'node:assert/strict';
import {defaultKitEquipment,remakeKitEquipment,validateKitEquipment,loreLine,KIT_SLOTS} from '../control-panel/public/kit-design-model.mjs';

test('remade kits have distinct rarity heraldry while preserving custom names and lore',()=>{
 const patterns=new Set();for(const quality of ['common','uncommon','rare','very_rare','legendary']){
  const value=remakeKitEquipment({quality,name:'Desert Watch',itemNames:{helmet:'My hood'},lore:['My story','','Last line']});
  patterns.add(value.armor.helmet.trim.pattern);assert.equal(value.armor.helmet.name,'My hood');assert.deepEqual(value.armor.boots.lore.map(l=>l.text),['My story','','Last line']);assert.equal(value.banner.enabled,true);assert.equal(value.banner.patterns.length,2);
 }assert.equal(patterns.size,5);
 const imperial=remakeKitEquipment({quality:'common',office:'emperor'});assert.equal(imperial.armor.helmet.trim.material,'gold');assert.equal(imperial.banner.base,'purple');
});
test('legacy kit migration preserves names and blank lore lines independently for every piece',()=>{
 const old={name:'Desert watch',itemNames:{helmet:'Sentinel hood'},lore:['First line','','Third line']},kit=defaultKitEquipment(old);
 assert.equal(kit.armor.helmet.name,'Sentinel hood');assert.equal(kit.armor.helmet.material,'netherite');assert.equal(kit.armor.boots.lore[1].text,'');kit.armor.helmet.lore[0].text='Changed';assert.equal(kit.armor.boots.lore[0].text,'First line');assert.equal(old.lore[0],'First line');assert.deepEqual(validateKitEquipment(kit),kit);
});
test('structured lore and banner layer order survive the shared game contract',()=>{
 const kit=defaultKitEquipment();kit.armor.chestplate.lore=[loreLine('Water is life.','#bca05b',true,false),loreLine('')];kit.banner={enabled:true,name:'The Golden Standard',base:'black',patterns:[{pattern:'border',color:'yellow'},{pattern:'rhombus',color:'red'}],lore:[loreLine('Carried in service.')]};
 const saved=validateKitEquipment(JSON.parse(JSON.stringify(kit)));assert.deepEqual(saved.banner.patterns,kit.banner.patterns);assert.equal(saved.armor.chestplate.lore[0].color,'#BCA05B');assert.equal(saved.armor.chestplate.lore[0].italic,false);assert.equal(saved.armor.chestplate.lore[1].text,'');
});
test('kit format rejects commands, arbitrary components, oversized lore and invalid trim/banner entries',()=>{
 for(const mutate of [k=>k.armor.helmet.lore=[{...loreLine('x'),clickEvent:{action:'run_command',value:'/op me'}}],k=>k.armor.boots.name='<script>',k=>k.armor.leggings.material='command_block',k=>k.armor.chestplate.trim.pattern='unknown',k=>k.armor.helmet.lore=Array.from({length:7},()=>loreLine('x')),k=>k.banner.patterns=Array.from({length:7},()=>({pattern:'border',color:'red'})),k=>k.banner.patterns=[{pattern:'border',color:'rainbow'}],k=>delete k.armor.helmet]){const kit=defaultKitEquipment();mutate(kit);assert.throws(()=>validateKitEquipment(kit));}
 assert.equal(KIT_SLOTS.length,4);
});
