const el=(tag,text)=>{const node=document.createElement(tag);if(text!==undefined)node.textContent=text;return node;};
export function mountResearchSpecialist(host,{owner,fetcher=fetch}={}){
 const section=el('section');section.className='kitset-specialist';section.append(el('h3','Organisation specialist'));
 const status=el('p','Reading the current appointment…');status.setAttribute('role','status');section.append(status);host.replaceChildren(section);
 if(owner.kind==='clan'){status.textContent='Your Master of Arms appointment is managed in Clan Settings · Deed & Dynasty. Research stays with each specialist and organisation.';return()=>section.remove();}
 const controller=new AbortController();let active=true,busy=false,current=null,uncertain=false;
 const select=el('select');select.setAttribute('aria-label','Organisation specialist');
 const apply=el('button','Save appointment'),refresh=el('button','Refresh appointment');apply.type=refresh.type='button';
 const controls=el('div');controls.className='kitset-toolbar';controls.append(select,apply,refresh);section.append(controls,el('p','The specialist can research and design kits. Rarity and MK unlocks remain personal to that specialist and organisation.'));
 function disabled(){select.disabled=apply.disabled=busy||uncertain||!current?.canManage;refresh.disabled=busy;select.hidden=apply.hidden=current?.canManage!==true;}
 async function load(){
  const response=await fetcher('/api/items/research-specialist?kind='+encodeURIComponent(owner.kind)+'&id='+encodeURIComponent(owner.id),{credentials:'same-origin',cache:'no-store',signal:controller.signal}),data=await response.json();if(!response.ok)throw Error(data.message||'The specialist appointment is unavailable.');if(!active)return;
  current=data;uncertain=false;select.replaceChildren();const none=el('option','No appointed specialist');none.value='';select.append(none);
  for(const person of data.candidates||[]){const option=el('option',person.display_name||person.username);option.value=person.id;select.append(option);}select.value=data.specialist?.id||'';
  status.textContent=data.specialist?'Current specialist: '+(data.specialist.display_name||data.specialist.username):'No specialist is currently appointed. Current deed managers retain their own workshop access.';
 }
 async function read(){if(busy)return;busy=true;disabled();try{await load();}catch(error){if(active&&!controller.signal.aborted)status.textContent=error.message;}finally{busy=false;if(active)disabled();}}
 apply.onclick=async()=>{
  if(busy||uncertain||!current?.canManage)return;busy=true;disabled();status.textContent='Recording the specialist appointment…';
  try{const response=await fetcher('/api/items/research-specialist',{method:'POST',credentials:'same-origin',cache:'no-store',signal:controller.signal,headers:{'content-type':'application/json'},body:JSON.stringify({owner,userId:select.value||null,revision:current.revision,requestId:crypto.randomUUID(),confirmed:true})}),data=await response.json();if(!response.ok)throw Error(data.message||'The appointment was not confirmed.');await load();}
  catch(error){if(active&&!controller.signal.aborted){uncertain=true;status.textContent=error.message+' Refresh the appointment before retrying.';}}
  finally{busy=false;if(active)disabled();}
 };
 refresh.onclick=()=>void read();disabled();void read();return()=>{active=false;controller.abort();section.remove();};
}
