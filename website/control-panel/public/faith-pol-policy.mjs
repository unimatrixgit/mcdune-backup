// Lore and presentation over the existing political office/appointment mechanics.
// Titles never establish membership, bank access or election authority.
export const FAITH_POL=Object.freeze({
 veiled_concord:Object.freeze({name:'The Veiled Concord',tradition:'Old Faith',theme:'sisterhood',seal:'veiled-concord-v1.png',roles:Object.freeze({officeholder:'Mother Superior',officer:'Reverend Mother',member:'Sister'})}),
 muad_dib:Object.freeze({name:"Church of Muad’Dib",tradition:'New Faith',theme:'new-faith',seal:'new-faith-v1.png',roles:Object.freeze({officeholder:'Doci',officer:'Prior',member:'Worshipper'})})
});
export const faithPOL=key=>FAITH_POL[key]||null;
export function faithAppointmentRole(officeKey,title){
 const faith=faithPOL(officeKey);if(!faith)return null;
 return ['officer','member'].find(role=>faith.roles[role]===title)||null;
}
