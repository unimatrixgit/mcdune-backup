import { readFileSync } from 'node:fs';
import { createHash } from 'node:crypto';

const base = new URL('../data/cookbook/', import.meta.url);
const atlas = '/recipe-icons/guild-freight.png';

export function freightAssets() {
  const sprite = readFileSync(new URL('guild-freight.png', base));
  const table = readFileSync(new URL('guild-freight.tsv', base), 'utf8').trim();
  const keys = new Set();
  const entries = table.split(/\r?\n/).map((line, index) => {
    const [key, name, style, extra] = line.split('\t');
    if (!key || !name || keys.has(key) || extra !== undefined ||
        !['wood', 'cold', 'spice', 'water', 'lava', 'timber', 'masonry', 'mineral'].includes(style)) {
      throw Error('Invalid freight entry at line ' + (index + 1));
    }
    keys.add(key);
    const entry = {key, name, style, index};
    if (index >= 324) {
      if (!/^minecraft:[a-z_]+$/.test(key)) throw Error('Missing freight art ' + key);
      const file = key.slice(10) + '.png';
      const png = readFileSync(new URL('../web/assets/minecraft-items/' + file, import.meta.url));
      entry.icon = 'data:image/png;base64,' + png.toString('base64');
    }
    return entry;
  });
  const columns = 26, rows = 13;
  if (sprite.toString('hex', 0, 8) !== '89504e470d0a1a0a' ||
      sprite.readUInt32BE(16) !== columns * 128 || sprite.readUInt32BE(20) !== rows * 144) {
    throw Error('Freight artwork dimensions do not match the catalogue');
  }
  entries.sort((a,b) => a.name.localeCompare(b.name, 'en'));
  const version = createHash('sha256').update(sprite).digest('hex').slice(0, 12);
  return [
    [atlas, 'image/png', sprite],
    ['/recipe-icons/guild-freight.json', 'application/json; charset=utf-8',
      Buffer.from(JSON.stringify({columns, rows, entries, atlas: atlas + '?v=' + version}))],
  ];
}
