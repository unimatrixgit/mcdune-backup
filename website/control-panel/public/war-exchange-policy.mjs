// War proposals use the same one-hour calendar blocks as existing bookings.
export const WAR_BLOCK_MS=3600000;
export const WAR_MODES=Object.freeze({
 clan:{label:'Clan vs clan',parties:2,playersPerSide:8},
 world:{label:'World vs world',parties:2,playersPerSide:16},
 universal:{label:'Universal conflict',parties:3,playersPerSide:86},
 religious:{label:'Religious war',parties:3,playersPerSide:86}
});
export const warPartyKey=party=>party.kind+':'+party.id;
export function agreedWarBlock(parties,selections){
 const rows=parties.map(p=>selections.find(s=>s.partyKey===warPartyKey(p)));
 if(rows.some(r=>!r))return null;
 const {startsAt,endsAt}=rows[0];
 return Number.isSafeInteger(startsAt)&&startsAt%WAR_BLOCK_MS===0&&endsAt===startsAt+WAR_BLOCK_MS&&rows.every(r=>r.startsAt===startsAt&&r.endsAt===endsAt)?{startsAt,endsAt}:null;
}
export function warProposalFacts(proposal){
 const mode=WAR_MODES[proposal.mode];
 return [mode?.label||'War proposal',proposal.raidEscalation?'Both complete clan rosters':mode?mode.parties+' sides · '+mode.playersPerSide+' players per side':'',proposal.state==='scheduled'?(proposal.raidEscalation?'Automatic escalation after the third retaliation':proposal.forcedEmperor?'Qualified rebellion scheduled after Imperial deadline':'All parties agreed'):proposal.state==='cancelled'?'Withdrawn':'Awaiting matching calendar blocks'].filter(Boolean);
}
