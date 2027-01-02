import test from 'node:test';
import {createHash} from 'node:crypto';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {recipeCatalogue} from '../scripts/recipe-catalogue.mjs';
import {regionalCookbook} from '../scripts/regional-cookbook.mjs';
const data=JSON.parse(readFileSync(new URL('../data/cookbook/regional-cooking.json',import.meta.url)));

test('salt is mined on both coastal worlds and hazelnut pods explain native planting and yield',()=>{
 const recipes=recipeCatalogue(),salt=recipes.find(r=>r.id==='sea_salt'),nuts=recipes.find(r=>r.id==='hazelnuts');
 assert.equal(salt.station,'Harvest');assert.equal(salt.amount,9);assert.deepEqual(salt.inputs,[]);assert.deepEqual(salt.productionWorlds,['caladan','kaitain']);assert.match(salt.notes,/old water-bucket recipe is removed/);
 assert.match(nuts.notes,/oak logs/);assert.match(nuts.notes,/ripe pods yield 3/);
});

test('all regional products retain exact recipes, ingredient counts, origin, icons and authored metadata',()=>{
 const recipes=recipeCatalogue(),regional=recipes.filter(r=>r.collection==='Cooking & Baking Beta');
 const masonry=regional.filter(r=>r.id.startsWith('macerator_crush_masonry_'));
 assert.equal(masonry.length,27);
 for(const r of masonry){
  assert.deepEqual(r.machineIds,['flour_mill']);
  assert.equal(r.amount,1);
  assert.equal(r.inputs.length,1);
  assert.equal(r.productionWorlds.length,6);
 }
 const resin=regional.find(r=>r.id==='macerator_crush_pale_oak_pallet');
 assert.equal(resin.inputs[0].id,'pale_oak_log_pallet');
 assert.equal(resin.output.id,'resin_clump');
 assert.equal(resin.amount,12);
 assert.equal(resin.productionWorlds.length,6);
 const clay=regional.find(r=>r.id==='macerator_crush_clay');
 assert.deepEqual(clay.machineIds,['flour_mill']);
 assert.deepEqual(clay.inputs.map(i=>i.id),['clay']);
 assert.equal(clay.output.id,'clay_ball');
 assert.equal(clay.amount,4);
 assert.equal(clay.productionWorlds.length,6);
 const grind=regional.find(r=>r.id==='macerator_crush_gravel_dust');
 const smelt=regional.find(r=>r.id==='macerator_stone_dust_cobblestone');
 assert.equal(grind.inputs[0].id,'gravel');
 assert.equal(grind.output.id,'stone_dust');
 assert.equal(smelt.inputs[0].id,grind.output.id);
 assert.equal(smelt.output.id,'cobblestone');
 const gravel=regional.find(r=>r.id==='flint_to_gravel');
 assert.equal(gravel.amount,2);
 assert.equal(gravel.output.id,'gravel');
 assert.deepEqual(gravel.grid.map(slot=>slot?.id??null),['flint','flint',null,'flint','flint',null,null,null,null]);
 assert.equal(regional.length,data.items.length+90+masonry.length);assert.equal(new Set(recipes.map(r=>r.id)).size,recipes.length);
 assert.ok(data.items.every(row=>row.lore.every(line=>line.trim())));
 for(const spec of data.items){const r=regional.find(r=>r.id===spec.id);assert.ok(r);assert.equal(r.world,spec.world);assert.equal(r.output.equipmentMark,spec.mark);assert.equal(r.output.quality,spec.quality);assert.deepEqual(r.output.lore,spec.lore);assert.equal(r.output.icon,'/recipe-icons/'+spec.icon);
  assert.equal(r.inputs.length,spec.inputs.reduce((n,i)=>n+i.amount,0));
  assert.match(r.notes,/every server/);assert.match(r.notes,/Production:/);
  if(spec.inputs.some(i=>i.id==='minecraft:potion'))assert.match(r.notes,/plain water/);
 }
});

