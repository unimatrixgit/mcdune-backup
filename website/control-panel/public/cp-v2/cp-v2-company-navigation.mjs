export const COMPANY_MENU=Object.freeze([
 ['overview','Company Dashboard'],['boards','Company Boards'],['people','People & Roles'],['treasury','Treasury'],['commerce','Commerce & Contracts'],['claims','Claims'],['patronage','Patronage'],['subsidiaries','Subsidiaries'],['projects','Projects & Quests'],['settings','Company Settings']
]);
export function companyPage(hash=''){const parts=hash.replace(/^#/,'').split('/');const requested=parts.at(-1),page=['company-patronage','acquisitions'].includes(requested)?'patronage':requested;return COMPANY_MENU.some(([id])=>id===page)?page:'overview';}
