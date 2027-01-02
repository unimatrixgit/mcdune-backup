import {ELECTIONS} from '../political-catalog.mjs';
import {keyTypePresentation} from './cp-v2-code-type-icon.mjs';
const offices={imperial:'emperor',house:'house_leader',bene:'reverent_mother',guild:'guild_leader',clan_delegate:'clan_delegate',naib_chair:'naib_chair'};
export function registerPresentation(section,row){
 if(section==='deeds'){
  const matches=ELECTIONS.filter(e=>offices[e.kind]===row.type&&(!row.faction||e.faction===row.faction));
  if(matches.length===1)return {label:matches[0].label,art:'seals/'+matches[0].seal};
  return {label:row.type==='house_leader'?'House leadership · House not recorded':String(row.type||'Office deed').replaceAll('_',' '),art:'seals/office-landsraad.png'};
 }
 return keyTypePresentation(section==='states'?'entity-state':row.type);
}
