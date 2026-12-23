export const IMPERIAL_PASSAGE_COOLDOWN_MS=7*24*60*60*1000;
export const PASSAGE_HOUSES=Object.freeze([
 {id:'atreides',name:'House Aerdrecht'},
 {id:'harkonnen',name:'House Harkveen'},
 {id:'corrino',name:'House Korenholt'},
 {id:'ordos',name:'House Oordwijk'},
 {id:'fremen',name:'Fremen'}
].map(Object.freeze));
export const IMPERIAL_PASSAGE_DECISION=Object.freeze({id:'IMP-10',office:'IMP',title:'Grant Arrakis passage',effect:'Select one native House allowed to book normal Guild passage to Arrakis. A new selection replaces the previous grant. Select none to revoke additional passage.',level:0,xp:0,cost:'No charge / 7d',cooldownMs:IMPERIAL_PASSAGE_COOLDOWN_MS});
export function passageHouses(value){
 if(!Array.isArray(value)||value.length>1||value.some(v=>!PASSAGE_HOUSES.some(h=>h.id===v)))throw TypeError('Select at most one of the native Houses.');
 return PASSAGE_HOUSES.filter(h=>value.includes(h.id)).map(h=>h.id);
}
