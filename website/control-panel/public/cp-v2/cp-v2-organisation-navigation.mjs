export const ORGANISATION_MENU_GROUPS=Object.freeze([
 ['Your organisation',[['overview','Dashboard'],['settings','Settings'],['missions','Missions & Decisions']]],
 ['Organisation affairs',[['boards','Boards'],['events','Events'],['war-room','War Room'],['war-exchange','War Exchange'],['elections','Elections'],['naibs','Council of Naibs']]],
 ['Exchange & recruitment',[['commerce','Exchange'],['patronage','Patronage'],['jobs','Office vacancies'],['advertising','Advertising'],['tailor','Tailor']]],
 ['Estates & relations',[['claims','Claims'],['subsidiaries','Subhouses'],['directory','Directory']]]
]);
export function organisationPage(hash=''){
 if(typeof hash!=='string'||hash.length>300)return null;
 const page=hash.replace(/^#/,'').split('?')[0].split('/').at(-1),aliases={'politics-overview':'overview','dashboard':'overview','company-claims':'claims','company-patronage':'patronage'};
 if(Object.hasOwn(aliases,page))return aliases[page];
 return [...ORGANISATION_MENU_GROUPS.flatMap(([,items])=>items.map(([id])=>id)),'people','applications','mail','projects','campaigns'].includes(page)?page:null;
}
export function organisationPageAllowed(record,page){
 if(record?.capabilities&&((page==='boards'&&record.capabilities.boards!==true)||(page==='mail'&&record.capabilities.mail!==true)))return false;
 if(record?.organisationType!=='passive-order')return true;
 return ['overview','settings','boards','people','claims','directory','events'].includes(page);
}
export function organisationMenuItems(kind){
 if(!['company','politics'].includes(kind))throw TypeError('Unknown organisation workspace');
 const company=kind==='company',base=company?'https://corp.dunerealms.com/#company/':'https://www.dunerealms.com/government.html#household/';
 return ORGANISATION_MENU_GROUPS.flatMap(([,items])=>items.filter(([id])=>company?!['jobs','naibs','war-room','war-exchange'].includes(id):id!=='patronage').map(([id,title])=>({label:company&&id==='subsidiaries'?'Subsidiaries':title,href:base+id,artwork:'https://www.dunerealms.com/assets/'+(company?'guild.webp':'seals/office-landsraad.png')})));
}
