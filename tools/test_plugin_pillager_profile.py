import copy
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch
import zipfile
sys.path.insert(0,str(Path(__file__).resolve().parent))
import plugin_pillager_abi as abi
from plugin_menu_pack import config_payloads
from plugin_pack_properties import fields, plan as plan_pack_properties
from test_plugin_fleet_install import jar,Service,SOURCE
spec=importlib.util.spec_from_file_location('pillager_installer',Path(__file__).with_name('install-plugin-fleet.py'))
installer=importlib.util.module_from_spec(spec);spec.loader.exec_module(installer)
ROOT=Path(__file__).resolve().parents[1]
BASELINE=Path(os.environ['DUNE_PILLAGER_BASELINE_DIR']) if 'DUNE_PILLAGER_BASELINE_DIR' in os.environ else None


def compiled_artifact(module, filename):
 return BASELINE/filename if BASELINE is not None else ROOT/module/'build/libs'/filename


class PillagerProfileTests(unittest.TestCase):
 def setUp(self):
  self.tmp=tempfile.TemporaryDirectory();self.addCleanup(self.tmp.cleanup);self.root=Path(self.tmp.name)
  self.art=self.root/'art';self.art.mkdir();self.game=self.root/'game';self.game.mkdir();(self.game/'server.properties').write_text('motd=Keep this\n');self.plugins=self.game/'plugins';self.plugins.mkdir()
  for name,filename in [('JarvisTranslator','jarvistranslator.jar'),('DuneCore','Core.jar'),('DuneEss','Ess.jar'),('DuneTerrain','Terrain.jar'),('MedievalFactions','MF.jar'),('WorldGuard','WorldGuard.jar'),('MCGUI','MCGUI.jar'),('DunerealmsGUI','GUI.jar'),('DuneMenus','Menus.jar')]:jar(self.plugins/filename,name)
  for name,filename in [('JarvisTranslator','jarvistranslator.jar'),('DuneTerrain','Terrain.jar'),('DunerealmsGUI','GUI.jar'),('DuneMenus','Menus.jar')]:jar(self.art/filename,name)
  self.manifest={'sourceCommit':SOURCE,'plugins':[dict(installer.identity(p),filename=p.name,sha256=installer.digest(p)) for p in self.art.glob('*.jar')]};(self.art/'release-manifest.json').write_text(json.dumps(self.manifest))
  fixture={'variants':[{'kind':kind,'sha256':installer.digest(self.plugins/name)} for kind,name in [('jarvis','jarvistranslator.jar'),('core','Core.jar'),('ess','Ess.jar')]],'parents':{},'reflectionRequirements':[]}
  (self.art/'preserved-backend-abi.json').write_text(json.dumps(fixture));(self.art/'retained-arrakis-terrain.json').write_text('{}');(self.art/'pillager-accepted-frontends.json').write_text('{}')
  self.inventory={'mode':'pillager-preserve-economy','menuPack':{'url':'https://example.invalid/pack.zip'},'servers':[{'id':'arrakis','root':str(self.game.resolve()),'serviceUnit':'arrakis.service','artifacts':['jarvistranslator.jar','Terrain.jar','GUI.jar','Menus.jar']}]}
  patches={
   'load_menu':lambda *a:({}, {'unified':True}), 'verify_public_menu':lambda *a:None,
   'config_payloads':lambda *a:{},'contract_for_actual':lambda *a:{},'verify_backend_abi':lambda *a:{'requiredDescriptors':69},
   'verify_pillager_abi':lambda *a:{'verified':True},'verify_accepted_frontends':lambda *a:{'identicalClasses':73},'verify_menu_resources':lambda *a:{'identicalClasses':123},'verify_pillager_terrain':lambda *a:{'retainedClasses':28},
  }
  for name,value in patches.items():p=patch.object(installer,name,value);p.start();self.addCleanup(p.stop)
  p=patch.object(installer.pack_properties,'plan',return_value=None);p.start();self.addCleanup(p.stop)
  p=patch.object(installer,'REVIEWED_TERRAIN_SHA256',installer.digest(self.plugins/'Terrain.jar'));p.start();self.addCleanup(p.stop)
 def plan(self):return installer.plan(self.art,self.inventory,SOURCE)
 def test_explicit_profile_retains_all_other_jars_and_failed_start_restores_exact_files(self):
  before={p.name:p.read_bytes() for p in self.plugins.iterdir()};plan=self.plan()
  self.assertTrue({'Core.jar','Ess.jar','MF.jar','MCGUI.jar'}.issubset({r['filename'] for r in plan['servers'][0]['retained']}))
  with self.assertRaises(RuntimeError):installer.apply(plan,self.root/'backups',Service(fail_start=True))
  self.assertEqual(before,{p.name:p.read_bytes() for p in self.plugins.iterdir()})
 def test_economy_replacement_wrong_world_terrain_and_changed_gui_are_blocked(self):
  self.inventory['servers'][0]['id']='caladan'
  with self.assertRaisesRegex(ValueError,'Arrakis-only'):self.plan()
  self.inventory['servers'][0]['id']='arrakis';jar(self.art/'GUI.jar','DunerealmsGUI','changed');self.manifest['plugins']=[dict(installer.identity(self.art/e['filename']),filename=e['filename'],sha256=installer.digest(self.art/e['filename'])) for e in self.manifest['plugins']];(self.art/'release-manifest.json').write_text(json.dumps(self.manifest))
  with self.assertRaisesRegex(ValueError,'exact accepted GUI'):self.plan()
 def test_no_pack_or_missing_provenance_dependency_is_blocked(self):
  self.inventory['servers'][0]['artifacts'].remove('Terrain.jar')
  with self.assertRaisesRegex(ValueError,'provenance'):self.plan()
  self.inventory['menuPack']=None
  with self.assertRaisesRegex(ValueError,'verified unified'):self.plan()
 def test_economy_artifact_is_never_an_allowed_feature_upgrade(self):
  jar(self.art/'Ess.jar','DuneEss','new');self.manifest['plugins'].append(dict(installer.identity(self.art/'Ess.jar'),filename='Ess.jar',sha256=installer.digest(self.art/'Ess.jar')));(self.art/'release-manifest.json').write_text(json.dumps(self.manifest));self.inventory['servers'][0]['artifacts'].append('Ess.jar')
  with self.assertRaisesRegex(ValueError,'may replace only'):self.plan()
 def test_runtime_drift_after_plan_stops_before_service_mutation(self):
  plan=self.plan();(self.plugins/'Core.jar').write_bytes(b'changed');service=Service()
  with self.assertRaises(ValueError):installer.apply(plan,self.root/'backup',service)
  self.assertFalse(any(c[0]=='stop' for c in service.calls))

 def test_crysknife_projects_matching_pack_pins_without_changing_mcgui_engine(self):
  pack={'unified':True,'sourceCommit':SOURCE,'sha1':'1'*40,'sha256':'2'*64,
        'packId':'c24c7cf5-a292-539d-971f-a96d8b838162'}
  for relative,content in config_payloads(dict(pack,sourceCommit='b'*40,sha1='3'*40)).items():
   target=self.plugins/relative
   target.parent.mkdir()
   target.write_bytes(content.encode())
  engine=self.plugins/'MCGUI/config.yml'
  engine_before=engine.read_bytes()
  self.inventory['mode']='arrakis-crysknife'
  self.inventory['servers'][0].update(serviceUnit='dune-arrakis.service',artifacts=['jarvistranslator.jar','Terrain.jar'])
  with patch.multiple(installer,ARRAKIS_ROOT=self.game.resolve(),
       CRYSKNIFE_PRIOR_JARVIS_SHA256=installer.digest(self.plugins/'jarvistranslator.jar'),
       load_menu=lambda *a:(None,pack),config_payloads=config_payloads), \
       patch.object(installer.pack_properties,'plan',side_effect=plan_pack_properties):
   deployment=self.plan()
  installer.apply(deployment,self.root/'crysknife-rollback',Service())
  properties=fields((self.game/'server.properties').read_bytes())
  gui=dict(line.split(': ',1) for line in (self.plugins/'DunerealmsGUI/menu-pack.yml').read_text().splitlines()
           if not line.startswith('#'))
  for prop,key in [('resource-pack','url'),('resource-pack-sha1','sha1'),('resource-pack-id','pack-id')]:
   self.assertEqual(properties[prop],json.loads(gui[key]))
  self.assertEqual(gui['delivery'],'server')
  self.assertEqual(engine.read_bytes(),engine_before)


