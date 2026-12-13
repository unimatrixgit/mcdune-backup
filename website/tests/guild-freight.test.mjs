import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {createHash} from 'node:crypto';
import {recipeCatalogue, recipeIcons} from '../scripts/recipe-catalogue.mjs';
import {freightAssets} from '../scripts/guild-freight.mjs';
import {cookingWorlds} from '../scripts/regional-cookbook.mjs';

const base = new URL('../data/cookbook/', import.meta.url);

test('the Boxing Machine uses the same shaped recipe across all gameplay worlds', () => {
  const box = recipeCatalogue().find(r => r.id === 'boxing_machine');
  assert.equal(box.category, 'workshops');
  assert.deepEqual(box.productionWorlds.slice().sort(), Object.keys(cookingWorlds).sort());
  assert.deepEqual(box.grid.map(item => item.material), [
    'copper_ingot', 'hopper', 'copper_ingot',
    'piston', 'barrel', 'piston',
    'copper_ingot', 'redstone', 'copper_ingot',
  ]);
  assert.equal(box.shaped, true);
  assert.match(box.notes, /16 identical/);
  assert.match(box.notes, /Machine Connector/);
  assert.ok(new Map(recipeIcons([box])).get(box.output.icon)?.length);
});

test('each searchable freight entry keeps its original sprite index', () => {
  const [[atlas], [, , json]] = freightAssets();
  const data = JSON.parse(json);
  assert.equal(data.atlas.split('?')[0], atlas);
  const rows = readFileSync(new URL('guild-freight.tsv',base), 'utf8').trim().split(/\r?\n/);
  assert.equal(data.entries.length, rows.length);
  assert.deepEqual(new Set(data.entries.map(row => row.style)), new Set(['wood','cold','spice','lava','water']));
  for (const {key,name,style,index} of data.entries) assert.equal(rows[index],[key,name,style].join('\t'));
  const keys = new Set(data.entries.map(row => row.key));
  assert.equal(keys.size, 64);
  for (const key of ['regional:witloof_soup','regional:roasted_coffee_beans','item:chukka_cooked_meat','minecraft:cooked_salmon','minecraft:bread']) assert.ok(!keys.has(key), key);
  for (const key of ['regional:hazelnuts','regional:strawberries','item:light_spice','item:spice','minecraft:water_bucket','minecraft:lava_bucket','minecraft:salmon','minecraft:beef']) assert.ok(keys.has(key), key);
});

test('freight art and packing sources are recorded in the cookbook manifest', () => {
  const manifest = JSON.parse(readFileSync(new URL('source-manifest.json',base)));
  for (const filename of ['guild-freight.tsv','guild-freight.png','icons/boxing-machine.png','regional-cooking.json']) {
    const bytes = readFileSync(new URL(filename,base));
    const content = filename.endsWith('.png') ? bytes : bytes.toString('utf8').replaceAll('\r\n','\n');
    assert.equal(manifest.files[filename], createHash('sha256').update(content).digest('hex'), filename);
  }
});
