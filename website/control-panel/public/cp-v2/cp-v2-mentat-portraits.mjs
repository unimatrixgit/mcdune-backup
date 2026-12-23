// One shared atlas for the system profiles and the Mentat Report.
export const MENTAT_ATLAS='mentat-portraits-atlas-v1.png';
export const MENTAT_PORTRAITS=Object.freeze({thufir_hawat:0,piter_de_vries:1,hasimir_fenring:2,roma_atani:3,stilgar:4,jessica_atreides:5,guild_navigator:6});
export function systemPortrait(username){return {atlas:'https://cp.dunerealms.com/assets/'+MENTAT_ATLAS,cell:MENTAT_PORTRAITS[username]??7,columns:4,rows:2};}
export const HOUSE_MENTATS=Object.freeze({atreides:'thufir_hawat',harkonnen:'piter_de_vries',corrino:'hasimir_fenring',ordos:'roma_atani',arrakis:'stilgar',fremen:'stilgar',veiled_concord:'jessica_atreides',bene:'jessica_atreides',spacing_guild:'guild_navigator',guild:'guild_navigator'});
export function mentatFromDeeds(organisations=[]){
 const current=organisations.filter(o=>o.membership&&HOUSE_MENTATS[o.id]);
 const houses=current.filter(o=>['atreides','harkonnen','corrino','ordos','arrakis','fremen'].includes(o.id));
 const candidates=houses.length?houses:current;
 if(candidates.length!==1)return null;const house=candidates[0];return {username:HOUSE_MENTATS[house.id],house:house.name,source:house.membership.source,portrait:systemPortrait(HOUSE_MENTATS[house.id])};
}

export const MENTAT_NAMES=Object.freeze({thufir_hawat:'Thufir Hawat',piter_de_vries:'Piter de Vries',hasimir_fenring:'Count Hasimir Fenring',roma_atani:'Roma Atani',stilgar:'Stilgar',jessica_atreides:'Lady Jessica Atreides',guild_navigator:'Spacing Guild Navigator'});

export function mentatFromCharacterChoice(data){
 if(data?.linked!==true||!['atreides','harkonnen','corrino','ordos','fremen'].includes(data.selection))return null;
 const choice=data.choices?.find(c=>c.id===data.selection),username=HOUSE_MENTATS[data.selection];if(!choice||!username)return null;
 return {username,house:choice.name.split('·')[0].trim(),source:'bound-web-character-selection',portrait:systemPortrait(username)};
}
