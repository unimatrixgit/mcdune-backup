// Server-owned mining progression. Material, rarity and enchantments are one template.
export const MINING_TOOL_POLICY='s1-spice-shovels-v1';
const profiles=[
 ['wooden','uncommon',0,0,0],['wooden','uncommon',1,0,0],
 ['stone','uncommon',1,1,0],['stone','rare',2,1,0],
 ['copper','rare',2,2,0],['copper','rare',3,2,1],['iron','rare',3,2,2],
 ['iron','very_rare',4,3,2],['golden','very_rare',4,3,3],
 ['golden','very_rare',5,3,3],['diamond','very_rare',5,4,3],
 ['diamond','legendary',6,4,3],['netherite','legendary',6,4,4],['netherite','legendary',7,4,4]
];
export function miningToolTemplate(mark){
 if(!Number.isInteger(mark)||mark<1||mark>14)throw TypeError('Choose a mining shovel from MK I to MK XIV.');
 const [material,quality,efficiency,unbreaking,fortune]=profiles[mark-1];
 return {policy:MINING_TOOL_POLICY,season:'S1',id:`dr_s1_spice_shovel_mk${mark}`,name:'Spice Harvest Shovel',material:material+'_shovel',minimumMinecraftVersion:material==='copper'?'1.21.9':'1.21.8',quality,equipmentMark:mark,itemClass:'mining-tool',enchantments:{...(efficiency?{efficiency}:{}),...(unbreaking?{unbreaking}:{}),...(fortune?{fortune}:{}),...(mark>=9?{mending:1}:{})}};
}
export const MINING_SHOVELS=Object.freeze(profiles.map((_,i)=>Object.freeze(miningToolTemplate(i+1))));
export const EVERYDAY_ITEMS=Object.freeze({
 imperialCodex:Object.freeze({id:'dr_imperial_codex',quality:'uncommon',equipmentMark:1,itemClass:'menu'}),
 spice:Object.freeze({id:'spice',quality:'uncommon',equipmentMark:1,itemClass:'resource'}),
 refinedSpice:Object.freeze({id:'refined_spice',quality:'rare',equipmentMark:2,itemClass:'consumable'}),
 pollutedRefinedSpice:Object.freeze({id:'polluted_refined_spice',quality:'rare',equipmentMark:3,itemClass:'resource'})
});
