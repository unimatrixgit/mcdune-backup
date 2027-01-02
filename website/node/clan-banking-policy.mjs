// Ordinary Basic clans use their owner's personal bank. Protected institutions
// retain their separate institutional banking entitlement.
export const clanBankingEligible=row=>!!row.institution_key||['original','royal'].includes(row.charter_kind);
export function restrictBasicClanBanking(context,basicIds,{requirements=new Map()}={}){
 return {...context,entities:context.entities.map(e=>basicIds.has(e.id)?{...e,canActivate:false,canPay:false,bankingRequirement:requirements.get(e.id)||'clan_key',accountRights:e.accountRights?Object.fromEntries(Object.entries(e.accountRights).map(([id,r])=>[id,{...r,canPay:false}])):undefined}:e)};
}
