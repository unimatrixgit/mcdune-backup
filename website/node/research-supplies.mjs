import {researchId,researchNode,RESEARCH_COOLDOWN_MS} from '../control-panel/public/organisation-research-policy.mjs';
import {REFIT_UPGRADE_ITEMS} from '../control-panel/public/organisation-refit-policy.mjs';
import {defaultItemDesign,itemDesignTemplate} from '../control-panel/public/item-design-model.mjs';

// Repeat episodes remain ordinary research quests, with the existing sample
// receipt and global specialist cooldown. No new delivery queue or command.
const TYPES=[{suffix:'TM',token:'dr_mark_upgrade',material:'iron_ingot',requires:['mark',1]},
 {suffix:'TQ',token:'dr_quality_upgrade',material:'diamond',requires:['quality',2]}];
function prefix(owner,type){return researchId(owner,researchNode('mark',0)).replace(/M0$/,'')+type.suffix+'-';}
export function supplyDefinition(owner,type,episode,{season='S01'}={}){
 const policy=TYPES.find(t=>t.suffix===type),token=REFIT_UPGRADE_ITEMS.find(t=>t.id===policy?.token);
 if(!policy||!token||!Number.isSafeInteger(episode)||episode<1||episode>999999)throw TypeError('Registered research supply episode required.');
 const id=prefix(owner,policy)+episode;if(id.length>64)throw TypeError('Research supply identity exceeds its bound.');
 return {id,owner,season,kind:'supply',tier:episode,tokenId:token.id,title:owner.label+' · Make '+token.name+' · '+episode,
  objective:'As this organisation’s current specialist, surrender 8 '+policy.material.replaceAll('_',' ')+' at Gurney’s quartermaster to receive one '+token.name+'. Claim the quest for 25 Reputation XP, 5 Personal XP and 10 DM to the organisation. Repeatable after claiming; one hour between research claims.',
  branch:'rd',metric:id.toLowerCase(),target:1,requires:[researchId(owner,researchNode(...policy.requires))],requiresAny:[],revision:1,
  research:true,verifiedOnly:true,optional:false,issuer:'gurney_halleck',issuerName:'Gurney Halleck',xpType:'pol',executionRequirements:{website:true,minecraft:true},
  reputationLevel:policy.requires[0]==='quality'?12:2,samples:[{material:policy.material,quantity:8}],xp:25,personalXP:5,amountMinor:1000,cooldownMs:RESEARCH_COOLDOWN_MS};
}
export async function researchSupplyDefinitions(store,actor,owner,{season='S01',requestedDefinitionId=null}={}){
 const definitions=[];
 for(const type of TYPES){
  const start=prefix(owner,type),rows=await store.query('SELECT definition_id,state FROM jarvis_pol_quest_states WHERE account_id=? AND season_id=? AND definition_id LIKE ?',[actor.id,season,start+'%']);
  let last=0;const existing=new Set();
  for(const row of rows){if(!row.definition_id.startsWith(start))continue;const suffix=row.definition_id.slice(start.length);if(!/^[1-9]\d{0,5}$/.test(suffix))throw Error('Research supply history requires review.');const episode=Number(suffix);existing.add(row.definition_id);if(row.state==='claimed')last=Math.max(last,episode);}
  definitions.push(supplyDefinition(owner,type.suffix,last+1,{season}));
  if(requestedDefinitionId&&existing.has(requestedDefinitionId)&&requestedDefinitionId!==start+(last+1))definitions.push(supplyDefinition(owner,type.suffix,Number(requestedDefinitionId.slice(start.length)),{season}));
 }
 return definitions;
}
export function supplyItemDefinition(id){
 if(!REFIT_UPGRADE_ITEMS.some(t=>t.id===id))throw TypeError('Registered upgrade template required.');
 return {design:defaultItemDesign(id),template:itemDesignTemplate(id)};
}
