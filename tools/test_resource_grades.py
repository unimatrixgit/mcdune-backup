import json,tempfile,unittest
from pathlib import Path
from apply_resource_grades import apply
class ResourceGradeTests(unittest.TestCase):
 def test_updates_only_resources_and_preserves_custom_templates_and_other_variant_rows(self):
  with tempfile.TemporaryDirectory()as work:
   p=Path(work)/'catalogue.json';g=Path(work)/'grades.json'
   template={'policy':'s1-item-metadata-v1','nativeRarity':{'COMMON':{'quality':'common'}},'templates':{'custom_iron':{'material':'iron_ingot','equipmentMark':14}},'materialGrades':{'IRON_INGOT':{'quality':'rare','equipmentMark':7,'itemClass':'resource'},'OTHER_VARIANT_RESOURCE':{'quality':'uncommon','equipmentMark':3,'itemClass':'resource'}}}
   p.write_text(json.dumps(template));g.write_text(json.dumps({'IRON_INGOT':{'quality':'common','equipmentMark':2,'itemClass':'resource'}}));apply(p,g);actual=json.loads(p.read_text())
   for key in ['policy','nativeRarity','templates']:self.assertEqual(actual[key],template[key])
   self.assertEqual(actual['materialGrades']['OTHER_VARIANT_RESOURCE'],template['materialGrades']['OTHER_VARIANT_RESOURCE']);self.assertEqual(actual['materialGrades']['IRON_INGOT']['quality'],'common')
 def test_non_resource_rewrite_is_rejected_without_writing(self):
  with tempfile.TemporaryDirectory()as work:
   p=Path(work)/'catalogue.json';g=Path(work)/'grades.json';original=json.dumps({'policy':'s1-item-metadata-v1','materialGrades':{}});p.write_text(original);g.write_text(json.dumps({'IRON_SWORD':{'quality':'rare','equipmentMark':7,'itemClass':'weapon'}}))
   with self.assertRaises(ValueError):apply(p,g)
   self.assertEqual(p.read_text(),original)
if __name__=='__main__':unittest.main()
