// Shared browser/server contract. Formatting is data, never HTML or commands.
export const KIT_SLOTS=['helmet','chestplate','leggings','boots'];
export const TRIM_PATTERNS=['sentry','dune','coast','wild','ward','eye','vex','tide','snout','rib','spire','wayfinder','shaper','silence','raiser','host','flow','bolt'];
export const TRIM_MATERIALS=['quartz','iron','netherite','redstone','copper','gold','emerald','diamond','lapis','amethyst','resin'];
export const BANNER_COLORS=['white','orange','magenta','light_blue','yellow','lime','pink','gray','light_gray','cyan','purple','blue','brown','green','red','black'];
export const BANNER_PATTERNS=['square_bottom_left','square_bottom_right','square_top_left','square_top_right','stripe_bottom','stripe_top','stripe_left','stripe_right','stripe_center','stripe_middle','stripe_downright','stripe_downleft','small_stripes','cross','straight_cross','triangle_bottom','triangle_top','triangles_bottom','triangles_top','diagonal_left','diagonal_up_right','diagonal_up_left','diagonal_right','circle','rhombus','half_vertical','half_horizontal','half_vertical_right','half_horizontal_bottom','border','curly_border','gradient','gradient_up','bricks','globe','creeper','skull','flower','mojang','piglin','flow','guster'];
const object=v=>v!==null&&typeof v==='object'&&!Array.isArray(v);
const exact=(v,keys)=>object(v)&&Object.keys(v).length===keys.length&&keys.every(k=>Object.hasOwn(v,k));
const text=(v,max)=>typeof v==='string'&&v.length<=max&&!/[\x00-\x1f\x7f<>§]/.test(v);
export function loreLine(text='',color='#AAAAAA',bold=false,italic=false){return {text,color,bold,italic};}
export function validateItemLore(value){
 if(!Array.isArray(value)||value.length>6)throw Error('Use up to six lore lines.');
 return value.map(line=>{
  if(!exact(line,['text','color','bold','italic'])||!text(line.text,120)||!/^#[a-f0-9]{6}$/i.test(line.color)||typeof line.bold!=='boolean'||typeof line.italic!=='boolean')throw Error('Use lore lines of up to 120 characters with valid colours and formatting.');
  return {...line,color:line.color.toUpperCase()};
 });
}
export function defaultKitEquipment(legacy={}){
 const lore=(legacy.lore||[]).slice(0,6).map(line=>loreLine(line));
 return {version:3,armor:Object.fromEntries(KIT_SLOTS.map(slot=>[slot,{material:'netherite',name:legacy.itemNames?.[slot]||'',lore:structuredClone(lore),trim:{pattern:'dune',material:'gold'}}])),banner:{enabled:false,name:'',base:'black',patterns:[],lore:[]}};
}
// Explicit remakes use distinct rarity/faction heraldry; paid snapshots never call this.
export function remakeKitEquipment(legacy={}){
 const result=defaultKitEquipment(legacy),quality=String(legacy.quality||'uncommon').toLowerCase().replaceAll(' ','_');
 const styles={common:['sentry','iron','gray','white'],uncommon:['dune','copper','brown','orange'],rare:['spire','emerald','green','lime'],very_rare:['eye','amethyst','purple','magenta'],legendary:['silence','gold','black','yellow']};
 let [pattern,material,base,color]=styles[quality]||styles.uncommon,emblem='rhombus';
 const identity=[legacy.factionId,legacy.office,legacy.name].filter(Boolean).join(' ').toLowerCase();
 if(/corrino|aerdrecht|emperor/.test(identity)){pattern='spire';material='gold';base='purple';color='yellow';emblem='flower';}
 else if(/atreides|korenholt/.test(identity)){pattern='coast';material='emerald';base='green';color='white';emblem='flower';}
 else if(/harkonnen|harkveen/.test(identity)){pattern='rib';material='redstone';base='black';color='red';emblem='skull';}
 else if(/ordos|oordwijk/.test(identity)){pattern='sentry';material='amethyst';base='green';color='purple';emblem='creeper';}
 else if(/fremen|vrijduin/.test(identity)){pattern='dune';material='lapis';base='blue';color='light_blue';emblem='rhombus';}
 else if(/spacing|guild/.test(identity)){pattern='eye';material='quartz';base='black';color='white';emblem='globe';}
 const accent={iron:'#D8D8D8',copper:'#C77C58',emerald:'#42BD72',amethyst:'#B488D8',gold:'#E5C66D',redstone:'#DE5959',lapis:'#6D93E2',quartz:'#F1EBDC'}[material]||'#D8C58C';
 for(const slot of KIT_SLOTS){
  const item=result.armor[slot];item.trim={pattern,material};
  if(!item.name)item.name=((legacy.name||'Desert Stillsuit')+' · '+slot[0].toUpperCase()+slot.slice(1)).slice(0,64);
  if(!item.lore.length)item.lore=[loreLine('A second skin against the desert.',accent),loreLine(''),loreLine('Woven for the journeys still to come.')];
  else {item.lore[0].color=accent;item.lore[0].bold=true;}
 }
 result.banner={enabled:true,name:((legacy.name||'Desert')+' Standard').slice(0,64),base,patterns:[{pattern:'border',color},{pattern:emblem,color}],lore:[loreLine('The colours of '+(legacy.name||'the caravan')+'.',accent,true),loreLine('Carried in service of the realm.')]};
 return validateKitEquipment(result);
}
export function validateKitEquipment(value){
 if(!exact(value,['version','armor','banner'])||value.version!==3||!exact(value.armor,KIT_SLOTS))throw Error('Choose a complete version 3 kit design.');
 const armor={};
 for(const slot of KIT_SLOTS){
  const piece=value.armor[slot];
  if(!exact(piece,['material','name','lore','trim'])||piece.material!=='netherite'||!text(piece.name,64)||!exact(piece.trim,['pattern','material'])||!TRIM_PATTERNS.includes(piece.trim.pattern)||!TRIM_MATERIALS.includes(piece.trim.material))throw Error('Choose valid netherite armour, trim pattern and trim material.');
  armor[slot]={material:'netherite',name:piece.name.trim(),lore:validateItemLore(piece.lore),trim:{...piece.trim}};
 }
 const banner=value.banner;
 if(!exact(banner,['enabled','name','base','patterns','lore'])||typeof banner.enabled!=='boolean'||!text(banner.name,64)||!BANNER_COLORS.includes(banner.base)||!Array.isArray(banner.patterns)||banner.patterns.length>6)throw Error('Use a banner with a valid base colour and up to six pattern layers.');
 const patterns=banner.patterns.map(layer=>{if(!exact(layer,['pattern','color'])||!BANNER_PATTERNS.includes(layer.pattern)||!BANNER_COLORS.includes(layer.color))throw Error('Choose a valid banner pattern and colour.');return {...layer};});
 return {version:3,armor,banner:{enabled:banner.enabled,name:banner.name.trim(),base:banner.base,patterns,lore:validateItemLore(banner.lore)}};
}
