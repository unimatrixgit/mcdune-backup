"""Immutable extension of the successful PR605 packs: fauna-only changes."""
import argparse,json,pathlib,importlib.util,hashlib
ROOT=pathlib.Path(__file__).resolve().parents[1]
SPEC=importlib.util.spec_from_file_location('repair',ROOT/'tools/build-resourcepack-repair.py')
repair=importlib.util.module_from_spec(SPEC);SPEC.loader.exec_module(repair)
OLD=json.loads((ROOT/'DuneRealmsGUI/resourcepack-repair/manifest.json').read_text())
ART=ROOT/'DuneRealmsGUI/ecology'
# Keep this immutable v6 rebuild independent of later live jerboa redesigns.
# These five assets come from the SHA-256 verified Arrakis v6 archive in manifest.json.
JERBOA_V6=ROOT/'DuneRealmsGUI/fauna-pack/historical-v6'
ITEMS=('jerboa_egg','chukka_egg','chukka_raw_meat','chukka_cooked_meat','dunesponge','dunesponge_filled','farmers_bucket','blood_vial','water_of_life')
JERBOAS=('jerboa','jerboa_walk_left','jerboa_walk_right','jerboa_curled')
def add_items(entries):
 result=dict(entries)
 for name in ITEMS:
  result[f'assets/dunerealms/textures/item/ecology/{name}.png']=(ART/'food-icons'/f'{name}.png').read_bytes()
  result[f'assets/dunerealms/models/item/ecology/{name}.json']=repair.encode({'parent':'minecraft:item/generated','textures':{'layer0':f'dunerealms:item/ecology/{name}'}})
  result[f'assets/dunerealms/items/ecology/{name}.json']=repair.encode({'model':{'type':'minecraft:model','model':f'dunerealms:item/ecology/{name}'}})
 return result

def arrakis(entries):
 result=dict(entries)
 for name in JERBOAS:
  result[f'assets/dunerealms/models/entity/{name}.json']=repair.encode(json.loads((JERBOA_V6/'models'/f'{name}.json').read_text()))
 result['assets/dunerealms/textures/entity/jerboa.png']=(JERBOA_V6/'textures/jerboa.png').read_bytes()
 # Native chicken texture variants are confined to the Arrakis material layer.
 for variant in ('temperate','warm','cold'):
  for baby in (False,True):
   suffix='_baby' if baby else ''
   result[f'assets/minecraft/textures/entity/chicken/chicken_{variant}{suffix}.png']=(ART/'textures'/f'chukka{suffix}.png').read_bytes()
 result['assets/minecraft/textures/entity/chicken.png']=(ART/'textures/chukka.png').read_bytes()
 result['licenses/Runes-and-Dunes-MIT.txt']=(ART/'vendor/runes-and-dunes/NOTICE.txt').read_bytes().replace(b'\r\n',b'\n')
 return result

def build(inputs,output):
 output.mkdir(parents=True,exist_ok=True)
 manifest={'resourcePackVersion':[97,1],'baseId':OLD['baseId'],'planetId':OLD['planetId'],'base':{},'planets':{}}
 for scope,record in OLD['base'].items():
  entries=repair.read_pack(inputs/record['filename'],record['sha256'])
  filename='DuneRealms-Network-Artwork-'+('Lobby-' if scope=='lobby' else '')+'v5.zip'
  manifest['base'][scope]={**repair.write_pack(output,filename,add_items(entries)),'previous':{'url':record['url'],'sha1':record['sha1'],'sha256':record['sha256']}}
 record=OLD['planets']['arrakis'];entries=repair.read_pack(inputs/record['filename'],record['sha256'])
 manifest['planets']['arrakis']={**repair.write_pack(output,'DuneRealms-Materials-arrakis-v6.zip',arrakis(entries)),'previous':{'url':record['url'],'sha1':record['sha1'],'sha256':record['sha256']}}
 (output/'manifest.json').write_text(json.dumps(manifest,indent=2)+'\n',encoding='utf-8',newline='\n')
 return manifest

if __name__=='__main__':
 p=argparse.ArgumentParser(description=__doc__);p.add_argument('inputs',type=pathlib.Path);p.add_argument('output',type=pathlib.Path);a=p.parse_args()
 print(json.dumps(build(a.inputs,a.output),indent=2))
