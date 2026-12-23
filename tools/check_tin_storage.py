"""Validate and package only the six additions to the live resource and data layers."""
import json
from pathlib import Path
from zipfile import ZipFile

data = Path('DuneTerrain/network-loot-datapack')
assets = Path('network/resource-pack/tin/overlay')
carrier = 'petrified_oak_slab'
files = {}


def read(root, name):
    files[name] = (root / name).read_bytes()
    return json.loads(files[name])


tag = read(data, 'data/minecraft/tags/block/beacon_base_blocks.json')
assert not tag['replace'] and tag['values'] == ['minecraft:' + carrier]
pool, = read(data, f'data/minecraft/loot_table/blocks/{carrier}.json')['pools']
entry, = pool['entries']
assert pool['rolls'] == 1 and entry['name'] == tag['values'][0]
fn, = entry['functions']
assert fn['function'] == 'minecraft:set_components'
components = fn['components']
assert components['minecraft:block_state'] == {'type': 'double', 'waterlogged': 'false'}
item = components['minecraft:item_model'].split(':')[1]
model = read(assets, f'assets/dunerealms/items/{item}.json')['model']['model']
states = read(assets, f'assets/minecraft/blockstates/{carrier}.json')['variants']
assert states['type=double']['model'] == model == 'dunerealms:block/tin_block'
assert read(assets, 'assets/dunerealms/models/block/tin_block.json')['textures']['all'] == model
png = 'assets/dunerealms/textures/block/tin_block.png'
files[png] = (assets / png).read_bytes()
assert files[png][16:24].hex() == '0000002000000020'
output = Path('tinstorage-artifacts')
if output.is_dir():
    with ZipFile(output / 'tin.zip', 'w') as archive:
        for name, content in files.items():
            archive.writestr(name, content)
print('Tin storage assets and drop checks passed')
