import {renderClanRegister} from './clan-directory-view.mjs';
export function mountOrganisationRegister(host,kind){
 if(!document.querySelector('link[data-organisation-register]')){const link=document.createElement('link');link.rel='stylesheet';link.href=new URL('./clans.css',import.meta.url).href;link.dataset.organisationRegister='';document.head.append(link);}
 const route=kind==='company'?'companies':'political-houses';let stopped=false;
 const search=document.createElement('input'),results=document.createElement('div'),status=document.createElement('p');
 search.type='search';search.placeholder='Search the register…';search.setAttribute('aria-label','Search organisations');host.replaceChildren(search,status,results);status.textContent='Opening the register…';
 fetch('/api/public/'+route,{cache:'no-store'}).then(async response=>{const data=await response.json();if(!response.ok)throw Error(data.message||'Register unavailable.');if(stopped)return;const rows=data.organisations||[];
  const render=()=>{const q=search.value.trim().toLocaleLowerCase();renderClanRegister(results,rows.filter(r=>[r.name,r.tag,r.owner_name,r.owner_username,r.realm].some(v=>String(v||'').toLocaleLowerCase().includes(q))),{kind});};search.oninput=render;status.hidden=true;render();
 }).catch(error=>{if(!stopped)status.textContent=error.message;});
 return ()=>{stopped=true;search.oninput=null;};
}
