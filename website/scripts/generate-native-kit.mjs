import {mkdir,writeFile} from 'node:fs/promises';
import {resolve} from 'node:path';
import {pathToFileURL} from 'node:url';
import {equipmentTemplate,maximumEquipmentEnchantments,EQUIPMENT_QUALITY_STYLES,qualityForMark} from '../control-panel/public/equipment-template-policy.mjs';
import {defaultKitEquipment,validateKitEquipment} from '../control-panel/public/kit-design-model.mjs';

const label=id=>id.replaceAll('_',' ').replace(/\b[a-z]/g,c=>c.toUpperCase());
const colours=Object.fromEntries(Object.entries(EQUIPMENT_QUALITY_STYLES).map(([id,style])=>[id,style.code]));
const roman=n=>{let out='';for(const [v,s] of [[10,'X'],[9,'IX'],[5,'V'],[4,'IV'],[1,'I']])while(n>=v){out+=s;n-=v;}return out;};
const quote=value=>"'"+value.replaceAll("'","''")+"'";
export function nativeKit({quality='legendary',mark=14,season='S1',equipment=null}={}){
 const template=equipmentTemplate({quality,mark,season});
 const cosmetics=validateKitEquipment(equipment||defaultKitEquipment());
 const pieces=Object.entries(template.enchantments).map(([slot])=>{
  const id=`dr_${season.toLowerCase()}_${quality}_mk${mark}_${slot}`;
  const enchantments=maximumEquipmentEnchantments(template,slot);
  const lore=[`${colours[quality]}${label(quality).toUpperCase()} &8· &fMK ${mark===0?'0':roman(mark)}`,`&8${season} · Imperial Atelier`,'','&7&oForged for the long desert.','',colours[quality]+'▌ ENCHANTMENTS',...Object.entries(enchantments).map(([key,level])=>'&7'+label(key)+' &f'+roman(level))];
  const yaml=[`name: ${quote(colours[quality]+'&lImperial '+label(slot))}`,`material: NETHERITE_${slot.toUpperCase()}`,'lore:',...lore.map(line=>'- '+quote(line)), 'glow: true','disableStack: true','keepItemOnDeath: false','storeItemInfo: false','canBeUsedOnlyByTheOwner: false','cancelEventIfNoPermission: false','keepDefaultAttributes: true','ignoreKeepDefaultAttributesFeature: false','config_5: true','config_update: false','usageFeatures:','  usage: -1','  isRefreshableClean: false','  usageLimit: -1','hiders:','  hideAttributes: false','  hideEnchantments: true','  hideUsage: true','giveFirstJoinFeatures:','  giveFirstJoin: false','itemRarity:','  enableRarity: false','  rarity: EPIC','enchantments:',...Object.entries(enchantments).flatMap(([key,level],i)=>[`  enchantment${i+1}:`,`    enchantment: ${key}`,`    level: ${level}`]),...(!Object.keys(enchantments).length?['  {}']:[]),'activators: {}','variables: {}',''].join('\n');
  const model=`dunerealms:equipment/${quality}_mk${mark}_${slot}`;
  const trim={...cosmetics.armor[slot].trim};
  return {id,slot,model,trim,enchantments,lore,yaml:yaml.replace('lore:\n',`itemModel: ${model}\narmorTrim:\n  pattern: ${trim.pattern.toUpperCase()}\n  material: ${trim.material.toUpperCase()}\nlore:\n`)};
 });
 return {...template,pieces};
}
if(process.argv[1]&&import.meta.url===pathToFileURL(resolve(process.argv[1])).href){
 const [output,quality='legendary',rawMark='14']=process.argv.slice(2);
 if(!output)throw Error('Usage: node tools/generate-native-kit.mjs OUTPUT [quality] [mark]');
 const kit=nativeKit({quality,mark:Number(rawMark)});await mkdir(output,{recursive:true});
 for(const piece of kit.pieces)await writeFile(resolve(output,piece.id+'.yml'),piece.yaml);
 await writeFile(resolve(output,'kit-manifest.json'),JSON.stringify(kit,null,2)+'\n');
 const icons=Array.from({length:15},(_,mark)=>({quality:qualityForMark(mark),mark}));icons.push({quality:'mythic',mark:14});
 await writeFile(resolve(output,'icon-templates.tsv'),icons.map(({quality,mark})=>[quality,mark,EQUIPMENT_QUALITY_STYLES[quality].hex].join('\t')).join('\n')+'\n');
 console.log(JSON.stringify({quality:kit.quality,mark:kit.mark,season:kit.season,items:kit.pieces.map(p=>p.id)}));
}
