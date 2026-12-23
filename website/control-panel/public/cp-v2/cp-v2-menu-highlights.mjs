// Workspace badges use the existing public badge catalogue and publisher rules.
export function watchMenuHighlights(root,{fetcher=fetch}={}){
 let active=true,items=[];const refresh=()=>{
  for(const link of root.querySelectorAll('[data-menu-href]')){
   const value=items.find(x=>x.href===link.dataset.menuHref)?.badge;let tag=link.querySelector('.dune-new-overlay');
   if(['NEW','UPDATE'].includes(value)){if(!tag){tag=document.createElement('span');tag.className='dune-new-overlay';link.append(tag);}if(tag.textContent!==value)tag.textContent=value;tag.classList.toggle('dune-update-overlay',value==='UPDATE');}else tag?.remove();
  }
 };const observer=new MutationObserver(refresh);observer.observe(root,{childList:true,subtree:true});
 fetcher('/api/menu-badges',{cache:'no-store'}).then(r=>r.ok?r.json():null).then(data=>{if(active&&Array.isArray(data?.items)){items=data.items;refresh();}}).catch(()=>{});
 return()=>{active=false;observer.disconnect();};
}
