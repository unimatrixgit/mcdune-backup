import {element as el} from './cp-v2-page-template.mjs';
export function mountCompanyEmblem(host,{record,onSaved=()=>{},fetcher=fetch}){
 const controller=new AbortController();let active=true,version=record.emblemVersion||0,busy=false,hasEmblem=!!record.hasEmblem;
 const box=el('section',undefined,'organisation-settings-card'),form=el('form',undefined,'organisation-settings-form'),image=el('img'),file=el('input'),save=el('button','Upload emblem'),remove=el('button','Use placeholder'),status=el('p');
 image.src=record.emblem;image.alt=record.name+' emblem';image.width=128;image.height=128;image.style.objectFit='contain';file.type='file';file.accept='image/png,image/jpeg,image/webp';file.setAttribute('aria-label','Company emblem image');save.type='submit';remove.type='button';status.setAttribute('role','status');
 box.append(el('h3','Company emblem'),image);form.append(file,el('p','Still PNG, JPEG or WebP · maximum 2 MB · displayed on company pages, profiles and the directory.'),save,remove,status);box.append(form);const target=host.querySelector('[role=tabpanel][id$=identity-panel] .organisation-settings-grid')||host;target.append(box);
 const lock=()=>{file.disabled=save.disabled=busy||!record.canManage;remove.disabled=busy||!record.canManage||!hasEmblem;};lock();
 async function send(method){if(busy||!record.canManage)return;const input=file.files[0];if(method==='POST'&&(!input||input.size>2097152)){status.textContent='Choose an image of at most 2 MB.';return;}busy=true;lock();status.textContent='Saving…';try{
  const response=await fetcher('/api/company-emblems/'+encodeURIComponent(record.id),{method,credentials:'same-origin',cache:'no-store',signal:controller.signal,headers:{'If-Match':'"'+version+'"',...(method==='POST'?{'Content-Type':input.type}:{})},...(method==='POST'?{body:input}:{})}),data=await response.json();if(!response.ok)throw Error(data.message||'Image could not be saved.');if(!active)return;version=data.version;hasEmblem=method==='POST';image.src=data.url;Object.assign(record,{emblem:data.url,emblemVersion:version,hasEmblem});onSaved(data);status.textContent='Company emblem saved.';
 }catch(error){if(active)status.textContent=error.message;}finally{busy=false;if(active)lock();}}
 form.onsubmit=e=>{e.preventDefault();void send('POST');};remove.onclick=()=>void send('DELETE');return()=>{active=false;controller.abort();box.remove();};
}