test('alcohol odds and bounded drunkenness are displayed with bounded hydration; mooshroom grade stays V',()=>{
 const r=recipeCatalogue();
 for(const s of data.items.filter(i=>i.alcohol)){const v=r.find(i=>i.id===s.id);assert.ok(s.hydration>0&&s.hydration<=22);assert.match(v.notes,new RegExp(Math.round(s.alcohol.chance*100)+'%'));assert.ok(v.output.stats.some(x=>x.label==='Drunkenness chance'));assert.ok(v.output.stats.some(x=>x.label==='Hydration restored'));assert.ok(s.alcohol.nauseaSeconds<=60);}
 for(const s of data.items.filter(i=>i.id.startsWith('mooshroom_')||i.id.startsWith('mycelium_')))assert.equal(r.find(i=>i.id===s.id).output.equipmentMark,5);
 assert.equal(r.find(i=>i.id==='spice_beer').world,'arrakis');assert.equal(r.find(i=>i.id==='potato_vodka').world,'giedi_prime');
});

test('legacy Arrakis recipes are kept once while malformed or forged regional definitions fail build',()=>{
 const all=recipeCatalogue(),legacy=all.filter(r=>!r.collection&&r.id!=='stone_burner');
 assert.equal(legacy.length,50);assert.equal(all.filter(r=>r.id==='spice_bread-smoker').length,1);
 const alter=f=>{const d=structuredClone(data);f(d);return ()=>regionalCookbook(legacy,d);};
 assert.throws(alter(d=>d.items[0].inputs[0].id='nonexistent_ingredient'),/Unknown/);
 assert.throws(alter(d=>d.items[0].mark=0),/production/);
 assert.throws(alter(d=>d.items[0].id='spice_bread'),/Duplicate/);
 assert.throws(alter(d=>d.items.find(i=>i.alcohol).hydration=30),/alcohol/);
});

test('dairy and powered workshops show exact recipes, regional operation and conserved containers',()=>{
 const recipes=recipeCatalogue(),byId=id=>recipes.find(row=>row.id===id);
 for(const id of ['cream','butter','cheese'])assert.deepEqual(byId(id).productionWorlds,['kaitain','caladan']);
 assert.deepEqual(byId('flour_sack').inputs.map(i=>i.id),Array(6).fill('flour'));
 assert.equal(byId('unpack_flour_sack').amount,6);assert.equal(byId('unpack_flour_sack').output.id,'flour');
 assert.deepEqual(byId('mill_flour_sack').productionWorlds,['caladan']);
 assert.deepEqual(byId('mill_flour_sack').inputs.map(i=>i.id),['hay_block']);
 assert.match(byId('mill_flour_sack').notes,/powered Machine Connector/);
 assert.match(byId('fermenter_cheese').notes,/empty milk bucket from the input slot/);
 assert.deepEqual(byId('fermenter_cheese').productionWorlds,['caladan','kaitain']);
 assert.equal(byId('fermenter_cheese').inputs[0].id,'milk_bucket');
 assert.equal(byId('flour_mill').inputs.length,6);assert.equal(byId('fermenter').inputs.length,6);
});

test('sparkling wines use their native barrel and age without duplicate listings',()=>{
 const rows=recipeCatalogue(),get=id=>rows.find(r=>r.id===id);
 for(const id of ['caladan_champagne','corrino_cava','ordos_cremant_d_alsace']){
  const aged=get(id+'_reserve');
  assert.equal(aged.station,'Champenoise Barrel');
  assert.match(aged.notes,/powered Machine Connector/);
  assert.match(aged.notes,/450 seconds/);
  assert.equal(aged.inputs[0].id,id+'_cellared');
  assert.equal(aged.output.icon,get(id).output.icon);
  assert.equal(rows.filter(row=>row.id===id).length,1);
 }
 assert.equal(get('salusa_desert_rabbit_stew').world,'salusa_secundus');
 assert.deepEqual(get('white_beet_vodka').productionWorlds,['sigma_draconis_iv','kaitain']);
});

