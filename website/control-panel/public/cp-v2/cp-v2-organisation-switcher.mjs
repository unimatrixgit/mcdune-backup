import {element as el} from './cp-v2-page-template.mjs';
export function clanPageAllowed(record,page){
 if(page==='clan-boards')return record?.capabilities?.boards===true;
 if(page==='clan-mail')return record?.capabilities?.mail===true;
 if(['clan-elections','clan-campaigns','clan-war-exchange'].includes(page))return record?.hasParent!==true;
 return true;
}
export function createOrganisationSwitcher({kind,records,selected,onSelect}){
 if(!document.getElementById('organisation-switcher-style')){const style=document.createElement('link');style.id='organisation-switcher-style';style.rel='stylesheet';style.href=new URL('./cp-v2-organisation-switcher.css',import.meta.url).href;document.head.append(style);}
 const label=el('label',({clan:'Your clans',company:'Your companies',politics:'Political Houses'})[kind]),select=el('select');select.setAttribute('aria-label',({clan:'Choose your clan',company:'Choose your company',politics:'Choose a political House'})[kind]);
 for(const record of records){const option=el('option',record.name+(record.controlMode==='parent'?' · Parent control':''));option.value=record.id;select.append(option);}
 if(!records.length){const empty=el('option','No verified organisation available');empty.value='';select.append(empty);}
 select.value=selected||'';select.disabled=!records.length;select.onchange=()=>onSelect(select.value);label.append(select);
 const root=el('div',undefined,'organisation-switcher organisation-sidebar-switcher'),record=records.find(r=>r.id===selected);
 if(record?.emblem){const image=el('img');image.src=record.emblem;image.alt='';root.append(image);}root.append(label);return root;
}
