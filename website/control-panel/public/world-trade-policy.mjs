export const TRADE_WORLDS=Object.freeze([
 {id:'arrakis',house:'fremen',name:'Arrakis'},
 {id:'caladan',house:'atreides',name:'Caladan'},
 {id:'giedi_prime',house:'harkonnen',name:'Giedi Prime'},
 {id:'kaitain',house:'corrino',name:'Kaitain'},
 {id:'sigma_draconis_iv',house:'ordos',name:'Sigma Draconis IV'}
].map(Object.freeze));
const aliases={arrakduin:'arrakis',kaladam:'caladan','giedi-prime':'giedi_prime',giedermark:'giedi_prime',kaiterhof:'kaitain','sigma-draconis-iv':'sigma_draconis_iv','sigmadraken-iv':'sigma_draconis_iv',sigmadraken_iv:'sigma_draconis_iv',guild_lobby:'lobby'};
export function tradeWorld(value){if(typeof value!=='string')return null;const id=aliases[value]||value;return id==='lobby'||id==='salusa_secundus'||TRADE_WORLDS.some(w=>w.id===id)?id:null;}
export const TRADE_COOLDOWN_MS=7*86400000;
export const EMBARGO_DURATION_MS=86400000;
export const TRADE_DECISIONS=Object.freeze([
 ...TRADE_WORLDS.map(w=>Object.freeze({id:({atreides:'ATR',harkonnen:'HAR',corrino:'COR',ordos:'ORD',fremen:'FRE'})[w.house]+'-TRADE',office:w.house,world:w.id,title:'House trade levy',kind:'tax',level:5,cooldownMs:TRADE_COOLDOWN_MS,effect:'Set a 1–5% levy on goods created on '+w.name+'. Deducted from seller proceeds and paid to this House account. Choose 0% to repeal.'})),
 Object.freeze({id:'SG-EMBARGO',office:'spacing_guild',title:'Guild world embargo',kind:'embargo',level:15,cooldownMs:TRADE_COOLDOWN_MS,durationMs:EMBARGO_DURATION_MS,effect:'Suspend Exchange listings and Guild journeys to and from one world for 24 hours. Smuggler routes remain open. Cooldown: seven days.'})
]);
export const tradeDecision=id=>TRADE_DECISIONS.find(d=>d.id===id)||null;
export function tradeTaxMinor(gross,percent){const amount=BigInt(gross);if(amount<0n||!Number.isInteger(percent)||percent<0||percent>5)throw Error('Invalid trade levy');return amount*BigInt(percent)/100n;}
