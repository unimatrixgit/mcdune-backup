"""Append workshop assets and repair pod atlas registration without changing the existing pack."""
import argparse, hashlib, json, struct, uuid, zipfile
from pathlib import Path
from plugin_food_workshops import read, write, sha, PINS

BASE='999b5d60af3a8c1b704a69874ddbb3dd232d32f7c5f69e3c5c2beb0e40d85c5d'
ATLAS='assets/minecraft/atlases/items.json'
ITEMS={'flour_sack':'paper','flour_mill':'furnace','fermenter':'furnace'}
def encode(value):return (json.dumps(value,indent=2,ensure_ascii=False)+'\n').encode()
def overlay(root):
 files={p.relative_to(root).as_posix():p.read_bytes()for p in root.rglob('*')if p.is_file()}
 expected={ATLAS}|{f'assets/dunerealms/textures/hazelnut/pod_{n}.png'for n in range(3)}
 for ident in ITEMS:
  expected|={f'assets/dunerealms/{folder}/cooking/{ident}.{ext}'for folder,ext in [('items','json'),('models/item','json'),('textures/item','png')]}
 for ident in ('flour_mill','fermenter'):
  expected|={f'assets/dunerealms/textures/block/workshops/{ident}_{face}.png'for face in ('top','front','side')}
 assert set(files)==expected,'Artwork path drift'
 for n,b in files.items():
  if n.endswith('.png'):
   assert b[:8]==b'\x89PNG\r\n\x1a\n'and struct.unpack('>II',b[16:24])in ((32,32),(64,64)),n
 return files
def merge(old,assets,prefix=''):
 result=dict(old)
 for n,b in assets.items():
  target=prefix+n
  if n==ATLAS:
   before=json.loads(old.get(target,b'{"sources":[]}'))
   assert set(before)=={'sources'}
   sources=before['sources'][:]
   for row in json.loads(b)['sources']:
    assert row['type']=='minecraft:single'
    if row not in sources:sources.append(row)
   result[target]=encode({'sources':sources})
  else:
   assert target not in old or '/textures/hazelnut/pod_'in target,'Unexpected existing workshop asset'
   result[target]=b
 return result
def validate_atlas(files):
 sources=json.loads(files[ATLAS])['sources']
 singles={s['sprite']:s['resource']for s in sources if s['type']=='minecraft:single'}
 for ident in ITEMS:
  item=json.loads(files[f'assets/dunerealms/items/cooking/{ident}.json'])
  assert item=={'model':{'type':'minecraft:model','model':f'dunerealms:item/cooking/{ident}'}}
  model=json.loads(files[f'assets/dunerealms/models/item/cooking/{ident}.json'])
  for texture in model['textures'].values():
   if texture.startswith('#'):continue
   namespace,path=texture.split(':');assert f'assets/{namespace}/textures/{path}.png'in files
   assert path.startswith('item/')or singles.get(texture)==texture,'Texture missing from native item atlas'
 for stage in range(3):
  key=f'dunerealms:hazelnut/pod_{stage}'
  assert singles.get(key)==key,'Pod texture is not stitched into item atlas'
def bedrock(assets,out):
 files={};textures={};mapping={'format_version':2,'items':{}};names=[]
 for ident,carrier in ITEMS.items():
  title=ident.replace('_',' ').title();key='dr_cooking_'+ident;resource='dunerealms:cooking_'+ident
  mapping['items'].setdefault('minecraft:'+carrier,[]).append({'type':'definition',
   'model':'dunerealms:cooking/'+ident,'bedrock_identifier':resource,'display_name':title,
   'bedrock_options':{'icon':key,'allow_offhand':True,'creative_category':'items'},
   'components':{'!minecraft:food':{},'!minecraft:consumable':{}}})
  textures[key]={'textures':'textures/items/cooking/'+ident}
  files['textures/items/cooking/'+ident+'.png']=assets[f'assets/dunerealms/textures/item/cooking/{ident}.png']
  names.append('item.'+resource+'.name='+title)
 url='https://www.dunerealms.com/packs/food-workshops/bedrock/v1'
 files['manifest.json']=encode({'format_version':2,'header':{'name':'DuneRealms Food Workshops',
  'description':'Flour sacks and regional coal-fired food workshops','uuid':str(uuid.uuid5(uuid.NAMESPACE_URL,url)),
  'version':[1,0,0],'min_engine_version':[1,21,0]},'modules':[{'type':'resources',
  'uuid':str(uuid.uuid5(uuid.NAMESPACE_URL,url+'/resources')),'version':[1,0,0]}]})
 files['textures/item_texture.json']=encode({'resource_pack_name':'dunerealms_food_workshops','texture_name':'atlas.items','texture_data':textures})
 files['texts/en_US.lang']=('\n'.join(names)+'\n').encode();files['pack_icon.png']=files['textures/items/cooking/flour_mill.png']
 pack=out/'DuneRealms-Food-Workshops-Bedrock-v1.mcpack';write(pack,files)
 raw=encode(mapping);(out/'dunerealms-food-workshops-v2.json').write_bytes(raw)
 return {'packSha256':sha(pack.read_bytes()),'mappingSha256':sha(raw),'items':3}
def build(base,root,out,menus=None):
 out.mkdir(parents=True,exist_ok=True);assets=overlay(root)
 assert sha(base.read_bytes())==BASE,'Unknown network pack preimage'
 old=read(base);result=merge(old,assets);validate_atlas(result)
 path=out/'network-food-workshops.zip';write(path,result)
 proof={'sha256':sha(path.read_bytes()),'sha1':hashlib.sha1(path.read_bytes()).hexdigest(),
        'added':sorted(set(result)-set(old)),'changed':sorted(n for n in old if old[n]!=result[n])}
 assert len(proof['added'])==15 and len(proof['changed'])==4
 if menus:
  assert sha(menus.read_bytes())in PINS['menus'],'Unknown menu-art preimage'
  before=read(menus);after=merge(before,assets,'menu-art/pack/');write(out/'menus-food-workshops.jar',after)
  proof['menus']={'sha256':sha((out/'menus-food-workshops.jar').read_bytes()),'added':sorted(set(after)-set(before)),
                  'changed':sorted(n for n in before if before[n]!=after[n])}
 proof['bedrock']=bedrock(assets,out)
 (out/'artwork-proof.json').write_bytes(encode(proof));return proof
if __name__=='__main__':
 p=argparse.ArgumentParser();p.add_argument('baseline',type=Path);p.add_argument('overlay',type=Path);p.add_argument('output',type=Path);p.add_argument('--menus',type=Path);a=p.parse_args()
 print(json.dumps(build(a.baseline,a.overlay,a.output,a.menus),indent=2))
