import {itemMaterialIcon,itemLoreModel,itemPublicHref} from './item-lore-model.mjs';
const el=(tag,text,className)=>{const n=document.createElement(tag);if(text!==undefined)n.textContent=text;if(className)n.className=className;return n;};
export function itemLoreStyles(){if(document.querySelector('link[data-item-lore]'))return;const css=el('link');css.rel='stylesheet';css.href=new URL('./item-lore.css',import.meta.url).href;css.dataset.itemLore='';document.head.append(css);}
function section(title,rows,missing,cls=''){const box=el('section',undefined,'item-lore-section '+cls);box.append(el('h3',title));if(!rows.length)box.append(el('p',missing,'item-lore-missing'));else{const dl=el('dl');for(const row of rows){const pair=el('div');pair.append(el('dt',row.name),el('dd',row.value||row.level));dl.append(pair);}box.append(dl);}return box;}
export function itemLoreCard(record,{compact=false}={}){
 itemLoreStyles();const item=itemLoreModel(record),card=el('article',undefined,'item-lore-card'+(compact?' item-lore-compact':''));card.dataset.quality=item.quality||'unknown';
 const art=el('div',undefined,'item-lore-art'),scene=el('img');scene.src="https://www.dunerealms.com/assets/item-card-banner.png";scene.alt='';scene.loading='lazy';art.append(scene);card.append(art);
 const name=el('header',undefined,'item-lore-name'),icon=el('img');icon.src=item.icon;icon.alt='';icon.width=icon.height=64;icon.onerror=()=>{const fallback=itemMaterialIcon(item.material);if(fallback&&icon.src!==fallback){icon.src=fallback;return;}icon.onerror=null;icon.hidden=true;};name.append(icon,el('h2',item.title));card.append(name);
 const identity=el('div',undefined,'item-lore-identity');identity.append(el('strong',item.qualityLabel),el('em',item.markLabel));card.append(identity);
 if(item.organisationGear){card.dataset.organisationGear=item.organisationGear.kind;card.append(el('small',item.organisationGear.tag+' · Organisation equipment','item-lore-organisation'));}
 if(item.season)card.append(el('small',item.season,'item-lore-season'));
 const lore=el('div',undefined,'item-lore-story');if(item.lore.length)for(const line of item.lore)lore.append(el('p',line||'\u00a0'));else if(!item.nativeMetadata)lore.append(el('p','No lore has been published for this item.','item-lore-missing'));if(lore.childNodes.length)card.append(lore);
 if(item.enchants.length||!item.nativeMetadata)card.append(section('Enchantments',item.enchants,'Item enchantments have not been published.'));
 if(item.stats.length||!item.nativeMetadata)card.append(section('Stats',item.stats,'Item-specific stats have not been published.','item-lore-stats'));
 if(compact&&item.href){const link=el('a','View item →','item-lore-details');link.href=itemPublicHref(record);card.append(link);}return card;
}
let sequence=0,openPreview=null,outsideInstalled=false;
export function attachItemLore(image,record){
 itemLoreStyles();const item=itemLoreModel(record),wrap=el('div',undefined,'item-lore-anchor'),trigger=el('button',undefined,'item-lore-trigger'),popover=el('aside',undefined,'item-lore-popover');
 trigger.type='button';trigger.setAttribute('aria-label','Preview '+item.title);trigger.setAttribute('aria-expanded','false');popover.id='item-lore-preview-'+(++sequence);popover.hidden=true;popover.setAttribute('popover','manual');popover.setAttribute('role','dialog');popover.setAttribute('aria-label',item.title+' preview');trigger.setAttribute('aria-controls',popover.id);trigger.append(image);popover.append(itemLoreCard(record,{compact:true}));wrap.append(trigger,popover);
 if(!outsideInstalled){document.addEventListener('pointerdown',event=>{if(openPreview&&!openPreview.wrap.contains(event.target)&&!openPreview.popover.contains(event.target))openPreview.close();});outsideInstalled=true;}
 const nativePopover=typeof popover.showPopover==='function';
 let timer,suppressFocus=false;function close(){clearTimeout(timer);if(nativePopover&&popover.matches(':popover-open'))popover.hidePopover();popover.hidden=true;if(!nativePopover&&!wrap.contains(popover))wrap.append(popover);trigger.setAttribute('aria-expanded','false');if(openPreview?.wrap===wrap)openPreview=null;}
 function position(){const r=trigger.getBoundingClientRect(),vw=Math.min(innerWidth,document.documentElement.clientWidth||innerWidth),vh=Math.min(innerHeight,document.documentElement.clientHeight||innerHeight),width=Math.min(360,vw-24);popover.style.width=width+'px';popover.style.left=Math.max(12,Math.min(vw-width-12,r.right+12))+'px';popover.style.top=Math.max(12,Math.min(vh-popover.offsetHeight-12,r.top))+'px';}
 function open(){clearTimeout(timer);if(openPreview?.wrap!==wrap)openPreview?.close();openPreview={wrap,popover,close};popover.hidden=false;if(nativePopover&&!popover.matches(':popover-open'))popover.showPopover();else if(!nativePopover)document.body.append(popover);trigger.setAttribute('aria-expanded','true');position();}
 function later(){clearTimeout(timer);timer=setTimeout(()=>{if(!wrap.matches(':hover')&&!popover.matches(':hover')&&!wrap.contains(document.activeElement)&&!popover.contains(document.activeElement))close();},150);}
 trigger.onmouseenter=open;trigger.onfocus=()=>{if(!suppressFocus)open();suppressFocus=false;};trigger.onclick=open;trigger.setAttribute('aria-haspopup','dialog');wrap.onmouseleave=later;wrap.onfocusout=later;popover.onmouseenter=()=>clearTimeout(timer);
 wrap.onkeydown=popover.onkeydown=event=>{if(event.key==='Escape'){event.stopPropagation();close();if(document.activeElement!==trigger){suppressFocus=true;trigger.focus();}}};
 return wrap;
}
