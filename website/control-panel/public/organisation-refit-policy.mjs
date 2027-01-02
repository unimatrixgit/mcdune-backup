import {toolTemplate,TOOL_KINDS} from './tool-template-policy.mjs';
import {equipmentTemplate,qualityForMark,maximumEquipmentEnchantments} from './equipment-template-policy.mjs';

// A preview/validation policy, never inventory evidence or permission to issue gear.
export const ORGANISATION_REFIT_POLICY='organisation-refit-v1';
export const REFIT_COOLDOWN_MS=60_000;
export const REFIT_QUALITIES=Object.freeze(['common','uncommon','rare','very_rare']);
export const REFIT_ORGANISATIONS=Object.freeze(['clan','company','politics']);
export const ORGANISATION_GEAR_STYLE=Object.freeze({name:'#bb77ff',mark:'#bb77ff',minecraft:'&d'});
export const REFIT_UPGRADE_ITEMS=Object.freeze([
 Object.freeze({id:'dr_mark_upgrade',name:'Equipment Refit Template',material:'netherite_upgrade_smithing_template',quality:'uncommon',equipmentMark:1,purpose:'mark'}),
 Object.freeze({id:'dr_quality_upgrade',name:'Quality Refit Template',material:'netherite_upgrade_smithing_template',quality:'rare',equipmentMark:2,purpose:'quality'})
]);
export function refitReputationLevel(mark){
 if(!Number.isInteger(mark)||mark<1||mark>14)throw TypeError('Invalid refit mark.');
 return mark===1?1:mark*2;
}
function profile(kind,mark){
 if(TOOL_KINDS.includes(kind))return toolTemplate(kind,mark);
 if(!['helmet','chestplate','leggings','boots'].includes(kind))throw TypeError('This item has no registered refit ladder.');
 const quality=qualityForMark(mark),template=equipmentTemplate({quality,mark});
 return {quality,equipmentMark:mark,material:'netherite_'+kind,enchantments:maximumEquipmentEnchantments(template,kind)};
}
function organisation(value){
 if(!value||!REFIT_ORGANISATIONS.includes(value.kind)||typeof value.id!=='string'||!/^[a-f0-9-]{36}$/i.test(value.id)||typeof value.tag!=='string'||!/^[A-Za-z0-9_-]{1,16}$/.test(value.tag))throw TypeError('A registered organisation and tag are required.');
 return {kind:value.kind,id:value.id,tag:value.tag};
}
export function organisationRefitPlan(item,{organisation:org,reputationLevel,season,maxMark=14}={}){
 const maker=organisation(org);
 if(!item||typeof item.instanceId!=='string'||!/^[a-f0-9-]{36}:[0-9]{1,4}$/i.test(item.instanceId)||item.amount!==1||!Number.isSafeInteger(item.revision)||item.revision<1)throw TypeError('Surrender one registered original item.');
 if(!/^S[0-9]{1,4}$/.test(season||'')||!Number.isInteger(maxMark)||maxMark<1||maxMark>14)throw TypeError('Current registered season limits required.');
 if(!REFIT_QUALITIES.includes(item.quality))throw TypeError('Legendary, Mythic and Relic items are excluded from ordinary refits.');
 const from=profile(item.kind,item.equipmentMark),to=profile(item.kind,item.equipmentMark+1);
 if(from.quality!==item.quality||from.material!==item.material)throw TypeError('Original item does not match its registered ladder.');
 if(to.equipmentMark>maxMark||!REFIT_QUALITIES.includes(to.quality))throw TypeError('The next tier requires special acquisition, not an ordinary refit.');
 const requiredReputationLevel=refitReputationLevel(to.equipmentMark);
 if(!Number.isSafeInteger(reputationLevel)||reputationLevel<requiredReputationLevel)throw TypeError('Reputation level '+requiredReputationLevel+' required.');
 if(!item.enchantments||typeof item.enchantments!=='object'||Array.isArray(item.enchantments))throw TypeError('Verified item enchantments required.');
 const enchantments={};
 for(const [id,value]of Object.entries(item.enchantments)){
  const before=from.enchantments[id],after=to.enchantments[id];
  if(!Number.isInteger(value)||value<1)throw TypeError('Invalid original enchantment.');
  // Curses remain curses; unknown/custom enchantments require their own adapter.
  if(['vanishing_curse','binding_curse'].includes(id)&&value===1){enchantments[id]=1;continue;}
  if(!Object.hasOwn(from.enchantments,id)||!Object.hasOwn(to.enchantments,id)||!before||!after||value>before)throw TypeError('Enchantment requires a registered refit profile: '+id);
  enchantments[id]=Math.min(after,Math.max(value,Math.ceil(value*after/before)));
 }
 const qualityChanged=from.quality!==to.quality;
 return {policy:ORGANISATION_REFIT_POLICY,requiredReputationLevel,cooldownMs:REFIT_COOLDOWN_MS,
  consume:{original:{instanceId:item.instanceId,revision:item.revision,amount:1},templates:[{id:'dr_mark_upgrade',amount:1},...(qualityChanged?[{id:'dr_quality_upgrade',amount:1}]:[])]},
  output:{...item,amount:1,revision:item.revision+1,material:to.material,quality:to.quality,equipmentMark:to.equipmentMark,enchantments,organisationGear:maker,lastRefitSeason:season},
  history:{instanceId:item.instanceId,fromMark:from.equipmentMark,toMark:to.equipmentMark,fromQuality:from.quality,toQuality:to.quality,organisation:maker,season},
  delivery:'replace-surrendered-instance',qualityChanged};
}
