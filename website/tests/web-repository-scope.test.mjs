import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync,readdirSync} from 'node:fs';
import {createHash} from 'node:crypto';
import {recipeCatalogue,recipeIcons} from '../scripts/recipe-catalogue.mjs';
import {MAIN_MENU_GROUPS} from '../scripts/main-menu.mjs';
import {PORTAL_NAV} from '../scripts/portal-navigation.mjs';
import {SHARED_FOOTER} from '../scripts/site-chrome.mjs';

test('website-only inputs preserve all 32 published recipes and icons apart from verified grade enrichment, browse categories and spice art',()=>{
 const baseline=JSON.parse(readFileSync(new URL('./fixtures/cookbook-before-repository-split.json',import.meta.url)));
 const hash=bytes=>createHash('sha256').update(bytes).digest('hex'),recipes=recipeCatalogue();
 const additionalIds=['spice_furnace','spice_smoker','spice_blast_furnace','spice_campfire','spice_soul_campfire','spice_coal','spice_tender'];
 const additional=recipes.filter(recipe=>additionalIds.includes(recipe.id));
 assert.deepEqual(additional.map(recipe=>recipe.id).sort(),[...additionalIds].sort());
 assert.deepEqual(additional.map(recipe=>recipe.output.id).sort(),[...additionalIds].sort());
 assert.deepEqual(recipeIcons(additional).map(([name])=>name).sort(),['/recipe-icons/spice.png',...additionalIds.map(id=>'/recipe-icons/'+id+'.png')].sort());
 const workshops=recipes.filter(recipe=>recipe.collection==='Workshops & Tools');
 assert.deepEqual(workshops.map(recipe=>recipe.id).sort(),['batbox','ixian_farm_dock','landmark_torch','machine_wrench','redstone_timer']);
 assert(workshops.every(recipe=>recipe.category==='workshops'));
 const original=recipes.filter(recipe=>!['Cooking & Baking Beta','Spice Machines','Workshops & Tools'].includes(recipe.collection)&&!recipe.id.startsWith('dunechest_')&&!additionalIds.includes(recipe.id));
 const enriched=new Set(['jerboa_leather','spice_bread','spice_block','smuggled_spice_block','crafted_elytra','jerboa_water_vial','water_of_life','spice_boosted_potion']);
 const newSpiceIcons=new Set(['/recipe-icons/spice.png','/recipe-icons/smuggled_spice.png','/recipe-icons/polluted_refined_smuggled_spice.png']);
 const previous=original.map(recipe=>{
  const {category,categoryLabel,...originalRecipe}=recipe;
  // Spice ingredients now have icons. Preserve the baseline recipe for comparison.
  const beforeSpiceArt=item=>{
   if(!newSpiceIcons.has(item?.icon))return item;
   const {icon,...before}=item;return before;
  };
  originalRecipe.inputs=recipe.inputs.map(beforeSpiceArt);
  if(recipe.grid)originalRecipe.grid=recipe.grid.map(beforeSpiceArt);
  if(!enriched.has(recipe.output.id))return originalRecipe;
  const output={...recipe.output};delete output.quality;delete output.equipmentMark;delete output.metadataMode;
  return {...originalRecipe,output};
 });
 assert.equal(original.length,baseline.recipes);assert.equal(hash(JSON.stringify(previous)),baseline.catalogueSha256);
 const replacedSpiceIcons=new Set(['/recipe-icons/spice_paste.png','/recipe-icons/spice_dough.png','/recipe-icons/spice_bread.png','/recipe-icons/spice_cake.png']);
 const actualIcons=Object.fromEntries(recipeIcons(original).map(([name,bytes])=>[name,hash(bytes)]));
 for(const name of newSpiceIcons){assert.ok(actualIcons[name],name);delete actualIcons[name];}
 assert.deepEqual(Object.keys(actualIcons).sort(),Object.keys(baseline.icons).sort());
 for(const [name,oldHash] of Object.entries(baseline.icons)) {
  if(replacedSpiceIcons.has(name))assert.notEqual(actualIcons[name],oldHash,name);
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
