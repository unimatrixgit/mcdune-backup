import {createCPV2ContentPage} from './cp-v2-page-template.mjs';
import {renderDunemarkCollection} from './dunemark-catalogue.mjs';
export function mountDunemarkCollection(host){
 const frame=createCPV2ContentPage({host,title:'The Dunemark Collection',description:'Federal Imperial Reserve · Banknotes, coins and commemorative editions.'});
 frame.status.hidden=true;frame.details.hidden=true;
 const style=document.createElement('link');style.rel='stylesheet';style.href='https://www.dunerealms.com/dunemark-collection.css';
 frame.root.prepend(style);frame.content.innerHTML=renderDunemarkCollection();
 // CP reserves the URL hash for workspace routes. Collection links scroll locally.
 for(const link of frame.content.querySelectorAll('.dm-jump a'))link.onclick=event=>{event.preventDefault();const id=link.getAttribute('href');if(/^#dm-[a-z-]+$/.test(id))frame.content.querySelector(id)?.scrollIntoView({behavior:'smooth',block:'start'});};
 return()=>frame.root.remove();
}
