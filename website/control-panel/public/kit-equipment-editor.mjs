import {KIT_SLOTS,TRIM_PATTERNS,TRIM_MATERIALS,BANNER_COLORS,BANNER_PATTERNS,defaultKitEquipment,remakeKitEquipment,validateKitEquipment,loreLine} from './kit-design-model.mjs';
import {createKitTexturePreview} from './kit-texture-preview.mjs';
const el=(tag,text)=>{const n=document.createElement(tag);if(text!==undefined)n.textContent=text;return n;};
const title=s=>s.replaceAll('_',' ').replace(/\b[a-z]/g,c=>c.toUpperCase());
function field(parent,label,input){const wrap=el('label'),caption=el('span',label);wrap.append(caption,input);parent.append(wrap);return input;}
function select(parent,label,values,value,change){const s=el('select');for(const v of values){const o=el('option',title(v));o.value=v;s.append(o);}s.value=value;s.onchange=()=>change(s.value);return field(parent,label,s);}
export function createKitEquipmentEditor(initial,{onChange=()=>{},kitName=()=>initial.name||'Stillsuit'}={}){
 let equipment=initial.equipment?validateKitEquipment(initial.equipment):remakeKitEquipment(initial),selected='helmet';
 const root=el('section'),nav=el('nav'),panel=el('section'),tooltip=el('aside'),preview=createKitTexturePreview();root.className='kit-equipment-editor';nav.className='kit-equipment-slots';nav.setAttribute('aria-label','Choose a kit item');tooltip.className='kit-minecraft-tooltip';tooltip.setAttribute('aria-live','polite');
 const buttons=new Map();for(const slot of [...KIT_SLOTS,'banner']){const b=el('button',title(slot));b.type='button';b.onclick=()=>{selected=slot;render();};nav.append(b);buttons.set(slot,b);}
 root.append(el('h3','Netherite equipment & heraldry'),el('p','Select each item to choose its name, lore and smithing trim. Banner layers are applied from top to bottom.'),nav,panel);
 function changed(){updatePreview();onChange();}
 function text(parent,label,value,change,max=64){const input=el('input');input.type='text';input.maxLength=max;input.value=value;input.oninput=()=>{input.setCustomValidity('');change(input.value);};return field(parent,label,input);}
 function lore(parent,item){
  const group=el('fieldset'),lines=el('div'),add=el('button','+ Lore line');group.className='kit-item-lore';group.append(el('legend','Item lore'),el('p','Each row is one in-game line. Empty rows preserve spacing.'),lines,add);parent.append(group);add.type='button';
  function renderLines(){lines.replaceChildren();add.disabled=item.lore.length>=6;
   item.lore.forEach((line,index)=>{const row=el('div');row.className='kit-lore-line';const input=text(row,'Line '+(index+1),line.text,value=>{line.text=value;changed();},120);input.placeholder='Lore text · blank for a spacer';input.onpaste=event=>{const pasted=event.clipboardData?.getData('text/plain');if(!pasted?.includes('\n'))return;event.preventDefault();const values=pasted.replaceAll('\r','').split('\n');if(item.lore.length-1+values.length>6||values.some(v=>v.length>120)){input.setCustomValidity('Paste up to six lines of 120 characters.');input.reportValidity();return;}input.setCustomValidity('');item.lore.splice(index,1,...values.map(text=>({...line,text})));renderLines();changed();};const color=el('input');color.type='color';color.value=line.color;color.oninput=()=>{line.color=color.value;changed();};field(row,'Colour',color);
    for(const [key,label] of [['bold','Bold'],['italic','Italic']]){const checkbox=el('input');checkbox.type='checkbox';checkbox.checked=line[key];checkbox.onchange=()=>{line[key]=checkbox.checked;changed();};field(row,label,checkbox);}
    const remove=el('button','Remove');remove.type='button';remove.setAttribute('aria-label','Remove lore line '+(index+1));remove.onclick=()=>{item.lore.splice(index,1);renderLines();changed();};row.append(remove);lines.append(row);
   });
  }
  add.onclick=()=>{if(item.lore.length<6){item.lore.push(loreLine());renderLines();changed();}};renderLines();
 }
 function render(){
  panel.replaceChildren();for(const [slot,button]of buttons)button.setAttribute('aria-pressed',String(selected===slot));
  const item=selected==='banner'?equipment.banner:equipment.armor[selected];panel.append(el('h4',title(selected)));
  text(panel,'Item name',item.name,value=>{item.name=value;changed();});
  if(selected==='banner'){
   const enabled=el('input');enabled.type='checkbox';enabled.checked=item.enabled;enabled.onchange=()=>{item.enabled=enabled.checked;changed();};field(panel,'Include this banner in the kit',enabled);
   select(panel,'Base colour',BANNER_COLORS,item.base,value=>{item.base=value;changed();});
   const layers=el('div'),add=el('button','+ Banner pattern');add.type='button';panel.append(layers,add);
   function renderLayers(){layers.replaceChildren();add.disabled=item.patterns.length>=6;item.patterns.forEach((layer,index)=>{const row=el('div');row.className='kit-banner-layer';row.append(el('strong','Layer '+(index+1)));select(row,'Pattern',BANNER_PATTERNS,layer.pattern,value=>{layer.pattern=value;changed();});select(row,'Colour',BANNER_COLORS,layer.color,value=>{layer.color=value;changed();});for(const [label,move]of [['↑',-1],['↓',1],['Remove',0]]){const b=el('button',label);b.type='button';b.setAttribute('aria-label',label==='Remove'?'Remove banner layer '+(index+1):'Move banner layer '+(index+1)+(move<0?' up':' down'));b.disabled=move<0&&index===0||move>0&&index===item.patterns.length-1;b.onclick=()=>{if(move){const target=index+move;[item.patterns[index],item.patterns[target]]=[item.patterns[target],item.patterns[index]];}else item.patterns.splice(index,1);renderLayers();changed();};row.append(b);}layers.append(row);});}
   add.onclick=()=>{if(item.patterns.length<6){item.patterns.push({pattern:'border',color:'yellow'});renderLayers();changed();}};renderLayers();
  }else{
   panel.append(el('p','Netherite armour · existing quality enchantments remain fixed.'));
   select(panel,'Smithing trim pattern',TRIM_PATTERNS,item.trim.pattern,value=>{item.trim.pattern=value;changed();});select(panel,'Trim material',TRIM_MATERIALS,item.trim.material,value=>{item.trim.material=value;changed();});
   const copy=el('button','Apply this trim to all armour');copy.type='button';copy.onclick=()=>{for(const slot of KIT_SLOTS)equipment.armor[slot].trim={...item.trim};changed();};panel.append(copy);
  }
  lore(panel,item);updatePreview();
 }
 function updateTooltip(){const item=selected==='banner'?equipment.banner:equipment.armor[selected];tooltip.replaceChildren(el('strong',item.name||kitName()+' '+title(selected)));for(const line of item.lore){const p=el('p',line.text||'\u00a0');p.style.color=line.color;p.style.fontWeight=line.bold?'bold':'normal';p.style.fontStyle=line.italic?'italic':'normal';tooltip.append(p);}if(selected!=='banner')tooltip.append(el('small',title(item.trim.pattern)+' trim · '+title(item.trim.material)));}
 function updatePreview(){updateTooltip();void preview.update(equipment);}
 render();return {element:root,preview:preview.element,tooltip,value:()=>structuredClone(equipment),reset(value){equipment=value?validateKitEquipment(value):defaultKitEquipment(initial);render();},refresh:updateTooltip};
}
