/** Shared presentation order. These fields never authorize payment or item issuance. */
export const EXCHANGE_SORTS=Object.freeze([['newest','Newest first'],['oldest','Oldest first'],['mk_desc','MK: high to low'],['mk_asc','MK: low to high'],['rarity_desc','Rarity: high to low'],['rarity_asc','Rarity: low to high'],['price_asc','Unit price: low to high'],['price_desc','Unit price: high to low']]);
export const EXCHANGE_CATEGORIES=Object.freeze([['all','All categories'],['equipment','Equipment'],['building','Building blocks'],['wood','Wood'],['colored','Colored Blocks'],['designer','Designer Blocks'],['ores','Ores & minerals'],['farming','Farming'],['food','Food'],['drinks','Drinks & alcohol'],['coffee','Coffee'],['seafood','Seafood'],['spice','Spice'],['misc','Other goods']]);
export const validExchangeSort=v=>EXCHANGE_SORTS.some(([id])=>id===v);
export const validExchangeCategory=v=>EXCHANGE_CATEGORIES.some(([id])=>id===v);
const rarities=['common','uncommon','rare','very_rare','legendary','mythic','relic'];
const food=new Set('apple golden_apple enchanted_golden_apple bread cookie cake pumpkin_pie dried_kelp sweet_berries glow_berries melon_slice carrot golden_carrot potato baked_potato poisonous_potato beetroot beef cooked_beef porkchop cooked_porkchop chicken cooked_chicken rabbit cooked_rabbit mutton cooked_mutton cod cooked_cod salmon cooked_salmon tropical_fish pufferfish mushroom_stew beetroot_soup rabbit_stew suspicious_stew rotten_flesh'.split(' '));
export function exchangeCategory(row){
 if(["coffee","seafood"].includes(row.category))return row.category;
 const m=String(row.material||'').replace(/^minecraft:/,'').toLowerCase();
 if(['potion','splash_potion','lingering_potion','milk_bucket','honey_bottle'].includes(m))return 'drinks';
 if(food.has(m))return 'food';
 if(/^(?:chiseled_|(?:waxed_)?(?:exposed_|weathered_|oxidized_)?copper_grate$)/.test(m)||["decorated_pot","flower_pot","bookshelf","chiseled_bookshelf","gilded_blackstone","amethyst_block"].includes(m))return "designer";
 if(/^(?:white|orange|magenta|light_blue|yellow|lime|pink|gray|light_gray|cyan|purple|blue|brown|green|red|black)_(?:wool|carpet|concrete|concrete_powder|terracotta|glazed_terracotta|stained_glass|stained_glass_pane)$/.test(m))return "colored";
 if(/(?:_log|_wood|_stem|_hyphae|_planks)$/.test(m)||["bamboo_block","stripped_bamboo_block","bamboo_mosaic"].includes(m))return "wood";
 if(/(?:_sword|_axe|_pickaxe|_shovel|_hoe|_helmet|_chestplate|_leggings|_boots)$/.test(m)||['bow','crossbow','shield','trident','elytra','mace','fishing_rod','shears','flint_and_steel'].includes(m))return 'equipment';
 if(['equipment','building','ores','farming','spice'].includes(row.category))return row.category;
 return 'misc';
}
function age(a,b){
 const x=String(a.id),y=String(b.id);if(/^\d+$/.test(x)&&/^\d+$/.test(y))return BigInt(x)<BigInt(y)?-1:BigInt(x)>BigInt(y)?1:0;
 const at=Number(a.createdAt||a.created_at)||Date.parse(a.createdAt||a.created_at)||0,bt=Number(b.createdAt||b.created_at)||Date.parse(b.createdAt||b.created_at)||0;return at-bt||x.localeCompare(y);
}
function mark(row){return row.equipmentMark==='infinite'&&row.quality==='relic'?Infinity:Number.isInteger(row.equipmentMark)&&row.equipmentMark>=0&&row.equipmentMark<=14?row.equipmentMark:null;}
export function compareExchange(sort='newest'){
 if(!validExchangeSort(sort))throw Error('Unknown Exchange sort');
 return(a,b)=>{
  if(sort==='oldest')return age(a,b);if(sort==='newest')return age(b,a);
  const key=sort.split('_')[0],descending=sort.endsWith('_desc');let x,y;
  if(key==='mk'){x=mark(a);y=mark(b);}else if(key==='rarity'){x=rarities.indexOf(a.quality);y=rarities.indexOf(b.quality);if(x<0)x=null;if(y<0)y=null;}else{x=Number(a.priceMinor??Number(a.price)*100);y=Number(b.priceMinor??Number(b.price)*100);if(!Number.isFinite(x))x=null;if(!Number.isFinite(y))y=null;}
  if(x===null||y===null)return x===y?age(b,a):x===null?1:-1;
  return (x===y?0:x<y?-1:1)*(descending?-1:1)||age(b,a);
 };
}
export function orderExchange(rows,{sort='newest',category='all'}={}){
 if(!validExchangeCategory(category))throw Error('Unknown Exchange category');
 return rows.map(row=>({...row,itemCategory:exchangeCategory(row)})).filter(row=>category==='all'||row.itemCategory===category).sort(compareExchange(sort));
}
