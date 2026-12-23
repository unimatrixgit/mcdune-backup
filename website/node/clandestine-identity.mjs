// Reserved institution identities, not account permissions or secret credentials.
export const SMUGGLER_CLAN_ID='b8a5e927-bf75-5f2c-851a-5c025d98b009';
export const SMUGGLER_COMPANY_ID='e0e65286-e00f-57ed-83cf-43d1fb9d24df';
export const isClandestineInstitution=(kind,id)=>['clan','company'].includes(kind)&&String(id||'').toLowerCase()===(kind==='clan'?SMUGGLER_CLAN_ID:SMUGGLER_COMPANY_ID);
export const SMUGGLER_COMPANY_SLUG='tuek-hidden-exchange';
