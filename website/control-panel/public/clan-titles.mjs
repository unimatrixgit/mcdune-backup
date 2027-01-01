import {faithPOL} from './faith-pol-policy.mjs';
// Shared presentation contract. Titles never grant authority.
const houses={
 atreides:[['Lord / Lady','Ducal Heir','Ducal Consort'],['Duke / Duchess','Ducal Heir','Ducal Consort'],['Duke / Duchess','Ducal Heir','Ducal Consort']],
 harkonnen:[['Lord / Lady','Na-Baron / Na-Baroness','Baronial Consort'],['Baron / Baroness','Na-Baron / Na-Baroness','Baronial Consort'],['Baron / Baroness','Na-Baron / Na-Baroness','Baronial Consort']],
 corrino:[['Lord / Lady','Imperial Heir','Imperial Consort'],['Prince / Princess','Imperial Heir','Imperial Consort'],['Prince Imperial / Princess Imperial','Imperial Heir','Imperial Consort']],
 ordos:[['Factor','Director-Designate','Consort'],['Director','Director-Designate','Consort'],['High Director','Director-Designate','Consort']],
 fremen:[['Sietch Elder','Chosen Successor','Consort'],['Naib','Chosen Successor','Consort'],['Naib of Naibs','Chosen Successor','Consort']],
 guild:[['Guild Agent','Guildmaster-Designate','Consort'],['Navigator','Guildmaster-Designate','Consort'],['Guildmaster','Guildmaster-Designate','Consort']],
 bene:[['Adept','Mother Superior-Designate','Consort'],['Reverend Mother','Mother Superior-Designate','Consort'],['Mother Superior','Mother Superior-Designate','Consort']]
};
export const clanFaction=home=>({kaladam:'atreides',giedermark:'harkonnen',kaiterhof:'corrino',sigmadraken_iv:'ordos',arrakduin:'fremen'})[home]||null;
export function clanTitles({home_world,homeWorld,charterKind='basic',institution}={}){
 const key=institution?.key||institution,faith=faithPOL(key);
 const faction=key==='veiled_concord'?'bene':['spacing_guild','vaerkring'].includes(key)?'guild':clanFaction(home_world||homeWorld);
 const level=charterKind==='royal'?2:['original','keyed'].includes(charterKind)?1:0;
 const pair=(houses[faction]||[['Lord / Lady','Designated Successor','Consort'],['Lord / Lady','Designated Successor','Consort'],['Lord / Lady','Designated Successor','Consort']])[level];
 return {envoy:'Imperial Envoy',arms:({atreides:'Master-at-Arms',harkonnen:'Arms Overseer',corrino:'Master of the Guard',ordos:'Arsenal Director',fremen:'Warleader',guild:'Security Master',bene:'Weapons Master'})[faction]||'Master-at-Arms',owner:faith?.roles.officeholder||pair[0],heir:pair[1],consort:pair[2],officer:faith?.roles.officer||'Officer',member:faith?.roles.member||'Member'};
}
