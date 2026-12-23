import {TRADE_WORLDS} from './world-trade-policy.mjs';
export const FAITH_BALLOT_MS=48*3600000;
export const FAITH_LAW_MS=7*86400000;
export const HOUSE_FAITH_DECISIONS=Object.freeze(TRADE_WORLDS.map(w=>Object.freeze({
 id:({atreides:'ATR',harkonnen:'HAR',corrino:'COR',ordos:'ORD',fremen:'FRE'})[w.house]+'-FAITH',office:w.house,world:w.id,
 title:'Missionary law referendum',level:5,xp:0,cost:'0 / 7d',cooldownMs:FAITH_LAW_MS,executionStatus:'house-faith-controller',
 effect:'Ask verified House citizens to allow or prohibit new Old Faith or New Faith conversions on '+w.name+'. Voting lasts 48 hours; a majority of the recorded electorate must vote and more than half of votes must agree. A passed law lasts at most seven days and ends with its source mandate. Existing clan faith and earned rewards remain unchanged.'
})));
export const houseFaithDecision=id=>HOUSE_FAITH_DECISIONS.find(d=>d.id===id)||null;
