import test from 'node:test';
import assert from 'node:assert/strict';
import {MATERIAL_ITEM_GRADES as grades,itemTemplateCatalogue} from '../control-panel/public/item-metadata-policy.mjs';
import {qualityForMark} from '../control-panel/public/equipment-template-policy.mjs';
test('ordinary ores and refined/compressed stock keep availability-based quality',()=>{
 for(const name of ['IRON_ORE','DEEPSLATE_IRON_ORE','RAW_IRON','IRON_INGOT','IRON_BLOCK'])assert.deepEqual(grades[name],{quality:'common',equipmentMark:2,itemClass:'resource'});
 for(const name of ['COAL','COPPER_ORE','RAW_COPPER','COPPER_INGOT','COAL_BLOCK','COPPER_BLOCK'])assert.equal(grades[name].quality,'common');
 assert.equal(grades.GOLD_INGOT.quality,'uncommon');assert.equal(grades.DIAMOND.quality,'rare');assert.equal(grades.NETHERITE_INGOT.quality,'very_rare');
 for(const name of ['IRON_INGOT','GOLD_INGOT','DIAMOND','NETHERITE_INGOT','OAK_LOG','MANGROVE_LOG'])assert.equal(grades[name].quality,qualityForMark(grades[name].equipmentMark));
});

test('rare ore specimens and scarce wood retain useful differences without escalating common building blocks',()=>{
 assert(grades.DEEPSLATE_COAL_ORE.equipmentMark>grades.COAL.equipmentMark);
 for(const name of ['IRON','COPPER','GOLD','DIAMOND'])assert.deepEqual(grades['DEEPSLATE_'+name+'_ORE'],grades[name+'_ORE']);
 for(const suffix of ['LOG','PLANKS','STAIRS','SLAB','FENCE','DOOR'])assert(grades['MANGROVE_'+suffix].equipmentMark>grades['OAK_'+suffix].equipmentMark);
 for(const name of ['STONE','COBBLESTONE','DEEPSLATE','GRANITE','DIORITE','ANDESITE','STONE_BRICKS'])assert.equal(grades[name].quality,'common',name);
 assert.equal(grades.OAK_LOG.quality,'common');assert.equal(grades.MANGROVE_LOG.quality,'uncommon');assert.equal(grades.PALE_OAK_LOG.quality,'rare');
});
test('mob processing advances grades without changing custom item identities',()=>{
 assert.equal(grades.BLAZE_POWDER.equipmentMark,7);
 assert.equal(grades.ENDER_EYE.equipmentMark,8);
 assert.equal(grades.END_CRYSTAL.equipmentMark,9);
 assert.equal(grades.END_CRYSTAL.quality,'very_rare');
 assert.equal(grades.BONE.quality,'uncommon');
 const catalogue=itemTemplateCatalogue();
 assert.equal(catalogue.templates.refined_spice.quality,'rare');
 assert.equal(catalogue.templates.dr_imperial_codex.equipmentMark,1);
});
