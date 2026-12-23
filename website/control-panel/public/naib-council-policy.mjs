export const NAIB_COUNCIL_DECISIONS=Object.freeze([
 {id:'FRE-05',kind:'reject-pax',title:'Reject Imperial Peace',level:50,xp:1200,feeMinor:0,durationMs:null,claimOnly:true,effect:'A current independent Naib who cast a rejecting vote in a genuinely rejected paid Pax Imperialis Council dossier may record the rejection once per declaration, with no fee and 1200 Reputation.'},
 {id:'FRE-07',kind:'petition',title:'Voice of Arrakis',level:15,xp:250,feeMinor:100000,cooldownMs:48*3600000,responseMs:72*3600000,durationMs:null,petitionOnly:true,effect:'A private sietch petition to the current Royal Emperor, with72h for a signed acknowledgement or refusal. Current independent owner, legal sietch funding, Reputation15 and48h seat cooldown. Acknowledgement records receipt and does not create a hearing, law, payment or war.'},
 {id:'FRE-01',kind:'decision',title:'Council Assembly',level:10,xp:200,feeMinor:100000,cooldownMs:86400000,durationMs:null},
 {id:'FRE-02',kind:'defense-coalition',title:'Defend Sietches',level:25,xp:400,feeMinor:1500000,cooldownMs:7*86400000,durationMs:7*86400000},
 {id:'FRE-03',kind:'water-sharing',title:'Water Discipline',level:20,xp:300,feeMinor:250000,cooldownMs:72*3600000,durationMs:7*86400000},
 {id:'FRE-06',kind:'desert-alliance',title:'Desert Alliance',level:30,xp:500,feeMinor:500000,cooldownMs:7*86400000,durationMs:14*86400000}
].map(Object.freeze));
export const NAIB_COUNCIL_DECISION=NAIB_COUNCIL_DECISIONS.find(d=>d.id==='FRE-01');
export const naibDecision=id=>NAIB_COUNCIL_DECISIONS.find(d=>d.id===id)||null;
export const naibProposal=kind=>NAIB_COUNCIL_DECISIONS.find(d=>d.kind===kind&&!d.claimOnly)||null;
