import {readFileSync,writeFileSync} from 'node:fs';
import {MATERIAL_ITEM_GRADES} from '../control-panel/public/item-metadata-policy.mjs';
// Scarcity/access progression; compression and smelting do not make everyday resources rare.
const grades={...MATERIAL_ITEM_GRADES};
const grade=(name,mark)=>grades[name]={quality:['common','uncommon','rare','very_rare','legendary'][Math.floor(mark/3)],equipmentMark:mark,itemClass:'resource'};
for(const [ore,product,mark] of [['COAL','COAL',1],['COPPER','RAW_COPPER',1],['IRON','RAW_IRON',2],['REDSTONE','REDSTONE',2],['LAPIS','LAPIS_LAZULI',4],['GOLD','RAW_GOLD',4],['DIAMOND','DIAMOND',7],['EMERALD','EMERALD',7]]){
 grade(ore+'_ORE',mark);grade('DEEPSLATE_'+ore+'_ORE',mark);grade(product,mark);
}
// These rare Silk Touch blocks do not change the ordinary coal/emerald harvest's grade.
grade('DEEPSLATE_COAL_ORE',5);grade('DEEPSLATE_EMERALD_ORE',8);
for(const [material,mark] of Object.entries({CHARCOAL:1,NETHER_QUARTZ_ORE:2,QUARTZ:2,NETHER_GOLD_ORE:4,COPPER_INGOT:1,IRON_INGOT:2,GOLD_INGOT:4,IRON_NUGGET:1,GOLD_NUGGET:3,ANCIENT_DEBRIS:10,NETHERITE_SCRAP:10,NETHERITE_INGOT:11}))grade(material,mark);
delete grades.COPPER_NUGGET;
for(const [base,mark] of Object.entries({COAL:2,RAW_COPPER:2,RAW_IRON:2,RAW_GOLD:5,COPPER:2,IRON:2,GOLD:5,REDSTONE:2,LAPIS:5,DIAMOND:8,EMERALD:8,NETHERITE:11}))grade(base+'_BLOCK',mark);
const stones={STONE:1,COBBLESTONE:1,DEEPSLATE:1,COBBLED_DEEPSLATE:1,GRANITE:1,DIORITE:1,ANDESITE:1,TUFF:1,CALCITE:2,DRIPSTONE_BLOCK:1,BASALT:1,BLACKSTONE:2,NETHERRACK:1,END_STONE:4,SANDSTONE:2,RED_SANDSTONE:2,OBSIDIAN:3,CRYING_OBSIDIAN:5};
for(const [base,mark] of Object.entries(stones)){
 grade(base,mark);
 for(const name of Object.keys(grades))if(!name.endsWith('_ORE')&&(name===base||name.startsWith(base+'_')||name===('POLISHED_'+base)||name.startsWith('POLISHED_'+base+'_')||name===('SMOOTH_'+base)||name.startsWith('SMOOTH_'+base+'_')||name===('CHISELED_'+base)||name.startsWith('CHISELED_'+base+'_')))grade(name,Math.min(14,mark+(name===base?0:1)));
}
const woods={OAK:1,BIRCH:1,SPRUCE:1,JUNGLE:2,ACACIA:2,DARK_OAK:2,CHERRY:3,MANGROVE:4,PALE_OAK:6,CRIMSON:3,WARPED:3,BAMBOO:1};
for(const name of ['STONE_BRICKS','CRACKED_STONE_BRICKS','MOSSY_STONE_BRICKS','CHISELED_STONE_BRICKS','STONE_BRICK_STAIRS','STONE_BRICK_SLAB','STONE_BRICK_WALL','DEEPSLATE_BRICKS','DEEPSLATE_TILES','POLISHED_GRANITE','POLISHED_DIORITE','POLISHED_ANDESITE','POLISHED_BASALT'])grade(name,2);
for(const [wood,mark] of Object.entries(woods)){
 const suffixes=['LOG','WOOD','STEM','HYPHAE','PLANKS','STAIRS','SLAB','FENCE','FENCE_GATE','DOOR','TRAPDOOR','BUTTON','PRESSURE_PLATE','SIGN','HANGING_SIGN','BOAT','CHEST_BOAT'];
 for(const suffix of suffixes)grade(wood+'_'+suffix,mark);
 for(const suffix of ['LOG','WOOD','STEM','HYPHAE'])grade('STRIPPED_'+wood+'_'+suffix,mark);
}
// No fictitious materials enter the native catalogue (species have only one trunk form).
for(const [wood]of Object.entries(woods)){
 const fungus=['CRIMSON','WARPED'].includes(wood);
 for(const suffix of fungus?['LOG','WOOD','BOAT','CHEST_BOAT']:['STEM','HYPHAE']){
  delete grades[wood+'_'+suffix];delete grades['STRIPPED_'+wood+'_'+suffix];
 }
}
for(const name of Object.keys(grades))if(name.startsWith('BAMBOO_')&&['LOG','WOOD','STEM','HYPHAE','BOAT','CHEST_BOAT'].some(s=>name.endsWith('_'+s)))delete grades[name];
delete grades.STRIPPED_BAMBOO_LOG;delete grades.STRIPPED_BAMBOO_WOOD;
for(const name of ['BAMBOO_BLOCK','STRIPPED_BAMBOO_BLOCK','BAMBOO_MOSAIC','BAMBOO_MOSAIC_STAIRS','BAMBOO_MOSAIC_SLAB','BAMBOO_RAFT','BAMBOO_CHEST_RAFT'])grade(name,1);
for(const file of ['website/control-panel/public/item-metadata-policy.mjs','website/web/item-metadata-policy.mjs']){
 let source=readFileSync(file,'utf8');const match=/export const MATERIAL_ITEM_GRADES=Object\.freeze\(\{[\s\S]*?\n\}\);/.exec(source);
 if(!match)throw Error('Missing material policy');source=source.replace(match[0],'export const MATERIAL_ITEM_GRADES=Object.freeze('+JSON.stringify(grades,null,2)+');');writeFileSync(file,source);
}
console.log('Rebalanced',Object.keys(grades).length,'resource grades; custom templates untouched');
