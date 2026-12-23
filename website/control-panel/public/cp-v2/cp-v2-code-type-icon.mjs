import {element as el} from './cp-v2-page-template.mjs';
const types={'politics-clan':['Political clan membership','Bound to an active political office deed; separate from decision keys.','gold'],subhouse:['Subhouse founding','Bound to the mother deed; no new independent founding right.','silver'],subsidiary:['Subsidiary founding','Bound to the mother company deed.','silver'],clan:['Clan founding','Silver charter · upgrades a Basic clan to Keyed.','silver'],politics:['Royal appointment','Gold charter · a political appointment grants Royal status.','gold'],company:['Company founding','Separate original founding entitlement for a company.','nav-exchange-v2.webp'],kit:['Kit','Private kit delivery entitlement.','items/office_water.png'],token:['Upgrade Token','Applied to a saved kit in Imperial Tailor.','reward-gold-ingot-transparent-v1.png'],community:['Community reward','An earned community reward.','nav-manual-v2.webp']};
export function createCodeTypeIcon(kind){
 const [name,description,art]=types[kind]||[kind,'Private entitlement.','nav-manual-v2.webp'];
 const details=el('details',undefined,'reward-type'),summary=el('summary'),image=el('span',undefined,'reward-type-image'),text=el('span',name,'reward-type-name'),help=el('p',description,'reward-type-help');
 summary.title=name+' · '+description;summary.setAttribute('aria-label',name+' · details');image.setAttribute('aria-hidden','true');
 if(['silver','gold'].includes(art)){image.classList.add('reward-type-'+art);image.style.backgroundImage='url(https://cp.dunerealms.com/assets/organisation-deed-keys-v1.png)';}else image.style.backgroundImage='url(https://www.dunerealms.com/assets/'+art+')';
 summary.append(image,text);details.append(summary,help);return details;
}

// Shared visual catalogue for private codes and the management register.
const keyAliases={'clan-founding':'clan','company-founding':'company','clan-subhouse':'subhouse','company-subsidiary':'subsidiary','political-clan':'politics-clan','political-appointment':'politics','staff-office-royal':'politics','staff-company-royal':'politics'};
const systemIcons={'board-state':['Organisation board','nav-boards-v2.webp'],'entity-state':['Entity state','esk-key-v1.png'],'system-identity':['System identity','nav-account-v2.webp'],'progression-policy':['Progression policy','exchange-quests-v1.png'],quest:['Quest','exchange-quests-v1.png'],'quest-milestone':['Quest milestone','exchange-quests-v1.png'],'gazette-news':['Gazette publication','nav-home-v2.webp'],'entity-transfer':['Organisation transfer','nav-clan-v2.webp'],'staff-parent-link':['Staff parent link','nav-staff-v2.webp'],'clan-administration':['Clan administration','nav-clan-v2.webp'],'account-test-identity':['Synthetic game identity','nav-account-v2.webp'],'xp-correction':['Experience correction','exchange-quests-v1.png'],'xp-transfer':['Season experience transfer','exchange-quests-v1.png'],'economy-snapshot':['Economic snapshot','imperial-postbank-v2.png'],'project-action':['Project action','nav-manual-v2.webp']};
export function keyTypePresentation(type){
 const code=types[keyAliases[type]||type];if(code)return {label:code[0],art:code[2]};
 const system=systemIcons[type];return system?{label:system[0],art:system[1]}:{label:String(type||'Unclassified key').replaceAll('-',' '),art:'nav-manual-v2.webp'};
}
