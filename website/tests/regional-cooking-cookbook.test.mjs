import test from 'node:test';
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

test('all 99 regional products retain exact recipes, ingredient counts, origin, icons and authored metadata',()=>{
 const recipes=recipeCatalogue(),regional=recipes.filter(r=>r.collection==='Cooking & Baking Beta');
 assert.equal(regional.length,99);assert.equal(new Set(recipes.map(r=>r.id)).size,recipes.length);
 assert.equal(new Set(data.items.flatMap(r=>r.lore)).size,99);
 for(const spec of data.items){const r=regional.find(r=>r.id===spec.id);assert.ok(r);assert.equal(r.world,spec.world);assert.equal(r.output.equipmentMark,spec.mark);assert.equal(r.output.quality,spec.quality);assert.deepEqual(r.output.lore,spec.lore);assert.equal(r.output.icon,'/recipe-icons/'+spec.id+'.png');
  assert.equal(r.inputs.length,spec.inputs.reduce((n,i)=>n+i.amount,0));
  assert.match(r.notes,/every server/);assert.match(r.notes,/Production:/);
  if(spec.inputs.some(i=>i.id==='minecraft:potion'))assert.match(r.notes,/plain water/);
 }
});

test('alcohol odds and bounded drunkenness are displayed without hydration benefit; mooshroom grade stays V',()=>{
 const r=recipeCatalogue();
 for(const s of data.items.filter(i=>i.alcohol)){const v=r.find(i=>i.id===s.id);assert.equal(s.hydration,0);assert.match(v.notes,new RegExp(Math.round(s.alcohol.chance*100)+'%'));assert.ok(v.output.stats.some(x=>x.label==='Drunkenness chance'));assert.ok(s.alcohol.nauseaSeconds<=60);}
 for(const s of data.items.filter(i=>i.id.startsWith('mooshroom_')||i.id.startsWith('mycelium_')))assert.equal(r.find(i=>i.id===s.id).output.equipmentMark,5);
 assert.equal(r.find(i=>i.id==='spice_beer').world,'arrakis');assert.equal(r.find(i=>i.id==='potato_vodka').world,'giedi_prime');
});

test('legacy Arrakis recipes are kept once while malformed or forged regional definitions fail build',()=>{
 const all=recipeCatalogue(),legacy=all.filter(r=>!r.collection);
 assert.equal(legacy.length,46);assert.equal(all.filter(r=>r.id==='spice_bread-smoker').length,1);
 const alter=f=>{const d=structuredClone(data);f(d);return ()=>regionalCookbook(legacy,d);};
 assert.throws(alter(d=>d.items[0].inputs[0].id='nonexistent_ingredient'),/Unknown/);
 assert.throws(alter(d=>d.items[0].mark=0),/production/);
 assert.throws(alter(d=>d.items[0].id='spice_bread'),/Duplicate/);
 assert.throws(alter(d=>d.items.find(i=>i.alcohol).hydration=30),/alcohol/);
});
