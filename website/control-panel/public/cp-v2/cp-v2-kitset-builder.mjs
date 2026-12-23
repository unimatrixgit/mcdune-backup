import {itemTemplateCatalogue} from '../item-metadata-policy.mjs';
import {defaultItemDesign,itemDesignTemplate,validateItemDesign} from '../item-design-model.mjs';
import {validateKitset,KITSET_MAX_LINES} from '../kitset-model.mjs';
import {itemRoman,itemWords} from '../item-lore-model.mjs';
import {itemLoreCard} from '../item-lore-view.mjs';
import {createListingCard} from './cp-v2-exchange-cards.mjs';
import {researchUnlocked} from '../organisation-research-policy.mjs';
import {mountResearchSpecialist} from './cp-v2-research-specialist.mjs';
import {mountItemDesigner} from './cp-v2-item-designer.mjs';

const el=(tag,text,cls)=>{const n=document.createElement(tag);if(text!==undefined)n.textContent=text;if(cls)n.className=cls;return n;};
const button=(label,action)=>{const b=el('button',label);b.type='button';b.onclick=action;return b;};
export function mountKitsetBuilder(host,{fetcher=fetch,ownerScope=null}={}){
 if(!document.querySelector('link[data-kitset-builder]')){const css=el('link');css.rel='stylesheet';css.href=new URL('./cp-v2-kitset-builder.css',import.meta.url).href;css.dataset.kitsetBuilder='';document.head.append(css);}
 let research={required:false,claimed:[]},roleKey=null,disposeRole=null;
 let scopes=[],active=true,ready=false,busy=false,id=crypto.randomUUID(),revision=0,items=[],baseline='',drafts=[],definitions=[],page=0,selected=null,disposeEditor=null;
 const controller=new AbortController(),root=el('section',undefined,'kitset-builder');
 const specialist=el('div');
 const status=el('p','Opening your saved kitsets…');status.setAttribute('role','status');
 const owner=el('select');owner.setAttribute('aria-label','Kit owner');
 const name=el('input');name.maxLength=64;name.placeholder='Name your kitset';name.setAttribute('aria-label','Kitset name');
 const saved=el('select');saved.setAttribute('aria-label','Saved kitsets');
 const load=button('Load kitset',()=>{const row=drafts.find(d=>d.id===saved.value);if(row&&discard()){id=row.id;revision=row.revision;name.value=row.design.name;owner.value=row.design.owner.kind+':'+row.design.owner.id;items=structuredClone(row.design.items);baseline=JSON.stringify(value());selected=items[0]?.id||null;status.textContent='Saved kitset revision '+revision+' loaded.';render();}});
 const fresh=button('New kitset',()=>{if(!discard())return;id=crypto.randomUUID();revision=0;items=[];name.value='';baseline='';selected=null;status.textContent='New kitset. Add equipment, weapons, tools or supplies.';render();});
 const toolbar=el('div',undefined,'kitset-toolbar');toolbar.append(owner,name,saved,load,fresh);
 const layout=el('div',undefined,'kitset-layout'),library=el('section'),assembly=el('section');library.append(el('h3','Choose your items'));assembly.append(el('h3','Your kitset'));
 const search=el('input');search.type='search';search.placeholder='Search equipment, weapons and tools';search.setAttribute('aria-label',search.placeholder);
 const rarity=el('select');rarity.setAttribute('aria-label','Filter rarity');for(const q of ['',...new Set(Object.values(itemTemplateCatalogue().templates).map(t=>t.quality))]){const o=el('option',q?itemWords(q):'All rarities');o.value=q;rarity.append(o);}
 const filters=el('div',undefined,'kitset-toolbar');filters.append(search,rarity);const choices=el('div',undefined,'kitset-cards'),pager=el('div',undefined,'kitset-toolbar');library.append(filters,choices,pager);
 const count=el('p'),chosen=el('div',undefined,'kitset-cards'),preview=el('aside',undefined,'kitset-preview');preview.setAttribute('aria-label','Selected item preview');
 const save=button('Save kitset',()=>void persist('save')),generate=button('Create and publish',()=>void persist('publish')),actions=el('div',undefined,'kitset-toolbar');const price=el('input');price.type='number';price.min='0.01';price.max='1000000';price.step='0.01';price.value='1.00';price.setAttribute('aria-label','Kit price in DM');actions.append(price,save,generate);assembly.append(count,chosen,actions,preview);
 layout.append(library,assembly);root.append(el('h3','Kitset workshop'),el('p','Assemble your kit from the same item designs used throughout the Exchange. Save the complete set, then create and publish its Exchange offer.'),toolbar,specialist,status,layout);
 const dialog=el('dialog',undefined,'kitset-item-dialog'),dialogTitle=el('h2','Edit kit item'),editor=el('div'),close=button('Close item editor',()=>dialog.close());dialogTitle.id='kitset-item-title';dialog.setAttribute('aria-labelledby',dialogTitle.id);dialog.append(close,dialogTitle,editor);root.append(dialog);host.replaceChildren(root);
 dialog.addEventListener('close',()=>{disposeEditor?.();disposeEditor=null;editor.replaceChildren();});
 function value(){return validateKitset({version:1,name:name.value,owner:(()=>{const [kind,...id]=owner.value.split(':');return{kind,id:id.join(':')};})(),items});}
 function dirty(){try{return JSON.stringify(value())!==baseline;}catch{return true;}}
 function discard(){return !dirty()||!items.length&&!name.value||window.confirm('Discard unsaved kitset changes?');}
 function edit(design,lineId=null){
  if(busy||!ready)return;if(!lineId&&items.length>=KITSET_MAX_LINES){status.textContent='A kitset supports up to 36 entries.';return;}
  disposeEditor?.();dialogTitle.textContent=lineId?'Edit kit item':'Add item to kitset';
  disposeEditor=mountItemDesigner(editor,{fetcher,initialDesign:design,onApply:updated=>{
   const validated=validateItemDesign(updated);if(!unlocked(validated))throw TypeError('Complete this organisation’s rarity and MK research before adding this item.');
   if(lineId){const row=items.find(i=>i.id===lineId);if(!row)throw Error('Kit item no longer exists.');row.design=validated;selected=lineId;}
   else{const row={id:crypto.randomUUID(),quantity:1,design:validated};items.push(row);selected=row.id;}
   dialog.close();render();
  }});dialog.showModal();
 }
 function unlocked(design){const [kind,...rest]=owner.value.split(':');return !research.required||researchUnlocked(design,new Set(research.claimed),{kind,id:rest.join(':')});}
 function card(design,label,action){const t=itemDesignTemplate(design.templateId);return createListingCard({type:'item',title:design.name,subtitle:itemWords(t.itemClass),image:t.image,item:{...design,title:design.name,material:t.material,image:t.image},facts:[itemWords(design.quality),'MK '+itemRoman(design.equipmentMark)]},{onOpen:action,actionLabel:label});}
 function renderLibrary(){
  const q=search.value.trim().toLowerCase();const templates=Object.keys(itemTemplateCatalogue().templates).filter(id=>id!=="dr_s1_elytra_basic").map(templateId=>({design:defaultItemDesign(templateId),label:'Template'}));
  const rows=[...definitions.map(d=>({design:validateItemDesign(d.design),label:'Saved design'})),...templates].filter(row=>(!rarity.value||row.design.quality===rarity.value)&&[row.design.name,row.design.templateId,row.design.itemClass].join(' ').toLowerCase().includes(q));
  const pages=Math.max(1,Math.ceil(rows.length/8));page=Math.min(page,pages-1);choices.replaceChildren();
  for(const row of rows.slice(page*8,page*8+8)){const node=card(row.design,'Add / edit',()=>edit(row.design));node.dataset.source=row.label;node.querySelector('header small').textContent=row.label;const enabled=unlocked(row.design);node.dataset.researchLocked=String(!enabled);if(!enabled){node.querySelector('footer button').textContent='Research required';node.title='Unlock this rarity and MK in Organisation R&D.';}choices.append(node);}
  if(!rows.length)choices.append(el('p','No matching item designs.'));
  const previous=button('← Previous',()=>{page--;renderLibrary();}),next=button('Next →',()=>{page++;renderLibrary();});previous.disabled=page===0;next.disabled=page>=pages-1;pager.replaceChildren(previous,el('span','Page '+(page+1)+' of '+pages),next);
  for(const b of choices.querySelectorAll('button'))b.disabled=!ready||busy||items.length>=KITSET_MAX_LINES||b.closest('[data-research-locked="true"]')!==null;
 }
 function render(){
  if(!active)return;if(ready&&owner.value&&roleKey!==owner.value){disposeRole?.();roleKey=owner.value;const [kind,...rest]=roleKey.split(':');disposeRole=mountResearchSpecialist(specialist,{owner:{kind,id:rest.join(':')},fetcher});}let valid=true;try{value();}catch{valid=false;}
  save.disabled=!ready||busy||!valid||!dirty();generate.disabled=!ready||busy||!valid||!revision||dirty()||!items.length||!Number.isFinite(Number(price.value))||Number(price.value)<0.01||Number(price.value)>1000000;price.disabled=busy;
  load.disabled=fresh.disabled=saved.disabled=name.disabled=owner.disabled=!ready||busy;
  const scope=scopes.find(s=>s.kind+':'+s.id===owner.value),used=drafts.filter(d=>d.design.owner.kind===scope?.kind&&d.design.owner.id===scope?.id).length;owner.disabled=busy||!ready||revision>0;if(!revision&&scope&&used>=scope.limit)save.disabled=true;
  count.textContent=(scope?used+' / '+scope.limit+' kit designs · ':'')+items.length+' / '+KITSET_MAX_LINES+' entries · '+items.reduce((n,row)=>n+row.quantity,0)+' items · '+(dirty()?'Unsaved changes':revision?'Saved revision '+revision:'New kitset');chosen.replaceChildren();
  if(!items.length)chosen.append(el('p','Add items from the catalogue on the left.'));
  for(const row of items){const node=card(row.design,'Edit item',()=>edit(row.design,row.id)),controls=el('div',undefined,'kitset-line-controls'),quantity=el('input');quantity.type='number';quantity.min=1;quantity.max=64;quantity.step=1;quantity.value=row.quantity;quantity.setAttribute('aria-label','Quantity of '+row.design.name);quantity.disabled=busy;
   quantity.onchange=()=>{const n=Number(quantity.value);if(!Number.isSafeInteger(n)||n<1||n>64){quantity.value=row.quantity;return;}row.quantity=n;render();};
   const peek=button('Preview',()=>{selected=row.id;renderPreview();}),remove=button('Remove',()=>{items=items.filter(i=>i.id!==row.id);render();});peek.disabled=remove.disabled=busy;controls.append(quantity,peek,remove);node.append(controls);node.querySelector('footer button').disabled=busy;chosen.append(node);
  }
  renderPreview();renderLibrary();
 }
 function renderPreview(){const row=items.find(i=>i.id===selected)||items[0];preview.replaceChildren(el('h3','Item preview'));if(row){const t=itemDesignTemplate(row.design.templateId);preview.append(itemLoreCard({...row.design,title:row.design.name,material:t.material,image:t.image}));}else preview.append(el('p','Select an item to preview its lore and attributes.'));}
 async function request(body){const response=await fetcher('/api/items/kitsets',{credentials:'same-origin',cache:'no-store',signal:controller.signal,...(body?{method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify(body)}:{})}),data=await response.json();if(!response.ok)throw Error(data.message||'Kitset unavailable.');return data;}
 function fillSaved(){saved.replaceChildren(el('option','Choose a saved kitset'));saved.firstChild.value='';for(const row of drafts){const o=el('option',row.design.name+' · revision '+row.revision);o.value=row.id;saved.append(o);}saved.value=drafts.some(d=>d.id===id)?id:'';}
 async function persist(action){
  if(busy||!ready||action==='publish'&&(dirty()||!revision||!items.length))return;
  let payload;try{payload={action,id,revision,...(action==='save'?{design:value()}:{priceMinor:Math.round(Number(price.value)*100),confirmed:true})};}catch(error){status.textContent=error.message;return;}
  busy=true;render();status.textContent=action==='save'?'Saving the complete kitset…':'Creating and publishing the saved kitset…';
  try{const result=await request(payload);if(!active)return;if(action==='save'){revision=result.revision;items=structuredClone(result.design.items);name.value=result.design.name;baseline=JSON.stringify(value());drafts=[result,...drafts.filter(d=>d.id!==id)];fillSaved();status.textContent='Kitset revision '+revision+' saved. Create and publish when ready.';}else status.textContent='Kit published on the Exchange. Ingame purchasing opens when kitset delivery is available.';}
  catch(error){if(active&&!controller.signal.aborted)status.textContent=error.message;}finally{busy=false;render();}
 }
 price.oninput=()=>render();search.oninput=rarity.onchange=()=>{page=0;renderLibrary();};name.oninput=owner.onchange=()=>render();
 async function start(){try{const [sets,response]=await Promise.all([request(),fetcher('/api/items/designs',{credentials:'same-origin',cache:'no-store',signal:controller.signal})]);const data=await response.json();if(!response.ok&&response.status!==403)throw Error(data.message||'Item definitions unavailable.');if(response.status===403)data.definitions=[];if(!Array.isArray(sets.kitsets)||!Array.isArray(data.definitions))throw Error('Invalid design register.');if(!active)return;if(!Array.isArray(sets.scopes)||!sets.scopes.length)throw Error('No kit owners available.');research=sets.research||research;scopes=ownerScope?sets.scopes.filter(s=>(s.kind===ownerScope.kind||ownerScope.kind==='politics'&&s.kind==='office')&&s.id===ownerScope.id):sets.scopes;if(!scopes.length)throw Error('Kit design authority for this organisation is unavailable.');for(const scope of scopes){const option=el('option',scope.label+' · '+scope.limit+' designs');option.value=scope.kind+':'+scope.id;owner.append(option);}drafts=ownerScope?sets.kitsets.filter(d=>d.design.owner.kind===ownerScope.kind&&d.design.owner.id===ownerScope.id):sets.kitsets;definitions=data.definitions;fillSaved();ready=true;status.textContent=research.required?'Templates unlock through your own Organisation R&D quests. Visit Gurney Halleck in game to surrender research samples.':'Choose templates or reuse saved item designs. Saving a kitset creates no item keys.';}catch(error){if(active&&!controller.signal.aborted)status.textContent=error.message;}render();}
 render();void start();return()=>{active=false;controller.abort();disposeRole?.();disposeEditor?.();if(dialog.open)dialog.close();root.remove();};
}