test('every recipe has a website category and alternate routes keep the same category',()=>{
 const rows=recipeCatalogue(),get=id=>rows.find(r=>r.id===id);
 for(const [id,category] of Object.entries({
  brie:'cheese', caladan_champagne_reserve:'wine', white_beet_vodka:'wine',
  beetroot_juice:'drinks', salusa_desert_rabbit_stew:'soups',
  spaghetti_carbonara:'pasta', belgian_fries:'meals',
  carrot_cake:'desserts', 'spice_bread-smoker':'baking',
  tomato_seeds:'crops', flour_sack:'baking', baking_dough:'baking', dough_maker:'workshops',
  beet_sugar:'ingredients', beef_burger:'meat',
  spice_boosted_potion:'spice', dunechest_auto_crafter:'workshops',
 }))assert.equal(get(id)?.category,category,id);
 const classified=new Map();
 for(const row of rows){
  assert.ok(row.category&&row.categoryLabel,row.id);
  if(classified.has(row.output.id))assert.equal(classified.get(row.output.id),row.category,row.id);
  classified.set(row.output.id,row.category);
 }
 assert.equal(new Set(rows.map(row=>row.category)).size,16);
});

test('coffee brewing keeps one base bottle before one ingredient',()=>{
 const brew=id=>recipeCatalogue().find(row=>row.id===id);
 assert.deepEqual(brew('brewed_coffee').inputs.map(item=>item.id),['potion','ground_coffee']);
 assert.deepEqual(brew('orchard_espresso').inputs.map(item=>item.id),['potion','espresso_grounds']);
 assert.deepEqual(brew('caladan_cold_brew').inputs.map(item=>item.id),['brewed_coffee','ice']);
 assert.match(brew('caladan_cold_brew').notes,/Coffee Brewer/);
 assert.deepEqual(brew('melange_espresso').output.stats.find(stat=>stat.label==='Haste on all worlds'),{label:'Haste on all worlds',value:'Level 2 for 300 seconds'});
 assert.deepEqual(brew('light_spice_espresso').output.stats.find(stat=>stat.label==='Haste on all worlds'),{label:'Haste on all worlds',value:'Level 1 for 30 seconds'});
 const release=JSON.parse(readFileSync(new URL('../web/release.json',import.meta.url)));
 assert.deepEqual([release.stage,release.version,release.scope],['beta','1.2.0.2','Arrakis']);
 const invalid=structuredClone(data);
 invalid.items.find(row=>row.id==='brewed_coffee').inputs.reverse();
 assert.throws(()=>regionalCookbook(recipeCatalogue().filter(row=>!row.collection),invalid),/Invalid native coffee brew brewed_coffee/);
});

test('Generator, Reactor Core, and Machine Connector reflect the game recipes',()=>{
 const rows=recipeCatalogue(), get=id=>rows.find(row=>row.id===id);
 const generator=get('batbox'), reactor=get('reactor_core'), connector=get('machine_connector');
 assert.equal(generator.collection,'Workshops & Tools');
 assert.equal(generator.shaped,true);
 assert.deepEqual(generator.grid.map(item=>item.id),[
  'copper_ingot','tin_ingot','copper_ingot',
  'tin_ingot','furnace','tin_ingot',
  'copper_ingot','tin_ingot','copper_ingot'
 ]);
 assert.equal(generator.output.name,'Generator');
 assert.equal(generator.output.icon,'/recipe-icons/generator.png');
 assert.match(generator.notes,/Alchemical Coal/);
 assert.match(connector.notes,/Green means power is available/);
 assert.match(reactor.notes,/1,000,000 power per tick/);
 assert.deepEqual(get('heavy_water_power_cell').inputs.map(item=>item.id),['water_bucket','sea_salt','tin_ingot']);
 assert.equal(get('power_transformer'),undefined);
});

