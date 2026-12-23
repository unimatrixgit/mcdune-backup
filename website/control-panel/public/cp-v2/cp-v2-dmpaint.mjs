const labels={clan:'Clan logo',company:'Company logo',character:'Character',seal:'Seals',award:'Awards'};
export async function mountDMPaint(host){
 const link=document.createElement('link');link.rel='stylesheet';link.href='/v2/cp-v2-dmpaint.css';document.head.append(link);
 const root=document.createElement('section');root.className='dmpaint-workspace';host.replaceChildren(root);
 const state=document.createElement('p');state.setAttribute('role','status');state.textContent='Opening DMPaint…';root.append(state);
 let dirty=false;const beforeLeave=event=>{if(dirty){event.preventDefault();event.returnValue='';}};
 try{
  const response=await fetch('/api/dmpaint',{credentials:'same-origin',cache:'no-store'}),data=await response.json();if(!response.ok)throw Error(data.message||'DMPaint is unavailable.');
  const nav=document.createElement('nav');nav.className='dmpaint-modes';nav.setAttribute('aria-label','Design type');
  const frame=document.createElement('iframe');frame.title='DMPaint graphics editor';frame.setAttribute('sandbox','allow-scripts allow-same-origin allow-downloads allow-modals');frame.src='/dmpaint/?mode=clan';
  for(const mode of data.modes){const button=document.createElement('button');button.type='button';button.textContent=labels[mode];button.setAttribute('aria-pressed',String(mode==='clan'));button.onclick=()=>{if(dirty&&!confirm('Download your current design before switching. Leave this drawing?'))return;frame.src='/dmpaint/?mode='+mode;for(const b of nav.children)b.setAttribute('aria-pressed',String(b===button));};nav.append(button);}
  frame.onload=()=>{try{const doc=frame.contentDocument;doc?.addEventListener('pointerdown',()=>{dirty=true;},{once:true});doc?.addEventListener('keydown',()=>{dirty=true;},{once:true});}catch{}};
  state.textContent='Create your artwork, download it, then upload it using your existing clan or company settings.';root.append(nav,frame);window.addEventListener('beforeunload',beforeLeave);
 }catch(error){state.textContent=error.message;}
 return()=>{window.removeEventListener('beforeunload',beforeLeave);root.remove();link.remove();};
}
