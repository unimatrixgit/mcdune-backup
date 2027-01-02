// Universal public catalogue: used by the tariff guide and CP previews.
// Publication is not activation of claims, billing or organisation status.
export const CLAIM_TARIFF_VERSION='claims-1.0.0.9-v1';
export const CLAIM_TARIFF_STATUS='planned';
const base=[
 ['BC_T0',1,0],['BC_T1',2,200],['BC_T2',3,400],['BC_T3',4,600],
 ['KC_T0',4,500],['KC_T1',6,800],['KC_T2',9,1200],['KC_T3',12,1600],['KC_T4',16,2200],
 ['RC_T0',16,1800],['RC_T1',20,2400],['RC_T2',25,3000],['RC_T3',36,4400]
];
export const CLAIM_ORGANISATIONS=Object.freeze({clan:Object.freeze({name:'Clans',description:'Standard clan claim limits and fees.',sizeNumerator:1,costNumerator:2}),company:Object.freeze({name:'Companies',description:'1.5× claim capacity and 1.5× fees.',sizeNumerator:1.5,costNumerator:3}),protected:Object.freeze({name:'Protected Houses',description:'1.5× claim capacity and half the standard fees. Protected institutions such as Spacing Guild.',sizeNumerator:1.5,costNumerator:1})});
export function claimTariffs(kind='clan'){
 const organisation=CLAIM_ORGANISATIONS[kind];if(!organisation)throw new TypeError('Unknown claim organisation');
 return base.map(([code,chunks,upkeepMinor],index)=>Object.freeze({code:kind==='company'?code.replace('C_','CO_'):kind==='protected'?'P'+code:code,displayName:claimDisplayName(code),stage:code.startsWith('BC')?'Basic':code.startsWith('KC')?'Keyed':'Royal',chunks:Math.floor(chunks*organisation.sizeNumerator),upkeepMinor:upkeepMinor*organisation.costNumerator/2,unlockMinor:index?(10*upkeepMinor+2000*(chunks-base[index-1][1]))*organisation.costNumerator/2:0,requirement:code==='KC_T0'?(kind==='company'?'COM-key':'CLAN-key'):code==='RC_T0'?'Political appointment + POL-key':null}));
}
export const claimMoney=minor=>(minor/100).toFixed(2)+' DM';

export const CLAIM_REVENUE_SYSTEM_KEY='sys_tax_treasury';
export const BASIC_POLITICAL_NOTICE='Basic has no conquest, organisation political powers or House candidacy. Personal citizen votes remain unchanged.';
export const ORGANISATION_TRANSFER_NOTICE='Planned voluntary Transfer of Power: sale price must cover current debt payoff. Settle debts first; credit the remaining price to the daughter account and tax to the Tax treasury. Both leaders may apply for credit on the daughter; the daughter remains the debtor.';

export const CLAIM_NAMES=Object.freeze({BC_T0:'Desert Encampment',BC_T1:'Sietch Hamlet',BC_T2:'Oasis Settlement',BC_T3:'Sietch Hold',KC_T0:'House Outpost',KC_T1:'Desert Stronghold',KC_T2:'House Fief',KC_T3:'Great House Keep',KC_T4:'Planetary Bastion',RC_T0:'Royal Fief',RC_T1:'Palatine Domain',RC_T2:'Dynastic Seat',RC_T3:'Royal Citadel'});
export const claimDisplayName=code=>CLAIM_NAMES[String(code||'').replace(/^P/,'').replace('CO_','C_')]||'Unregistered charter';