test('Macerator and Extractor expose native output and keep the two Tar routes distinct', () => {
 const rows=recipeCatalogue(), get=id=>rows.find(row=>row.id===id);
 const lapis=get('macerator_crush_lapis_water');
 assert.equal(lapis.station,'Macerator');
 assert.equal(lapis.output.name,'Plain water bottle');
 assert.equal(lapis.amount,2);
 for(const metal of ['copper','iron','gold']){
  const raw=get('macerator_crush_raw_'+metal+'_dust');
  const ore=get('macerator_crush_'+metal+'_dust');
  assert.equal(raw.station,'Macerator');
  assert.deepEqual(raw.inputs.map(input=>input.id),['raw_'+metal]);
  assert.equal(raw.output.id,ore.output.id);
  assert.equal(raw.amount,2);
  assert.deepEqual(raw.productionWorlds,ore.productionWorlds);
 }
 const rubber=get('macerator_extract_resin');
 assert.equal(rubber.station,'Extractor');
 assert.deepEqual(rubber.inputs.map(i=>i.id),['resin_clump']);
 assert.equal(rubber.output.id,'rubber');
 assert.match(rubber.notes,/one Tar/);
 assert.equal(get('macerator_refine_tar').output.id,'fuel_rod');
});
test('strawberry bushes are distinct and ten native truffle dishes belong to Giedi Prime',()=>{
 const rows=recipeCatalogue(), byId=id=>rows.find(r=>r.id===id);
 const bush=byId('strawberries'), seeds=byId('strawberries_seeds');
 assert.deepEqual(seeds.inputs.map(i=>i.id),['sweet_berries','sweet_berries']);
 assert.equal(bush.productionWorlds.length,6);
 assert.deepEqual(seeds.productionWorlds,bush.productionWorlds);
 assert.match(bush.notes,/strawberry bush/i);
 assert.doesNotMatch(bush.notes,/50%/);
 assert.match(byId('truffle').notes,/Plant a truffle directly on farmland/);
 const dishes=rows.filter(r=>r.inputs.some(i=>i.id==='truffle'));
 assert.equal(dishes.length,10);
 for(const dish of dishes){
  assert.deepEqual(dish.productionWorlds,['giedi_prime']);
  for(const input of dish.inputs.filter(i=>i.custom)){
   assert.ok(byId(input.id).productionWorlds.includes('giedi_prime'),input.id);
  }
 }
});

test('Macerator cuts matching clear and colored panes',()=>{
 const cuts=recipeCatalogue().filter(row=>row.id.startsWith('macerator_crush_')&&row.id.endsWith('glass'));
 assert.equal(cuts.length,17);
 for(const row of cuts){
  assert.equal(row.station,'Macerator');
  assert.equal(row.output.id,row.inputs[0].id+'_pane');
  assert.equal(row.amount,4);
  assert.match(row.notes,/2[.]5 seconds/);
 }
});

test('Transmutator is a connector-powered workshop in all six gameplay worlds',()=>{
 const recipe=recipeCatalogue().find(r=>r.id==='transmutator');
 assert.equal(recipe.category,'workshops');
 assert.equal(recipe.output.material,'barrel');
 assert.equal(recipe.output.icon,'/recipe-icons/transmutator.png');
 assert.equal(recipe.shaped,true);
 assert.deepEqual(recipe.productionWorlds.slice().sort(),['arrakis','caladan','giedi_prime','kaitain','salusa_secundus','sigma_draconis_iv']);
 assert.deepEqual(recipe.grid.map(i=>i.material),[
  'copper_ingot','ender_pearl','copper_ingot',
  'amethyst_shard','barrel','amethyst_shard',
  'copper_ingot','redstone','copper_ingot'
 ]);
 assert.match(recipe.notes,/Machine Connector/);
 assert.match(recipe.notes,/world of origin/);
 assert.match(recipe.notes,/20 power ticks/);
 assert.match(recipe.notes,/world restrictions/);
});

test('flight cells, Christmas and tuff',()=>{
 const rows=recipeCatalogue();
 assert.equal(rows.filter(r=>r.category==='christmas'&&!r.id.startsWith('house_menu_')).length,6);
 assert.equal(rows.filter(r=>r.id.startsWith('ornithopter_')&&r.grid[7].id==='flight_power_cell').length,4);
 const tuff=rows.find(r=>r.id==='macerator_crush_tuff_obsidian');
 assert.deepEqual(tuff.inputs.map(x=>x.id),Array(4).fill('tuff'));
 assert.equal(tuff.output.id,'obsidian');
});

