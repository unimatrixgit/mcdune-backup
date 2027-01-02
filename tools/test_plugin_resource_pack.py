import json
from pathlib import Path
import sys
import tempfile
import hashlib
import unittest
sys.path.insert(0,str(Path(__file__).resolve().parent))
import plugin_resource_pack as pack

PNG=b'\x89PNG\r\n\x1a\n'+b'\0'*16
class DependencyTests(unittest.TestCase):
 def test_native_empty_air_builtin_is_not_a_general_missing_texture_bypass(self):
  key='assets/minecraft/models/block/air.json';obj={'textures':{'particle':'minecraft:missingno'}}
  pack.Closure({key:pack.encoded(obj)},{}).model(key)
  with self.assertRaises(ValueError):pack.Closure({'assets/test/models/air.json':pack.encoded(obj)},{}).validate()
  obj['elements']=[{'faces':{'north':{'texture':'#particle'}}}]
  with self.assertRaises(ValueError):pack.Closure({key:pack.encoded(obj)},{}).model(key)
 def test_zero_area_faces_do_not_require_invisible_texture_but_visible_faces_do(self):
  key='assets/test/models/plane.json';obj={'elements':[{'from':[0,0,8],'to':[16,16,8],'faces':{'east':{'texture':'#missing'}}}]}
  pack.Closure({key:pack.encoded(obj)},{}).validate()
  obj['elements'][0]['faces']={'north':{'texture':'#missing'}}
  with self.assertRaisesRegex(ValueError,'Unresolved'):pack.Closure({key:pack.encoded(obj)},{}).validate()
 def test_imported_templates_are_checked_in_bound_child_context(self):
  files={'assets/test/models/template.json':pack.encoded({'elements':[{'faces':{'north':{'texture':'#all'}}}]}),'assets/test/models/child.json':pack.encoded({'parent':'test:template','textures':{'all':'test:real'}}),'assets/test/textures/real.png':PNG}
  pack.Closure(files,{}).validate()
  files['assets/test/models/child.json']=pack.encoded({'parent':'test:template'})
  with self.assertRaisesRegex(ValueError,'Unresolved'):pack.Closure(files,{}).validate()
 def test_native_bare_face_slot_requires_an_existing_bound_texture(self):
  key='assets/test/models/solid.json';obj={'textures':{'all':'test:real'},'elements':[{'faces':{'north':{'texture':'all'}}}]}
  pack.Closure({key:pack.encoded(obj),'assets/test/textures/real.png':PNG},{}).validate()
  del obj['textures']['all']
  with self.assertRaises(ValueError):pack.Closure({key:pack.encoded(obj)},{}).validate()
 def test_item_display_entity_model_requires_an_explicit_item_atlas_sprite(self):
  files={'assets/test/items/entity/animal.json':pack.encoded({'model':{'type':'minecraft:model','model':'test:entity/animal'}}),
   'assets/test/models/entity/animal.json':pack.encoded({'textures':{'fur':'test:entity/animal','particle':'#fur'}}),
   'assets/test/textures/entity/animal.png':PNG}
  self.assertEqual(pack.required_item_sprites(files,{}),{'test:entity/animal'})
  with self.assertRaisesRegex(ValueError,'Item atlas missing'):pack.validate_item_atlas(files,{})
  files['assets/minecraft/atlases/items.json']=pack.encoded({'sources':[{'type':'minecraft:single','resource':'test:entity/animal','sprite':'test:entity/animal'}]})
  pack.validate_item_atlas(files,{})
 def test_historical_missing_default_font_is_rejected(self):
  files={'assets/minecraft/font/default.json':pack.encoded({'providers':[{'type':'reference','id':'dunerealms:imperial_menus'}]})}
  with self.assertRaisesRegex(ValueError,'Missing font'):pack.Closure(files,{}).validate()
 def test_font_cycles_and_missing_bitmap_fail(self):
  key='assets/test/font/a.json'
  for provider in ({'type':'reference','id':'test:a'},{'type':'bitmap','file':'test:absent.png'}):
   with self.assertRaises(ValueError):pack.Closure({key:pack.encoded({'providers':[provider]})},{}).validate()
 def test_parent_cycles_and_missing_texture_fail(self):
  key='assets/test/models/a.json'
  for obj in ({'parent':'test:a'},{'textures':{'layer0':'test:absent'}}):
   with self.assertRaises(ValueError):pack.Closure({key:pack.encoded(obj)},{}).validate()
 def test_inherited_face_variables_resolve_in_child_context(self):
  parent={'elements':[{'faces':{'north':{'texture':'#all'}}}]}
  files={'assets/test/models/child.json':pack.encoded({'parent':'test:parent','textures':{'all':'test:real'}}),'assets/test/textures/real.png':PNG}
  self.assertEqual(pack.Closure(files,{'assets/test/models/parent.json':pack.encoded(parent)}).validate()['models'],1)
 def test_duplicate_atlas_sprite_and_dangling_item_target_fail(self):
  source={'type':'minecraft:single','resource':'test:real'}
  with self.assertRaisesRegex(ValueError,'Duplicate atlas'):pack.Closure({'assets/minecraft/atlases/items.json':pack.encoded({'sources':[source,source]}),'assets/test/textures/real.png':PNG},{}).validate()
  with self.assertRaisesRegex(ValueError,'Missing model'):pack.Closure({'assets/test/items/a.json':pack.encoded({'model':{'type':'minecraft:model','model':'test:absent'}})},{}).validate()

