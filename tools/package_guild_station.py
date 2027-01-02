"""Stage only the new Guild Station assets and apple support files."""
import json
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

out=Path('guildstation-artifacts')
out.mkdir(exist_ok=True)
root=Path('network/resource-pack')
livestock=root/'livestock/overlay'
entries={}
for path in livestock.rglob('*'):
    if path.is_file():
        entries[path.relative_to(livestock).as_posix()]=path.read_bytes()
for line in Path('DuneChest/src/main/resources/guild-freight.tsv').read_text(encoding='utf8').splitlines():
    key,label,category=line.split('\t')
    if category not in ('timber','masonry','mineral'):
        continue
    png=(root/'guild-freight'/(key.replace(':','_')+'.png')).read_bytes()
    assert png[16:24].hex()=='0000004000000020'
    name='freight/'+key.replace(':','/')
    model='dunerealms:block/'+name
    faces={face:dict(texture='#box',uv=([8,0,16,16] if face in ('up','down') else [0,0,8,16])) for face in ('north','south','east','west','up','down')}
    block={'parent':'minecraft:block/block','textures':{'box':model,'particle':model},
           'elements':[{'from':[0,0,0],'to':[16,16,16],'faces':faces}]}
    entries[f'assets/dunerealms/textures/block/{name}.png']=png
    entries[f'assets/dunerealms/items/{name}.json']=json.dumps(dict(model=dict(type='minecraft:model',model=model))).encode()
    entries[f'assets/dunerealms/models/block/{name}.json']=json.dumps(block).encode()
assert len(entries)==(256+6)*3
for key,content in entries.items():
    if '/items/' in key:
        name=json.loads(content)['model']['model'].split(':')[1]
        definition=json.loads(entries[f'assets/dunerealms/models/{name}.json'])
        for texture in definition['textures'].values():
            if texture.startswith('dunerealms:'):
                assert 'assets/dunerealms/textures/'+texture.split(':')[1]+'.png' in entries
with ZipFile(out/'guild-station-overlay.zip','w',ZIP_DEFLATED) as z:
    for key in sorted(entries):
        z.writestr(key,entries[key])
support=Path('network/worldgen/apple-birch-support')
with ZipFile(out/'apple-birch-support.zip','w',ZIP_DEFLATED) as z:
    for path in support.rglob('*'):
        if path.is_file():
            z.write(path,path.relative_to(support))
print('Verified all 262 models and textures')