test('powered Macerator mills one wheat into one standard flour',()=>{
 const rows=recipeCatalogue(),mill=rows.find(r=>r.id==='macerator_crush_wheat_flour');
 assert.deepEqual(mill.machineIds,['flour_mill']);
 assert.deepEqual(mill.inputs.map(i=>i.material),['wheat']);
 assert.equal(mill.output.id,'flour');
 assert.equal(mill.amount,1);
 assert.equal(mill.productionWorlds.length,6);
 assert.match(mill.notes,/2 seconds/);
 assert.equal(rows.find(r=>r.id==='flour').inputs.length,2);
});

test('all 271 House recipes retain their production world, category, ingredients and output model',()=>{
 const rows=recipeCatalogue().filter(r=>r.id.startsWith('house_menu_'));
 assert.equal(rows.length,271);
 const hashes=new Set();
 const manifest=JSON.parse(readFileSync(new URL('../data/cookbook/source-manifest.json',import.meta.url)));
 assert.equal(rows.filter(r=>r.category==='christmas').length,10);
 assert.equal(new Set(rows.map(r=>r.category)).size,16);
 for(const [world,count] of Object.entries({arrakis:43,caladan:68,giedi_prime:38,kaitain:67,sigma_draconis_iv:55})){
  assert.equal(rows.filter(row=>row.world===world).length,count,world);
 }
 for(const row of rows){
  const source=data.items.find(r=>r.id===row.id);
  assert.deepEqual(row.productionWorlds,source.productionWorlds);
  assert.equal(row.category,source.category);
  assert.equal(row.station,'Crafting table');
  assert.equal(row.output.material,source.material);
  assert.deepEqual(row.inputs.map(i=>i.id),source.inputs.flatMap(i=>Array(i.amount).fill(i.id.replace(/^minecraft:/,''))),row.id);
  assert.equal(source.icon,row.id+'.png');
  assert.equal(source.model,'dunerealms:cooking/'+row.id);
  const bytes=readFileSync(new URL('../data/cookbook/icons/'+source.icon,import.meta.url));
  const hash=createHash('sha256').update(bytes).digest('hex');
  assert.equal(hash,manifest.files['icons/'+source.icon]);
  hashes.add(hash);
 }
 assert.equal(hashes.size,rows.length);
});

test('three Milk Bottles and an empty bucket give one Milk Bucket on all worlds',()=>{
 const rows=recipeCatalogue();
 const fill=rows.find(r=>r.id==='milk_bottles_to_bucket');
 assert.deepEqual(fill.inputs.map(i=>i.id),['milk_bottle','milk_bottle','milk_bottle','bucket']);
 assert.equal(fill.shaped,false);
 assert.equal(fill.output.material,'milk_bucket');
 assert.equal(fill.amount,1);
 assert.equal(fill.productionWorlds.length,6);
 assert.match(fill.notes,/Honey bottles/);
 const split=rows.find(r=>r.id==='milk_bottle');
 assert.equal(split.amount,3);
 assert.deepEqual(split.productionWorlds.slice().sort(),['caladan','kaitain']);
});
test('golden building recipes have distinct grids, icons and six-world coverage',()=>{
 const rows=recipeCatalogue();
 const keys=new Set();
 for(const [kind,amount,n] of [['door',3,6],['trapdoor',1,4],['bars',16,6],['stairs',4,6],['slab',6,3],['wall',6,6]]){
  const row=rows.find(r=>r.id==='golden_'+kind);
  assert.equal(row.productionWorlds.length,6);
  assert.equal(row.amount,amount);
  assert.equal(row.inputs.length,n);
  assert.ok(row.inputs.every(i=>i.name===(kind==='wall'?'Gold Block':'Gold Ingot')));
  assert.equal(row.output.icon,'/recipe-icons/golden_'+kind+'.png');
  keys.add(JSON.stringify(row.grid));
 }
 assert.equal(keys.size,6);
});
