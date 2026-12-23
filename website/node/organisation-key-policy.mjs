// Single server-side catalogue. Developer capabilities deliberately do not belong
// here: they have no website issuance, receipt or redemption surface.
const player=(prefix,purpose)=>Object.freeze({prefix,purpose,family:'player',operation:'redeem',playerRedeemable:true});
const system=(prefix,purpose,operation='execute')=>Object.freeze({prefix,purpose,family:'system',operation,playerRedeemable:false});
export const KEY_TYPES=Object.freeze({
 'character-allegiance':system('HOUSE','verified-character-allegiance','record'),
 'organisation-action':system('ORG','verified-game-organisation-action','record'),
 'item-definition':system('ITM','versioned-item-definition','record'),
 'kit-definition':system('KSET','versioned-kit-definition','record'),
 'account-test-identity':player('ACC-TEST','synthetic-game-identity'),
 'clan-administration':player('CLAN-ADM','protected-clan-roster-reset'),
 'project-action':system('PRJ','server-project-action'),
 'progression-policy':system('PRG','progression-policy-configuration'),
 'gazette-news':system('NEWS','public-news-record','record'),
 'xp-correction':player('XPC','approved-xp-correction'),
 'xp-transfer':player('XPX','season-xp-transfer'),
 'economy-snapshot':system('ECO-SNAP','immutable-economic-record','record'),
 'economy-operation':system('ECO','verified-economic-operation'),
 'staff-parent-link':system('STAFF-LINK','protected-parent-link'),
 'staff-claim':system('STAFF-CLAIM','home-block-staff-overwrite'),
 'entity-transfer':system('XFR','entity-transfer'),
 'system-identity':system('SYS-ID','system-character-identity','record'),
 'entity-state':system('ESK','entity-state-event','record'),
 'board-state':system('BRD','deed-linked-board-state','record'),
 'quest':system('QST','persistent-quest'),
 'quest-milestone':system('QSM','progression-milestone','record'),
 'staff-office-royal':system('STAFF-POL','protected-office-royal'),
 'staff-company-royal':system('STAFF-COM','company-royal'),
 'clan-subhouse':player('CLAN-SUB','subhouse-founding'),
 'company-subsidiary':player('COM-SUB','subsidiary-founding'),
 'political-clan':system('POL-CLAN','office-membership'),
 'clan-founding':player('CLAN','original-founding'),
 'company-founding':player('COM','original-founding'),
 'political-appointment':player('POL','appointment')
});
export function keyPolicy(type){const value=KEY_TYPES[type];if(!Object.hasOwn(KEY_TYPES,type))throw TypeError('Unknown organisation key type');return value;}
export function privateKeyPresentation(type){const {family,operation,playerRedeemable}=keyPolicy(type);return {family,operation,playerRedeemable,showCode:playerRedeemable};}
