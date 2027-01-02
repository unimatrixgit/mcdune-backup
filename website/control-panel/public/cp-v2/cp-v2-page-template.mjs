// Approved CP V2 page pattern: the existing shell owns TopMainMenu, TopCPMenu, LeftMenu and RightMenu.
// Each page supplies its banner, full-width center panel, and feature TabMenu.
const ASSETS='https://www.dunerealms.com/assets/';
export function element(tag,text,cls){const e=document.createElement(tag);if(text!==undefined)e.textContent=text;if(cls)e.className=cls;return e}
// Bank foundation pattern: one shell banner, no repeated inner title/tab bar.
// Diagnostics and the single reload action stay collapsed after the content.
export function createCPV2ContentPage({host,title,description,artwork='imperial-postbank-v2.png',reload=()=>{}}){
 const root=element('section',undefined,'cp-v2-template-page pb-page');
 if(!applyShellHeading(host,{title,description,artwork})){const header=element('header',undefined,'cp-v2-template-heading');header.append(element('h3',title),element('p',description));root.append(header);}
 const status=element('p','Opening the central bank service…','pb-message');status.setAttribute('role','status');
 const content=element('div',undefined,'pb-content'),details=element('details',undefined,'pb-workspace-details'),summary=element('summary','+ Workspace details'),diagnostics=element('p','Central API · No game bank connection'),reloadButton=element('button','Reload workspace');reloadButton.type='button';reloadButton.onclick=()=>reload();details.append(summary,diagnostics,reloadButton);root.append(status,content,details);host.replaceChildren(root);
 return {root,content,status,details,diagnostics,reloadButton};
}
export function createCPV2Page({title,description='',artwork='nav-staff-v2.webp',tabs=[],onActivate=()=>{},shellHost=null}={}){
 if(!title||!tabs.length)throw new Error('CP V2 page requires a title and feature tabs');
 const root=element('section',undefined,'cp-v2-template-page');const header=element('header',undefined,'cp-v2-template-heading');const img=element('img');img.src=ASSETS+artwork;img.alt='';img.width=54;img.height=54;const titleGroup=element('div');titleGroup.append(element('h3',title),element('p',description));header.append(img,titleGroup);if(!applyShellHeading(shellHost,{title,description,artwork}))root.append(header);
 const nav=element('nav',undefined,'cp-v2-template-tabs');nav.setAttribute('aria-label',title+' features');nav.setAttribute('role','tablist');const panels=element('div',undefined,'cp-v2-template-panels');const buttons=new Map();
 const activate=id=>{for(const tab of tabs){const active=tab.id===id;const b=buttons.get(tab.id);b.setAttribute('aria-selected',String(active));b.tabIndex=active?0:-1;const p=panels.querySelector('[data-tab-id="'+tab.id+'"]');p.hidden=!active}buttons.get(id)?.focus({preventScroll:true});onActivate(id)};
 tabs.forEach((tab,i)=>{if(!/^[a-z0-9-]+$/.test(tab.id))throw new Error('Invalid tab ID');const b=element('button',undefined,'cp-v2-template-tab');b.type='button';b.setAttribute('role','tab');b.setAttribute('aria-controls','cp-v2-panel-'+tab.id);b.id='cp-v2-tab-'+tab.id;const icon=element('img');icon.src=ASSETS+(tab.artwork||artwork);icon.alt='';icon.width=40;icon.height=40;b.append(icon,element('span',tab.label));b.onclick=()=>activate(tab.id);b.onkeydown=e=>{if(!['ArrowLeft','ArrowRight'].includes(e.key))return;e.preventDefault();activate(tabs[(i+(e.key==='ArrowRight'?1:tabs.length-1))%tabs.length].id)};nav.append(b);buttons.set(tab.id,b);const panel=element('section',undefined,'cp-v2-template-panel');panel.dataset.tabId=tab.id;panel.id='cp-v2-panel-'+tab.id;panel.setAttribute('role','tabpanel');panel.setAttribute('aria-labelledby',b.id);panel.hidden=true;panel.append(tab.content||element('p','Feature integration pending.'));panels.append(panel)});root.append(nav,panels);activate(tabs[0].id);return {root,activate,panels};
}

// New pages opt in. Existing pages retain their current layout until the final style batch.
export function applyShellHeading(host,{title,description,artwork}){
 const card=host?.closest('article.card'),hero=host?.closest('#content')?.querySelector(':scope > .hero'),heading=hero?.querySelector('h1');
 if(!card||!hero||!heading)return false;
 heading.textContent=title;const copy=hero.querySelector('p');if(copy)copy.textContent=description;
 const image=hero.querySelector('img');if(image)image.src=ASSETS+artwork;
 for(const duplicate of card.querySelectorAll(':scope > h2, :scope > .hint'))duplicate.remove();
 return true;
}
