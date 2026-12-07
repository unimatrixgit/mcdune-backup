import json,sys,unittest
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parent))
import food_workshop_artwork as a
ROOT=Path(__file__).resolve().parents[1]
class WorkshopArtworkTest(unittest.TestCase):
 def test_registered_sprites_preserve_existing_item_atlas_sources(self):
  files=a.overlay(ROOT/'network/resource-pack/food-workshops/overlay')
  legacy={'type':'minecraft:single','resource':'dunerealms:entity/jerboa','sprite':'dunerealms:entity/jerboa'}
  before={a.ATLAS:a.encode({'sources':[legacy]}),'unchanged':b'keep'}
  merged=a.merge(before,files);sources=json.loads(merged[a.ATLAS])['sources']
  self.assertEqual(sources[0],legacy);self.assertEqual(len(sources),10);self.assertEqual(merged['unchanged'],b'keep')
  a.validate_atlas(merged)
  missing=dict(merged);missing[a.ATLAS]=a.encode({'sources':[legacy]})
  with self.assertRaisesRegex(AssertionError,'atlas'):a.validate_atlas(missing)
 def test_workshop_texture_does_not_replace_an_existing_item(self):
  files=a.overlay(ROOT/'network/resource-pack/food-workshops/overlay')
  with self.assertRaisesRegex(AssertionError,'existing workshop'):
   a.merge({'assets/dunerealms/items/cooking/flour_sack.json':b'existing'},files)
if __name__=='__main__':unittest.main()
