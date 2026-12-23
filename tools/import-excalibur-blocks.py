"""Import reviewed creator assets under Owner-attested permission, without modifying image/model bytes."""
import argparse,hashlib,json,sys
from pathlib import Path
from zipfile import ZipFile
sys.path.insert(0,str(Path(__file__).resolve().parent))
import plugin_resource_pack as pack
SHA='9ca0285b0a61f150dda1900eb392c46d50ea1772eb3cd6e0c3ed13d311646722'
ENTITY=('chest/','bed/','signs/','bell/','conduit/','decorated_pot/','enchantment/')
def allowed(key):
 return key.startswith(('assets/minecraft/textures/block/','assets/minecraft/models/block/','assets/minecraft/blockstates/')) or any(key.startswith('assets/minecraft/textures/entity/'+s) for s in ENTITY)
def main(archive):
 if hashlib.sha256(archive.read_bytes()).hexdigest()!=SHA:raise ValueError('Official Excalibur input differs')
 root=pack.ROOT/'network/resource-pack/excalibur';root.mkdir(parents=True,exist_ok=True)
 protected=set(pack.plugin_vanilla_art.PROTECTED)|{'assets/minecraft/'+kind+'/'+n+'.json' for kind in ('blockstates','models/block') for n in ('dried_kelp_block','suspicious_sand')}
 with ZipFile(archive) as z:
  selected={n:z.read(n) for n in z.namelist() if not n.endswith('/') and allowed(n) and n not in protected}
  native=pack.client_assets(pack.ROOT/'build/resourcepack-cache');allfiles=dict(native,**selected);todo=[]
  for key,data in allfiles.items():
   if key.endswith('.json') and ('/blockstates/' in key or '/items/' in key):
    d=json.loads(data)
    todo.extend(pack.path_for(r,'models') for r in [*pack.strings_named(d,'model'),*pack.strings_named(d,'base')])
  reached=set()
  while todo:
   key=todo.pop()
   if key in reached:continue
   reached.add(key)
   if key not in allfiles:continue
   parent=json.loads(allfiles[key]).get('parent')
   if parent and not parent.split(':')[-1].startswith('builtin/'):todo.append(pack.path_for(parent,'models'))
  unused=[key for key in selected if '/models/' in key and key not in reached]
  selected={key:data for key,data in selected.items() if key not in unused}
  for old in (root/'overlay').rglob('*'):
   if old.is_file() and old.relative_to(root/'overlay').as_posix() not in selected:old.unlink()
  for key,data in selected.items():
   if '..' in Path(key).parts:raise ValueError('Unsafe asset path')
   target=root/'overlay'/key;target.parent.mkdir(parents=True,exist_ok=True);target.write_bytes(data)
  (root/'CREATOR-LICENSE.txt').write_bytes(z.read('README.txt'))
  info={'creator':'Matt Dillow (Maffhew)','officialProject':'https://www.planetminecraft.com/texture-pack/excalibur/','officialDownload':'https://cdn.modrinth.com/data/hJAzl1Bs/versions/lk2oxwrP/Excalibur_V26.3_01.zip','archiveSha256':SHA,'archiveSha1':'97348d602be6def05fdfa9eee339ac64be5badd6','license':'CC BY-NC-ND3.0, creator conditions retained','mergePermission':'Owner directly attested I have permission to merge on2026-11-29; no general public derivative permission claimed','clientTarget':'26.3 native root assets;26.2 overlay contains armour trim palettes only, not blocks','excludedUnreachableOptionalModels':unused,'excludedProtectedPaths':sorted(protected),'entries':[{'path':n,'sha256':hashlib.sha256(b).hexdigest()} for n,b in sorted(selected.items())]}
  (root/'inputs.json').write_text(json.dumps(info,indent=2)+'\n',encoding='utf-8')
  print('Imported',len(selected),'assets; excluded',len(unused),'unreachable optional models')
if __name__=='__main__':
 parser=argparse.ArgumentParser();parser.add_argument('--archive',type=Path,required=True);main(parser.parse_args().archive)
