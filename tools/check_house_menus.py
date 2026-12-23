import json
from collections import Counter
from pathlib import Path

catalogue = json.loads(Path('network/content-assets/cookbook/regional-cooking.json').read_bytes())
items = catalogue['items']
products = {i['id']: i for i in items}
assert len(products) == len(items)
legacy = set('spice light_spice spice_paste spice_dough spice_bread jerboa_raw_meat jerboa_cooked_meat chukka_cooked_meat chukka_egg'.split())
categories = Counter()
seen = {}
for item in items:
    if item['station'] != 'craft':
        continue
    ingredients = tuple(sorted(a['id'] for a in item['inputs'] for _ in range(a['amount'])))
    if item['id'].startswith('house_menu_'):
        assert 1 <= len(ingredients) <= 9
        for key in ingredients:
            assert key in products or key in legacy or key.startswith('minecraft:'), key
            if key.startswith('house_menu_'):
                assert products[key]['world'] == item['world']
        categories[item['world'],item['category']] += 1
        assert (item['world'],ingredients) not in seen, (item['id'],seen.get((item['world'],ingredients)))
    for world in item.get('productionWorlds',[item['world']]):
        seen[world,ingredients] = item['id']
assert sum(categories.values()) == 271 and len(categories) == 80 and min(categories.values()) >= 2
print('Verified 271 recipes across 80 regional categories')
