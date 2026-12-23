// Shared syntax only: a readable edition is never proof of ownership or authority.
const legacy=/^(HOUSE|ORG|ITM|KSET|BRD|STAFF-CLAIM|SYS-ID|ESK|ACC-TEST|CLAN-ADM|PRJ|PRG|NEWS|XPC|XPX|ECO-SNAP|ECO|STAFF-LINK|STAFF-COM|STAFF-POL|XFR|CLAN-SUB|COM-SUB|POL-CLAN|QST|QSM|CLAN|COM|POL)-([A-F0-9]{48})$/;
const versioned=/^(HOUSE|ORG|ITM|KSET|BRD|STAFF-CLAIM|SYS-ID|ESK|ACC-TEST|CLAN-ADM|PRJ|PRG|NEWS|XPC|XPX|ECO-SNAP|ECO|STAFF-LINK|STAFF-COM|STAFF-POL|XFR|CLAN-SUB|COM-SUB|POL-CLAN|QST|QSM|CLAN|COM|POL)-(ALPHA|BETA|LIVE)-((?:0|[1-9]\d{0,2})(?:\.(?:0|[1-9]\d{0,2})){3})-(S\d{2,4})-([A-F0-9]{8}(?:-[A-F0-9]{8}){5})$/;
export function parseOrganisationCode(value){
 if(typeof value!=='string'||value.length>128)throw new TypeError('Invalid organisation code');
 const code=value.trim().toUpperCase(),old=code.match(legacy);
 if(old)return {prefix:old[1],canonical:code,edition:null};
 const parts=code.match(versioned);if(!parts)throw new TypeError('Invalid organisation code');
 return {prefix:parts[1],canonical:parts[1]+'-'+parts[5].replaceAll('-',''),edition:{stage:parts[2].toLowerCase(),version:parts[3],season:parts[4]}};
}
export function validateCodeEdition(edition){
 if(!edition||!['alpha','beta','live'].includes(edition.stage)||typeof edition.version!=='string'||!/^(?:0|[1-9]\d{0,2})(?:\.(?:0|[1-9]\d{0,2})){3}$/.test(edition.version)||typeof edition.season!=='string'||!/^S\d{2,4}$/.test(edition.season))throw new TypeError('Invalid J.A.R.V.I.S. edition');
 return {stage:edition.stage,version:edition.version,season:edition.season};
}
export function formatOrganisationCode(value,edition){const parsed=parseOrganisationCode(value),checked=validateCodeEdition(edition),token=parsed.canonical.slice(parsed.prefix.length+1);return [parsed.prefix,checked.stage.toUpperCase(),checked.version,checked.season,...token.match(/.{8}/g)].join('-');}
export function organisationCodeIs(value,prefix){try{return parseOrganisationCode(value).prefix===prefix;}catch{return false;}}
