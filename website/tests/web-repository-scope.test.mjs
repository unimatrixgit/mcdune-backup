import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync,readdirSync} from 'node:fs';
import {createHash} from 'node:crypto';
import {recipeCatalogue,recipeIcons} from '../scripts/recipe-catalogue.mjs';
import {MAIN_MENU_GROUPS} from '../scripts/main-menu.mjs';
import {PORTAL_NAV} from '../scripts/portal-navigation.mjs';
import {SHARED_FOOTER} from '../scripts/site-chrome.mjs';

test('website-only inputs preserve all 32 published recipes and icons apart from verified grade enrichment, browse categories and audited item art',()=>{
 const baseline=JSON.parse(readFileSync(new URL('./fixtures/cookbook-before-repository-split.json',import.meta.url)));
 const hash=bytes=>createHash('sha256').update(bytes).digest('hex'),recipes=recipeCatalogue();
 const additionalIds=['spice_furnace','spice_smoker','spice_blast_furnace','spice_campfire','spice_soul_campfire','spice_coal','spice_tender'];
 const additional=recipes.filter(recipe=>additionalIds.includes(recipe.id));
 assert.deepEqual(additional.map(recipe=>recipe.id).sort(),[...additionalIds].sort());
 assert.deepEqual(additional.map(recipe=>recipe.output.id).sort(),[...additionalIds].sort());
 assert.deepEqual(recipeIcons(additional).map(([name])=>name).sort(),['/recipe-icons/spice.png',...additionalIds.map(id=>'/recipe-icons/'+id+'.png')].sort());
 const workshops=recipes.filter(recipe=>recipe.collection==='Workshops & Tools');
 assert.deepEqual(workshops.map(recipe=>recipe.id).sort(),[
  'mooshroom_planks','mooshroom_wood','mooshroom_stripped_wood','mooshroom_stairs','mooshroom_slab','mooshroom_fence','mooshroom_fence_gate','mooshroom_door','mooshroom_trapdoor','mooshroom_sign','mooshroom_hanging_sign','mooshroom_pressure_plate','mooshroom_button','mooshroom_boat','mooshroom_chest_boat','industrial_machine_block','industrial_overclocker','frequency_brush','mooshroom_log','mooshroom_stripped_log','mooshroom_sapling','mooshroom_leaves',
  'animal_breeder','batbox','battery_box','boxing_machine','butcher_block','chopblock','coarse_dirt','collector_station','deep_quarry_tnt','dehumidifier','diamond_quarry','dumping_station',
  'electric_blast_furnace','electric_furnace','electric_smoker','fluid_pump',
  'fusion_rod','godworm_boots','godworm_chestplate','godworm_helmet','godworm_leggings',
  'godworm_stillsuit','gold_quarry','golden_bars','golden_door','golden_slab','golden_stairs','golden_trapdoor','golden_wall','heavy_water_power_cell','ice_maker','industrial_incinerator','insulated_cable','ixian_farm_dock',
  'landmark_torch','lasgun','lava_harvester','machine_connector','machine_wrench','milk_station','mining_tnt','minor_guild_freighter','personal_shield',
  'power_cell','quarry','quarry_tnt','reactor_core','redstone_timer','sandtrout_breeder','solar_panel','spice_infused_tnt',
  'survey_tnt','transmutator','universal_void_ring','uranium_rod','void_crystal','voidring','voidring_ender_chest','windtrap','worm_scute',
 ].sort());
 assert(workshops.every(recipe=>recipe.category==='workshops'));
 assert.equal(recipes.filter(r=>r.collection==='Aircraft').length,5);
 assert.equal(recipes.filter(r=>r.collection==='Christmas').length,6);
 const moss=recipes.filter(r=>r.id==='giedi_pale_moss');
 assert.equal(moss.length,1);
 assert.deepEqual(moss[0].productionWorlds,['giedi_prime']);
 assert.equal(moss[0].station,'Furnace');
 assert.deepEqual(moss[0].inputs.map(i=>i.material),['pale_moss_block']);
 assert.equal(moss[0].output.material,'moss_block');
 assert.equal(moss[0].amount,1);
 const burners=recipes.filter(r=>r.id==='stone_burner');
 assert.equal(burners.length,1);
 assert.deepEqual(burners[0].productionWorlds,['arrakis']);
 assert.deepEqual(burners[0].grid.map(x=>x.material),['obsidian','netherite_ingot','obsidian','echo_shard','nether_star','echo_shard','obsidian','tnt','obsidian']);
 const original=recipes.filter(recipe=>recipe.id!=='stone_burner'&&recipe.id!=='giedi_pale_moss'&&!['Aircraft','Christmas','Cooking & Baking Beta','Spice Machines','Workshops & Tools'].includes(recipe.collection)&&!recipe.id.startsWith('dunechest_')&&!additionalIds.includes(recipe.id));
 const enriched=new Set(['jerboa_leather','spice_bread','spice_block','smuggled_spice_block','crafted_elytra','jerboa_water_vial','water_of_life','spice_boosted_potion']);
 const addedIcons=new Set(['spice','smuggled_spice','polluted_refined_smuggled_spice',
  'jerboa_raw_meat','jerboa_cooked_meat','jerboa_hide','jerboa_water_vial','jerboa_stew'].map(id=>'/recipe-icons/'+id+'.png'));
 const previous=original.map(recipe=>{
  const {category,categoryLabel,machineIds,...originalRecipe}=recipe;
  assert.deepEqual(machineIds,({Furnace:['electric_furnace'],Smoker:['electric_smoker']})[recipe.station]??[]);
  // Remove the approved new artwork links before comparing recipe data.
  const beforeNewArt=item=>{
   if(!addedIcons.has(item?.icon))return item;
   const {icon,...before}=item;return before;
  };
  originalRecipe.inputs=recipe.inputs.map(beforeNewArt);
  if(recipe.grid)originalRecipe.grid=recipe.grid.map(beforeNewArt);
  originalRecipe.output=beforeNewArt(recipe.output);
  if(!enriched.has(recipe.output.id))return originalRecipe;
  const output={...originalRecipe.output};delete output.quality;delete output.equipmentMark;delete output.metadataMode;
  return {...originalRecipe,output};
 });
 assert.equal(original.length,baseline.recipes);// The Arrakis paste revision changes both former acacia inputs.
 for(const [id,spice] of [['spice_paste','spice'],['spice_paste_smuggled','smuggled_spice']]){
  const paste=original.find(r=>r.id===id);
  assert.deepEqual(paste.inputs.map(i=>i.id),['cabbage',spice]);
  assert.equal(paste.inputs[0].name,'Desert Salad');
  assert.match(paste.notes,/Arrakis/);
 }
 assert.equal(hash(JSON.stringify(previous)),'a776049e409155fced09ecf66c71d2816a28639d58a928070a088968dfae79dc');
 const replacedIcons=new Set(['spice_paste','spice_dough','spice_bread','spice_cake',
  'rehydrated_steak','bio_paste','chukka_raw_meat','chukka_cooked_meat','dunesponge','jerboa_hide_paste',
  'farmers_bucket','chukka_egg','jerboa_egg','jerboa_leather','blood_vial','water_of_life'].map(id=>'/recipe-icons/'+id+'.png'));
 addedIcons.add('/recipe-icons/desert_salad.png');
 const actualIcons=Object.fromEntries(recipeIcons(original).map(([name,bytes])=>[name,hash(bytes)]));
 for(const name of addedIcons){assert.ok(actualIcons[name],name);delete actualIcons[name];}
 assert.deepEqual(Object.keys(actualIcons).sort(),Object.keys(baseline.icons).sort());
 for(const [name,oldHash] of Object.entries(baseline.icons)) {
  if(replacedIcons.has(name))assert.notEqual(actualIcons[name],oldHash,name);
  else assert.equal(actualIcons[name],oldHash,name);
 }
});

test('shared menus expose the existing DuneForge workspace and root DuneGit register',()=>{
 assert(MAIN_MENU_GROUPS['My Account'].some(([name,url])=>name==='DuneForge'&&url==='https://cp.dunerealms.com/#forge/git-workspace'));
 assert(PORTAL_NAV.includes('https://cp.dunerealms.com/#forge/git-workspace'));
 assert(SHARED_FOOTER.includes('href="https://www.dunerealms.com/git/"'));
});

test('the web repository contains no active plugin, server or resource-pack source trees',()=>{
 const root=new URL('../../',import.meta.url),names=readdirSync(root);
 for(const name of ['DuneEss','DuneLobby','DuneMenus','DuneNPC','DuneRealms-minecraft-only','DuneTerrain','JarvisConnector','DuneResourcePack','DuneResourcePack.zip','network','worlds','gui-common','control-panel-inventory','.github'])assert(!names.includes(name),name+' belongs in the plugins repository');
 assert.deepEqual(readdirSync(new URL('../../tools/',import.meta.url)),['README.md']);
 const workflows=readdirSync(new URL('../../.forgejo/workflows/',import.meta.url));
 assert.deepEqual(workflows.sort(),['clean-ci-artifacts.yml','web-deploy.yml']);
});
