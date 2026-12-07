import copy
import hashlib
import json
from pathlib import Path
import sys
import unittest
sys.path.insert(0,str(Path(__file__).resolve().parent))
import plugin_backend_abi as abi
ROOT=Path(__file__).resolve().parents[1]

class PreservedBackendAbiTests(unittest.TestCase):
 @classmethod
 def setUpClass(cls):
  cls.fixture=json.loads((ROOT/'DuneMenus/src/test/resources/preserved-backend-abi.json').read_text())
  cls.front=[ROOT/path for path in ('DuneMenus/build/libs/DuneMenus.jar','DuneRealmsGUI/build/libs/DunerealmsGUI.jar','DuneNPC/build/libs/DuneRealms-NPC.jar','DuneLobby/build/libs/DuneRealms-Lobby.jar')]
  cls.source=ROOT/'DuneRealmsGUI/src/main/java/com/dunerealms/gui/HouseBridge.java'
 def test_reviewed_deployed_pillager_jarvis_is_an_explicit_retained_variant(self):
  sha='663c28c5fb246b3d5c14b2faeaf0b6c000e38a53b3d45459221e4d3b85f242c3'
  matches=[v for v in self.fixture['variants'] if v['kind']=='jarvis' and v['sha256']==sha]
  self.assertEqual(len(matches),1)
  actual=abi.jar_classes(ROOT/'JarvisConnector/build/libs/jarvistranslator.jar')
  for name,expected in matches[0]['classes'].items():
   for kind in ('methods','fields'):
    for member in expected[kind]:self.assertIn(member,actual[name][kind])
 def contract(self,j,c):return {'backendSha256':j['sha256'],'classes':dict(self.fixture['parents'],**j['classes'],**c['classes']),'reflectionRequirements':self.fixture['reflectionRequirements']}
 def test_current_compiled_gui_npc_and_lobby_link_to_all_actual_backend_variants(self):
  self.assertEqual(hashlib.sha256(self.source.read_text(encoding='utf-8').encode()).hexdigest(),self.fixture['reflectionSourceSha256'])
  jarvis=[v for v in self.fixture['variants'] if v['kind']=='jarvis'];cores=[v for v in self.fixture['variants'] if v['kind']=='core']
  self.assertEqual(len(jarvis),3);self.assertEqual(len(cores),4)
  for j in jarvis:
   for c in cores:
    with self.subTest(jarvis=j['filename'],core=c['filename']):
     result=abi.verify(self.front,self.contract(j,c),self.source);self.assertGreaterEqual(result['requiredDescriptors'],69);self.assertEqual(result['missing'],[])
 def test_retained_essentials_variants_expose_the_original_npc_command_roots(self):
  variants=[v for v in self.fixture['variants'] if v['kind']=='ess'];self.assertEqual(len(variants),3)
  for row in variants:self.assertTrue({'duneess','server','exchange'}.issubset(row['commands']))
 def test_missing_or_changed_backend_signature_fails_instead_of_assuming_version_compatibility(self):
  j=next(v for v in self.fixture['variants'] if v['kind']=='jarvis');c=next(v for v in self.fixture['variants'] if v['kind']=='core')
  broken=copy.deepcopy(self.contract(j,c));owner='com/dunerealms/jarvis/JarvisTranslator'
  broken['classes'][owner]['methods']=[row for row in broken['classes'][owner]['methods'] if row[0]!='requestExchange']
  with self.assertRaisesRegex(ValueError,'requestExchange'):abi.verify(self.front,broken,self.source)
 def test_missing_cash_enum_constant_is_detected(self):
  j=next(v for v in self.fixture['variants'] if v['kind']=='jarvis');c=next(v for v in self.fixture['variants'] if v['kind']=='core')
  broken=copy.deepcopy(self.contract(j,c));broken['classes']['com/dunerealms/jarvis/DunemarkDenomination']['fields']=[]
  with self.assertRaises(ValueError):abi.verify(self.front,broken,self.source)
 def test_invalid_classfile_is_rejected(self):
  with self.assertRaises(ValueError):abi.parse_class(b'not a class')

if __name__=='__main__':unittest.main()
