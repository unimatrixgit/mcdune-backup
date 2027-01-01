// Shared quorum and strict-majority rule. Callers supply their actual seat or
// player identity; this does not allocate or consume candidate-election votes.
export function decisionBallotOutcome(choices,seats,votes){
 if(!Number.isInteger(seats)||seats<1||votes.length>seats||new Set(votes.map(v=>v.identity)).size!==votes.length||votes.some(v=>!v.identity||!choices.includes(v.choice)))throw Error('Ballot records require review.');
 const quorum=Math.floor(seats/2)+1,counts=Object.fromEntries(choices.map(choice=>[choice,votes.filter(v=>v.choice===choice).length])),winner=choices.find(choice=>counts[choice]>votes.length/2)||null;
 return{quorum,participation:votes.length,counts,result:votes.length<quorum?'no_quorum':winner||'not_adopted'};
}