class PillagerAbiTests(unittest.TestCase):
 def test_compiled_jarvis_retains_both_actual_variants_and_missing_api_fails(self):
  fixture=json.loads((ROOT/'JarvisConnector/src/test/resources/retained-jarvis-public-abi.json').read_text());path=compiled_artifact('JarvisConnector','jarvistranslator.jar')
  result=abi.verify_contract(path,fixture);self.assertEqual(result['classes'],83);self.assertGreaterEqual(result['descriptors'],363)
  broken=copy.deepcopy(fixture);broken['classes']['com/dunerealms/jarvis/JarvisTranslator']['methods'].append(['missingPaidBypass','()V'])
  with self.assertRaisesRegex(ValueError,'missingPaidBypass'):abi.verify_contract(path,broken)
 def test_internal_economy_and_home_npc_implementations_are_byte_pinned(self):
  fixture=json.loads((ROOT/'JarvisConnector/src/test/resources/retained-jarvis-public-abi.json').read_text())
  self.assertEqual(len(fixture['unchangedClassSha256']),77)
  for name in ('ExchangeInventory','OrganisationHomeNpcs'):
   self.assertIn('com/dunerealms/jarvis/'+name+'.class',fixture['unchangedClassSha256'])
  broken=copy.deepcopy(fixture);broken['unchangedClassSha256']['com/dunerealms/jarvis/ExchangeInventory.class']='0'*64
  with self.assertRaisesRegex(ValueError,'Retained implementation changed'):
   abi.verify_contract(compiled_artifact('JarvisConnector','jarvistranslator.jar'),broken)
 def test_menu_artwork_may_change_but_no_class_or_unrelated_resource_may_change(self):
  with tempfile.TemporaryDirectory() as tmp:
   before=Path(tmp)/'old.jar';after=Path(tmp)/'new.jar'
   def write(path,code=b'fixed',other=b'keep'):
    with zipfile.ZipFile(path,'w') as z:z.writestr('Menu.class',code);z.writestr('other.txt',other);z.writestr('plugin.yml','name: DuneMenus')
   write(before);write(after)
   self.assertEqual(abi.verify_menu_resources(after,before)['identicalClasses'],1)
   write(after,code=b'changed')
   with self.assertRaises(ValueError):abi.verify_menu_resources(after,before)
   write(after,other=b'changed')
   with self.assertRaises(ValueError):abi.verify_menu_resources(after,before)
 def test_current_compiled_frontends_match_accepted_classes_and_resource_content(self):
  fixture=json.loads((ROOT/'DuneMenus/src/test/resources/pillager-accepted-frontends.json').read_text())
  result=abi.verify_menu_contract(compiled_artifact('DuneMenus','DuneMenus.jar'),fixture)
  self.assertEqual(abi.archive_content_hash(compiled_artifact('DuneRealmsGUI','DunerealmsGUI.jar')),fixture['guiContentTreeSha256'])
  self.assertEqual(result['identicalClasses'],73);self.assertEqual(result['unchangedResources'],3223)
 @unittest.skipIf(os.name=='nt','Literal GUI archive hash is enforced on canonical Linux CI; Windows ZIP metadata differs')
 def test_canonical_gui_archive_is_byte_identical_to_the_deployed_release(self):
  fixture=json.loads((ROOT/'DuneMenus/src/test/resources/pillager-accepted-frontends.json').read_text())
  abi.verify_accepted_frontends(compiled_artifact('DuneMenus','DuneMenus.jar'),compiled_artifact('DuneRealmsGUI','DunerealmsGUI.jar'),fixture)
 def test_vendor_hash_mismatch_fails_before_loading_any_runtime(self):
  with tempfile.TemporaryDirectory() as tmp:
   p=Path(tmp)/'vendor.jar';p.write_bytes(b'not reviewed')
   with self.assertRaisesRegex(ValueError,'reviewed input'):abi.verify_contract(p,{'sha256':'0'*64,'classes':{}},True)

if __name__=='__main__':unittest.main()
