import {WAR_MODES} from '../war-exchange-policy.mjs';
import {POL_QUEST_BRANCHES} from './cp-v2-pol-quest-catalogue.mjs';
export const WAR_PLANS=Object.freeze([
 {id:'clan',...WAR_MODES.clan,art:'war-maps/clan-frontier-v1.png',seal:'nav-clan-v2.webp',title:'The Clan Front',summary:'Mother clans and their client branches contest registered Home Blocks.',sides:['Clan coalition','Opposing clan coalition'],rules:['8 players on each side; client-clan members join the roster.','Every party selects the same one-hour calendar block.','Each province represents a Home Block. No Imperial intervention.']},
 {id:'world',...WAR_MODES.world,art:'war-maps/world-frontier-v1.png',seal:'seals/house-aerdrecht-v1.png',title:'War of the Worlds',summary:'Two world coalitions, their military clans and hired allies.',sides:['World coalition','Opposing world coalition'],rules:['16 players per side, selected through the political office.','Coalition and hired-clan selections are planned controls.','The Emperor may support one side; his province is purple.']},
 {id:'universal',...WAR_MODES.universal,art:'war-maps/universal-frontier-v1.png',seal:'seals/emperor-v1.png',title:'The Universal Conflict',summary:'Empire, rebellion and countercoalition fight for the Imperium.',sides:['Empire','Rebellion','Countercoalition'],rules:['86 players per side across three coalitions.','Worlds choose their side through the current political office.','The Imperial Home Block is the protected final province.']},
 {id:'religious',...WAR_MODES.religious,art:'war-maps/universal-frontier-v1.png',seal:'seals/new-faith-v1.png',title:'War of Faith',summary:'The Spacing Guild, Church of Muad’Dib and independent worlds.',sides:['Spacing Guild & Emperor','Church of Muad’Dib','Independent world coalition'],rules:['86 players per side; participating worlds and hired clans form coalitions.','The Emperor joins the Spacing Guild.','His final province unlocks only after one challenger holds every other province.']}
]);
export const POL_PLANNING_ART=Object.freeze({
 IMP:{key:'emperor',title:'Imperial Senate',seal:'seals/emperor-v1.png',banner:'political-imperial-chamber-v1.png'},
 ATR:{key:'atreides',title:'House Aerdrecht',seal:'seals/house-aerdrecht-v1.png',banner:'progression/field-mission-v1.webp'},
 HAR:{key:'harkonnen',title:'House Harkveen',seal:'seals/house-harkveen-v1.png',banner:'war-maps/world-frontier-v1.png'},
 COR:{key:'corrino',title:'House Korenholt',seal:'seals/house-korenholt-v1.png',banner:'progression/imperial-court.webp'},
 ORD:{key:'ordos',title:'House Oordwijk',seal:'seals/house-oordwijk-v1.png',banner:'war-maps/clan-frontier-v1.png'},
 FRE:{key:'fremen',title:'Council of Naibs',seal:'seals/office-house_leader.png',banner:'exchange-quests-v1.png'},
 BG:{key:'veiled_concord',title:'Veiled Concord',seal:'seals/veiled-concord-v1.png',banner:'veiled-concord-banner-v1.png'},
 NF:{key:'muad_dib',title:'Church of Muad’Dib',seal:'seals/new-faith-v1.png',banner:'progression/imperial-court.webp'},
 SG:{key:'spacing_guild',title:'Spacing Guild',seal:'seals/office-landsraad.png',banner:'exchange-starport-header-v2.webp'},
 CLD:{key:'clan_delegate',title:'Clan Delegate',seal:'seals/office-house_leader.png',banner:'political-small-council-v1.png'}
});
const additions={
 IMP:[['An Imperial Mandate','Review the political sides and their current office mandates.'],['The Council Must Agree','Coordinate an agreed calendar block with every participating side.'],['The Final Province','Follow the defence of the Imperial Home Block during a universal or religious campaign.']],
 NF:[['The Congregation','Review your current congregation and appointed Priors.'],['Blessed by the Prior','Prepare a faith-service objective around an authorised clan blessing.'],['Defenders of the Faith','Prepare the Church coalition for the War of Faith.']],
 CLD:[['A Voice for the Clans','Gather a common petition from the represented clans.'],['The Shared Mandate','Present the agreed position to the political council.'],['Clans United','Coordinate eligible clan participants for an agreed campaign.']]
};
export function officeMissionPreview(code){
 const art=POL_PLANNING_ART[code]||POL_PLANNING_ART.IMP,branch=POL_QUEST_BRANCHES.find(b=>b.office===code);
 return {code,...art,issuerName:branch?.issuerName||null,quests:branch?.quests||((additions[code]||additions.IMP).map(([title,objective],i)=>({id:'PREVIEW-'+code+'-'+(i+1),title,objective,requires:i?['PREVIEW-'+code+'-'+i]:[]})))};
}
export function officeDecisionPreviews(code){
 const office=POL_PLANNING_ART[code]||POL_PLANNING_ART.IMP,branch=POL_QUEST_BRANCHES.find(b=>b.office===code);
 const planned=[['WORLD','Propose a World Campaign','Prepare a world-war proposal and seek the other side’s agreement.'],['ROSTER','Approve the War Roster','Choose eligible military-clan and client-clan members within the scenario limit.'],['ALLIES','Invite Allied Clans','Prepare coalition or hired-clan terms for an agreed campaign.'],['COALITION','Choose a Universal Coalition','Prepare your world’s preferred side: Empire, Rebellion or Countercoalition.'],['FAITH','Choose a Side in the War of Faith','Review support for the Guild, Church or independent world coalition.']];
 if(code==='IMP')planned.push(['INTERVENE','Imperial Intervention','Support one side in a world war and substitute the Imperial Home Block province. Clan wars are excluded.']);
 return [...(branch?.decisions||[]),...planned.map(([id,title,effect])=>({id:'WAR-'+code+'-'+id,office:code,title,effect,planned:false,xpType:'pol',rewardScope:'war',executionStatus:'war-exchange-controller'}))];
}
export const planningArtAssets=()=>[...new Set([...WAR_PLANS.flatMap(p=>[p.art,p.seal]),...Object.values(POL_PLANNING_ART).flatMap(p=>[p.banner,p.seal])])];
