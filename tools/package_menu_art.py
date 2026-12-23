from pathlib import Path
import json, zipfile
base=Path('network/resource-pack/cooking-beta/overlay')
rows=[i for i in json.loads(Path('network/content-assets/cookbook/regional-cooking.json').read_bytes())['items'] if i['id'].startswith('house_menu_')]
unique=set()
with zipfile.ZipFile('menuart-artifacts/art.zip','w',zipfile.ZIP_DEFLATED) as z:
    z.writestr('house.json',json.dumps(rows))
    for row in rows:
        key=row['id']
        assert row['model']=='dunerealms:cooking/'+key and row['icon']==key+'.png'
        for part,ext in [('items','json'),('models/item','json'),('textures/item','png')]:
            path=f'assets/dunerealms/{part}/cooking/{key}.{ext}'
            content=(base/path).read_bytes()
            if ext=='json':
                assert 'dunerealms:item/cooking/'+key in json.dumps(json.loads(content))
            else:
                assert content[16:24].hex()=='0000002000000020'
                unique.add(content)
            z.writestr(path,content)
assert len(unique)==len(rows)==271
