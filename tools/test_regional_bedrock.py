import copy,json,tempfile,unittest,zipfile,io
from pathlib import Path
import build_regional_bedrock as b

ROOT=Path(__file__).parent
class RegionalBedrockTests(unittest.TestCase):
 def setUp(self):
  self.fixture=tempfile.TemporaryDirectory();self.policy=Path(self.fixture.name)/'RegionalFoodItem.java'
  self.policy.write_text('if(serving!=null&&!serving.drink()&&serving.nutrition()>0){ nutrition(Math.min(20,serving.nutrition()+2)); saturation(Math.min(20,serving.saturation()+2)); }')
 def tearDown(self):self.fixture.cleanup()
 def row(self,**changes):
  r={'kind':'meal','nutrition':8,'saturation':8,'hydration':0};r.update(changes);return r
 def test_buff_exactly_once_and_cap(self):
  for row,n,s in [(self.row(),10,10),(self.row(nutrition=19,saturation=19),20,20),(self.row(nutrition=0),0,8)]:
   original=copy.deepcopy(row);c=b.components(row);self.assertEqual(c['minecraft:food']['nutrition'],n);self.assertEqual(c['minecraft:food']['saturation'],s);self.assertEqual(row,original)
  self.assertEqual(b.components(self.row()),b.components(self.row()))
 def test_native_produce_uses_eat_and_hydration_can_always_eat(self):
  c=b.components(self.row(kind='produce',nutrition=3,saturation=2,hydration=3))
  self.assertEqual(c['minecraft:food'],{'nutrition':5,'saturation':4,'can_always_eat':True});self.assertEqual(c['minecraft:consumable']['animation'],'eat')
 def test_drinks_alcohol_and_resource_safety(self):
  for r in [self.row(kind='drink',hydration=32),self.row(kind='wine',alcohol={'chance':.2})]:
   c=b.components(r);self.assertEqual(c['minecraft:food']['nutrition'],8);self.assertTrue(c['minecraft:food']['can_always_eat']);self.assertEqual(c['minecraft:consumable']['animation'],'drink')
  self.assertEqual(b.components(self.row(kind='resource')),b.NO_FOOD)
 def test_native_policy_guard_requires_entire_bound_policy(self):
  self.assertEqual(b.food_policy(self.policy),'native-styled-add2-once')
  with tempfile.TemporaryDirectory() as td:
   p=Path(td)/'wrong.java';p.write_text('nutrition+2');self.assertRaises(ValueError,b.food_policy,p)
 def test_archive_reproducibility(self):
  one=b.archive({'z.txt':b'z','a.txt':b'a'});two=b.archive({'a.txt':b'a','z.txt':b'z'});self.assertEqual(one,two)
  with zipfile.ZipFile(io.BytesIO(one)) as z:self.assertEqual(z.namelist(),['a.txt','z.txt'])
 def test_conflicting_model_alias_fails_before_asset_reads(self):
  with tempfile.TemporaryDirectory() as td:
   root=Path(td);rows=[]
   for ident,kind in [('actual_food','produce'),('inedible_input','resource')]:
    rows.append(dict(self.row(kind=kind),id=ident,model='dunerealms:cooking/same',material='dried_kelp',name=ident))
   c=root/'c.json';c.write_text(json.dumps({'items':rows}));a=root/'a.json';a.write_text(json.dumps({'items':[],'crops':[]}))
   with self.assertRaisesRegex(ValueError,'Incompatible native aliases'):b.build(c,a,self.policy,[],[],root/'out','test')
   self.assertTrue((root/'out/blocked-conflicting-native-models.json').is_file());self.assertFalse((root/'out/dunerealms-regional-foods-v2.json').exists())
 def test_real_outputs_no_duplicate_legacy_and_components_only(self):
  out=ROOT/'output';proof=out/'manifest-proof.json'
  if not proof.exists():self.skipTest('Final canonical output pending native split')
  p=b.read(proof);new=b.read(out/'dunerealms-regional-foods-v2.json');keys=set();bedrock=set()
  for path in [out/'dunerealms-regional-foods-v2.json']+[out/n for n in p['legacyOutputs']]:
   m=b.read(path)
   for carrier,defs in m['items'].items():
    for d in defs:
     key=d['model'],carrier;self.assertNotIn(key,keys);keys.add(key);self.assertNotIn(d['bedrock_identifier'],bedrock);bedrock.add(d['bedrock_identifier'])
  for delta in p['legacyComponents']:
   self.assertEqual(delta['after'],b.components(next(r for r in b.read(ROOT/'regional-cooking.json')['items'] if r['id']==delta['ids'][0])))
  self.assertEqual(len([d for v in new['items'].values() for d in v]),p['additiveDefinitions'])
if __name__=='__main__':unittest.main()
