"""Validate the curated House sprites and regenerate Minecraft model references."""
import json
from pathlib import Path
from PIL import Image

root=Path('network/resource-pack/cooking-beta/overlay/assets/dunerealms')
source=Path('network/content-assets/cookbook/regional-cooking.json')

def art(row):
    # The checked-in transparent icons are the source artwork.
    with Image.open(root / 'textures/item/cooking' / (row['id']+'.png')) as image:
        sprite=image.convert('RGBA')
    if sprite.size!=(32,32) or sprite.getextrema()[3]!=(0,255):
        raise ValueError(row['id'])
    return sprite

if __name__=='__main__':
    data=json.loads(source.read_bytes())
    for row in data['items']:
        key=row['id']
        if not key.startswith('house_menu_'):continue
        model='dunerealms:item/cooking/'+key
        art(row)
        for path,obj in [(f'items/cooking/{key}.json',dict(model=dict(type='minecraft:model',model=model))),(f'models/item/cooking/{key}.json',dict(parent='minecraft:item/generated',textures=dict(layer0=model)))]:
            (root/path).write_bytes((json.dumps(obj)+'\n').encode())
