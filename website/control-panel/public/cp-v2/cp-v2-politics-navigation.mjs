import {POLICY_OFFICES} from './cp-v2-policy-catalogue.mjs';
import {ELECTIONS} from '../political-catalog.mjs';
export const POLITICAL_TABS=Object.freeze([
 {id:'elections',label:'Elections',pages:[['house-elections','Faction Elections'],['imperial-elections','Emperor Elections'],...ELECTIONS.filter(e=>e.kind!=='house'&&e.kind!=='imperial').map(e=>['election-'+e.id,e.label]),['applications','My applications'],['election-boards','Election Board'],['electoral-roll','Electoral Roll']]},
 {id:'directory',label:'Voting Directory',pages:[['all-applications','All applications'],...ELECTIONS.map(e=>['candidates-'+e.id,e.label])]},
 {id:'offices',label:'Offices',pages:[['office-register','Government & Offices'],['imperial-senate','Imperial Senate'],['small-council','Small Council'],['politics-overview','Your Political Record'],['landsraad','Landsraad Assembly'],['formal-council','Faction Council'],['imperial-command','Imperial Council']]},
 {id:'decisions',label:'Decisions & Schemes',pages:POLICY_OFFICES.map(o=>['decisions-'+o.id,o.label])},
 {id:'tools',label:'Tools',pages:[['council-motd','Proclamations'],['imperial-water','Water Rights'],['imperial-spice','Spice Rights']]}
]);
export function politicalRoute(value=''){
 const parts=value.replace(/^#/,'').split('/'),page=parts[1]||parts[0];
 const tab=POLITICAL_TABS.find(t=>t.pages.some(([id])=>id===page));
 if(tab)return {tab:tab.id,page};
 const group=POLITICAL_TABS.find(t=>t.id===parts[0])||POLITICAL_TABS[0];return {tab:group.id,page:group.pages[0][0]};
}
export function politicsDestination(workspace,page){
 const ids=POLITICAL_TABS.flatMap(t=>t.pages.map(([id])=>id));
 if(workspace!=='politics'&&!ids.includes(workspace)&&!(['realm','game'].includes(workspace)&&ids.includes(page)))return null;
 const route=politicalRoute(workspace==='politics'||['realm','game'].includes(workspace)?page||'elections':workspace);
 return 'https://www.dunerealms.com/government.html#'+route.tab+'/'+route.page;
}