class CompletePackTests(unittest.TestCase):
 @classmethod
 def setUpClass(cls):
  import os
  cls.vanilla=pack.client_assets(pack.ROOT/'build/resourcepack-cache',os.environ.get('DUNE_PACK_CLIENT'))
 def test_actual_complete_pack_closure_and_all224_equipment_keys(self):
  with tempfile.TemporaryDirectory() as tmp:
   out=Path(tmp)/('DuneRealms-Resources-'+'a'*40+'.zip');result=pack.build(out,'a'*40,self.vanilla);files=pack.read_zip(out)
   self.assertTrue(result['unified']);self.assertEqual(result['delivery'],'server')
   owner=pack.ROOT/'network/resource-pack/owner-items'
   if (owner/'baseline-02e.json').is_file():
    baseline=json.loads((owner/'baseline-02e.json').read_text(encoding='utf-8'))['entries']
    changes={r['path']:r['sha256'] for r in json.loads((owner/'inputs.json').read_text(encoding='utf-8'))['entries']}
    self.assertEqual(len(changes),654)
    excal=pack.ROOT/'network/resource-pack/excalibur/inputs.json'
    if excal.is_file():
     additions=json.loads(excal.read_text(encoding='utf-8'))['entries'];changes.update({r['path']:r['sha256'] for r in additions})
     import plugin_vanilla_art as art_compat
     import urllib.request
     compatibility=art_compat.compatibility_inputs()[1]['client']
     cache=pack.ROOT/'build/resourcepack-cache/minecraft-26.2-client.jar'
     if not cache.exists():
      with urllib.request.urlopen(compatibility['url'],timeout=60) as response:cache.write_bytes(response.read())
     self.assertEqual(hashlib.sha1(cache.read_bytes()).hexdigest(),compatibility['sha1'])
     older={k:v for k,v in pack.read_zip(cache).items() if k.startswith('assets/')}
     custom={k:v for k,v in files.items() if k.startswith('assets/dunerealms/')}
     pack.Closure(custom,dict(older,**files)).validate()
     pack.validate_block_layer(files,older,[r['path'] for r in additions])

     native_items={f'assets/dunerealms/{kind}/{item}.{extension}'
      for item in ('crysknife','maker_tooth')
      for kind,extension in (('items','json'),('models/item','json'),('textures/item','png'))}
     from plugin_dunechest_pack import ASSETS
     from plugin_spice_cookers import ASSETS as COOKER_ASSETS
     for asset in COOKER_ASSETS:
      self.assertEqual(files[asset],(pack.SOURCE/'overlay'/asset).read_bytes())
     spice_assets={
      'assets/minecraft/items/orange_dye.json',
      'assets/minecraft/items/yellow_dye.json',
      'assets/dunerealms/items/light_spice.json',
      'assets/dunerealms/models/item/light_spice.json',
      'assets/dunerealms/textures/item/light_spice.png',
     }
     for asset in spice_assets:
      self.assertEqual(files[asset],(pack.SOURCE/'overlay'/asset).read_bytes(),asset)
     from quest_arc_artwork import artwork as quest_artwork
     quest_assets=quest_artwork(pack.ROOT)
     self.assertEqual(len(quest_assets),42)
     for asset,payload in quest_assets.items():
      self.assertEqual(files[asset],payload,asset)
     machines=('gold_quarry','diamond_quarry','collector_station','dumping_station')
     engineering={f'assets/dunerealms/textures/block/tekkit/{machine}_{face}.png'
      for machine in machines for face in ('top','bottom','front','back','side')}
     models=['tekkit/'+machine for machine in machines]+['splitter_mk3','splitter_rim']
     engineering.update(f'assets/dunerealms/{folder}/{model}.json'
      for model in models for folder in ('items','models/block'))
     self.assertEqual(len(engineering),32)
     for asset in engineering:
      self.assertEqual(files[asset],(pack.SOURCE/'overlay'/asset).read_bytes(),asset)
     self.assertEqual(set(files),set(baseline)|set(changes)|{'CREDITS-Excalibur.txt'}|native_items|ASSETS|COOKER_ASSETS|spice_assets|set(quest_assets)|engineering)
    else:self.assertEqual(set(files),set(baseline))
    # Only the approved redesigned jerboa models and texture replace the owner baseline.
    changes.update({
     'assets/dunerealms/models/entity/jerboa.json': '6785d870031b326814b79a1f75fa0e69c1e0f2ba2c14644d4f046032a2c81df6',
     'assets/dunerealms/models/entity/jerboa_curled.json': 'dd089bd58ab333fe08910f1f826d904c170507e4e41930d94f6b09f216c264e9',
     'assets/dunerealms/models/entity/jerboa_walk_left.json': '13c9797d60e56719125474138c5efdcf0667b94df0e70e6998f3956f618a7012',
     'assets/dunerealms/models/entity/jerboa_walk_right.json': '52cb0005d6a90b5e3e8f73375c3795b00c7fe8d639794b84024343be010915ff',
     'assets/dunerealms/textures/entity/jerboa.png': '7cb10841fd92827f536c8138fdbebde7b0871de143cf8d5b715e7dc0d474f967',
    })
    supplied_items=pack.ROOT/'network/resource-pack/dune-items/publication-pins.json'
    if supplied_items.is_file():
     reviewed=json.loads(supplied_items.read_text(encoding='utf-8'))
     self.assertTrue(set(reviewed)<=set(files))
     for key,sha in reviewed.items():self.assertEqual(hashlib.sha256(files[key]).hexdigest(),sha,key)
     changes.update(reviewed)
    for key,expected in baseline.items():
     if key!='pack.mcmeta':self.assertEqual(hashlib.sha256(files[key]).hexdigest(),changes.get(key,expected),key)

   self.assertEqual(len([n for n in files if n.startswith('assets/dunerealms/items/equipment/')]),224)
   for key in ['ecology/jerboa_cooked_meat','equipment/uncommon_mk3_helmet','equipment/uncommon_mk3_chestplate','equipment/uncommon_mk3_leggings','equipment/uncommon_mk3_boots','currency/coin_001','spy_module']:
    self.assertIn('assets/dunerealms/items/'+key+'.json',files)
   self.assertIn('assets/dunerealms/font/card_art.json',files)
   self.assertEqual(result['vanillaArtwork']['textures'],2289)
   self.assertEqual(result['vanillaArtwork']['itemCatalog']['definitions'],1658)
   self.assertEqual(result['vanillaArtwork']['itemCatalog']['modelReferences'],2344)
   self.assertEqual(result['vanillaArtwork']['itemCatalog']['nativeGeneratedTrimSprites'],64)
   meta=json.loads(files['pack.mcmeta'])
   original_meta=json.loads(pack.read_zip(pack.ROOT/'network/resource-pack/mcgui/transport-0.8.6.zip')['pack.mcmeta'])
   self.assertEqual(meta['overlays'],original_meta['overlays'])
   import plugin_vanilla_art as art
   for key in art.PROTECTED:self.assertEqual(files[key],(pack.SOURCE/'overlay'/key).read_bytes())
   expected_custom={}
   item_overrides=pack.ROOT/'network/resource-pack/dune-items/custom'
   for directory in (pack.SOURCE/'legacy',pack.ROOT/'network/resource-pack/shared',pack.SOURCE/'overlay',item_overrides):
    for path in directory.rglob('*'):
     if path.is_file() and path.relative_to(directory).as_posix().startswith('assets/dunerealms/'):
      expected_custom[path.relative_to(directory).as_posix()]=path.read_bytes()
   for key,payload in expected_custom.items():self.assertTrue(files.get(key)==payload,key)
   self.assertNotIn('assets/minecraft/font/default.json',files)
   sprites={source['sprite'] for source in json.loads(files['assets/minecraft/atlases/items.json'])['sources']}
   self.assertIn('dunerealms:entity/jerboa',sprites)
   self.assertIn('assets/dunerealms/items/entity/tiny_worm.json',files)
   pack.validate_item_atlas(files,self.vanilla)
   transport=pack.read_zip(pack.ROOT/'network/resource-pack/mcgui/transport-0.8.6.zip')
   for name,payload in transport.items():
    if name!='pack.mcmeta':self.assertEqual(files[name],payload)
   self.assertGreater(result['validation']['models'],300)
   first=out.read_bytes();pack.build(out,'a'*40,self.vanilla);self.assertEqual(first,out.read_bytes())
   import plugin_menu_pack as contract
   self.assertTrue(contract.load_menu(Path(tmp),'a'*40)[1]['unified'])
   configs=contract.config_payloads(result);self.assertIn('delivery: server',configs['DunerealmsGUI/menu-pack.yml']);self.assertIn(result['packId'],configs['DunerealmsGUI/menu-pack.yml'])

if __name__=='__main__':unittest.main()
