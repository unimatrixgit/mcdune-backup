const cpOrigin='https://cp.dunerealms.com';
export const politicalPages={household:['overview','missions','war-room','war-exchange','settings','boards','elections','advertising','job-listings','jobs','naibs','events','commerce','claims','subsidiaries','directory','projects','campaigns','tailor','people','applications'],elections:['house-elections','imperial-elections','election-bene','election-muad_dib','election-guild','election-clan-delegate','election-arrakis','applications','election-boards','electoral-roll'],directory:['all-applications','candidates-emperor','candidates-atreides','candidates-harkonnen','candidates-corrino','candidates-ordos','candidates-fremen','candidates-bene','candidates-muad_dib','candidates-guild','candidates-clan-delegate','candidates-arrakis'],offices:['office-register','imperial-senate','small-council','politics-overview','landsraad','formal-council','imperial-command'],decisions:['decisions-emperor','decisions-house','decisions-bene','decisions-guild','decisions-clan-delegate'],tools:['council-motd','imperial-water','imperial-spice']};
export function governmentRoute(value){if(!value||value==='#')return 'household/overview';const [route,search='']=value.replace(/^#/,'').split('?'),params=new URLSearchParams(search);if(route==='household/missions'&&params.get('view')==='decisions'&&[...params.keys()].every(k=>k==='view')&&params.getAll('view').length===1)return 'household/missions?view=decisions';const parts=route.split('/'),page=parts[1]||parts[0];if(Object.hasOwn(politicalPages,parts[0])&&politicalPages[parts[0]].includes(parts[1]))return parts[0]+'/'+parts[1];for(const [tab,pages]of Object.entries(politicalPages).sort(([a],[b])=>a==='household'?1:b==='household'?-1:0))if(pages.includes(page))return tab+'/'+page;const tab=Object.hasOwn(politicalPages,parts[0])?parts[0]:'elections';return tab+'/'+politicalPages[tab][0];}
export function politicalFrameMessage(event,frame){
 if(event.origin!==cpOrigin||event.source!==frame.contentWindow)return null;
 if(event.data?.type==='dune-embed-size'&&Number.isFinite(event.data.height)&&event.data.height>=100&&event.data.height<=200000)return {height:Math.ceil(event.data.height)};
 if(event.data?.type==='dune-politics-route'){const route=event.data.tab+'/'+event.data.page;if(Object.hasOwn(politicalPages,event.data.tab)&&politicalPages[event.data.tab].includes(event.data.page))return {route};}
 return null;
}
if(typeof document!=='undefined'){
 const frame=document.querySelector('#political-workspace'),register=document.querySelector('#public-register');
 if(frame){
  const show=()=>{const raw=location.hash.slice(1);if(['public-register','imperial','houses','court'].includes(raw)){if(register)register.open=true;return;}const src=cpOrigin+'/politics-cp#'+governmentRoute(raw);if(frame.src!==src)frame.src=src;};
  frame.addEventListener('load',()=>frame.contentWindow?.postMessage({type:'dune-embed-measure'},cpOrigin));window.addEventListener('hashchange',show);
  window.addEventListener('message',event=>{const value=politicalFrameMessage(event,frame);if(value?.height)frame.style.height=value.height+'px';if(value?.route)history.replaceState(null,'','#'+value.route);});show();
 }
}
