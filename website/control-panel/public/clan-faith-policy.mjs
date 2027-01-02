export const CLAN_FAITH_POLICY=Object.freeze({version:1,offerDurationMs:72*3600000,officeCooldownMs:86400000,clanCooldownMs:7*86400000,conversionGoals:Object.freeze([1,3,5])});
export const CLAN_FAITH_DECISIONS=Object.freeze([
 {id:'BG-CONVERT',office:'veiled_concord',title:'Missionaria Protectiva',faith:'veiled_concord',name:'Old Faith'},
 {id:'NF-CONVERT',office:'muad_dib',title:'Spread the Word of Muad’Dib',faith:'muad_dib',name:'New Faith'}
].map(d=>Object.freeze({...d,level:5,xp:0,cooldownMs:CLAN_FAITH_POLICY.officeCooldownMs,effect:'Invite one clan to '+d.name+'. Its legal owner must consent within 72 hours. One faith per clan; seven days between changes. No ownership, vote or bank rights are transferred.'})));
export const clanFaithDecision=id=>CLAN_FAITH_DECISIONS.find(d=>d.id===id)||null;
