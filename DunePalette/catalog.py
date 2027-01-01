"""Build the palette from the network and lobby ZIPs in load order."""
import json, sys, zipfile, re
from pathlib import Path
from collections import Counter
root = Path(__file__).resolve().parent
models = {}
materials = set()
for filename in sys.argv[1:]:
    with zipfile.ZipFile(filename) as pack:
        for name in pack.namelist():
            if name.startswith('assets/dunerealms/items/') and name.endswith('.json'):
                models[name[24:-5]] = json.loads(pack.read(name))['model']
            if name == 'assets/minecraft/blockstates/tripwire.json':
                states = json.loads(pack.read(name))['variants']
            if name.startswith('assets/minecraft/textures/block/') and name.endswith('.png'):
                materials.add(Path(name).stem)
names = dict(flour_mill='Macerator', fermenter='Extractor', boxing_machine='Major Guild Freighter',
             ixian_farm_dock_faces='Ixian Farm Dock', ender_chest_barrel_display='Dune Ender Chest')
rows = []
def add(category, label, model, state):
    rows.append('\t'.join([category,label,model,state]))
def title(k):
    return names.get(k,k.replace('_',' ').title())
for suffix in ['bars', 'door', 'trapdoor', 'stairs', 'slab', 'wall']:
    add('Blocks','Golden '+suffix.title(),'building/golden_'+suffix,'gold')
for key, model in models.items():
    if key.startswith('building/golden_'): continue
    group, _, base = key.rpartition('/')
    if group=='mooshroom':
        add('Blocks','Mooshroom '+title(base),key,'display')
        continue
    if group == 'crops' or key in ('drgui_transparent','office_crown','office_spice','office_water'): continue
    block = 'dunerealms:block/' in str(model) or base in ('flour_mill','fermenter','champenoise_barrel','wine_aging_barrel','coffee_brewer','dough_maker','cheese_ager','redstone_timer','redstone_timer_active','speed_hopper_1','speed_hopper_2','speed_hopper_3')
    if group.startswith('freight'): cat = 'Freight'
    elif group in ('coffee','hazelnut') or 'seed' in base or 'sapling' in base: cat = 'Plants'
    elif block or group in ('tekkit','workshop','building'): cat = 'Blocks'
    elif group == 'cooking': cat = 'Kitchen'
    elif group in ('equipment','ornithopter'): cat = 'Gear'
    else: cat = 'Extras'
    label = (title(group)+' ' if group in ('coffee','hazelnut') else '') + title(base)
    add(cat,label+(' Pallet' if cat=='Freight' else ''),key,'display' if block or group in ('coffee','hazelnut') else 'item')
code = 0
for crop in json.loads((root.parent/'network/resource-pack/regional-crop-blocks/crop-states.json').read_text())['crops']:
    name = crop['id']
    for i, model in enumerate(crop['models']):
        code += 1
        props = dict(attached='false', **{face:str(bool(code & (1<<bit))).lower() for bit,face in enumerate(['north','east','south','west','powered','disarmed'])})
        state = ','.join(k+'='+v for k,v in sorted(props.items()))
        assert states[state]['model']==model, (name,code,states[state],model)
        icon = next((k for k in [f'crops/{name}_{i}',f'cooking/{name}_seeds',f'cooking/{name}'] if k in models),'minecraft:wheat_seeds')
        add('Crops',title(name)+' '+str(i+1)+'/'+str(len(crop['models'])),icon,'tripwire['+state+']')
for key in sorted(materials):
    add('Materials',title(key),'minecraft:'+key,'native')
assert 'tekkit/butcher_block' in models and 'tin/raw_tin_block' in models and code>0
print(Counter(r.split('\t')[0] for r in rows))
(root/'src/main/resources/palette.tsv').write_text('\n'.join(sorted(rows))+'\n',encoding='utf8')
