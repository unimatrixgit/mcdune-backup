import json,sys,tempfile,unittest,zipfile
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parent))
import build_cooking_bedrock as b
ROOT=Path(__file__).resolve().parents[1]

class BedrockCookingTest(unittest.TestCase):
 def test_all99_model_and_food_contracts_match_native_and_pack(self):
  rows=json.loads((ROOT/'network/content-assets/cookbook/regional-cooking.json').read_text())['items']
  with tempfile.TemporaryDirectory()as tmp:
   out=Path(tmp);proof=b.build(ROOT,out);mapping=json.loads((out/'dunerealms-cooking-beta-v2.json').read_bytes());defs=[d for group in mapping['items'].values()for d in group]
   self.assertEqual(len(defs),99);self.assertEqual(len({d['bedrock_identifier']for d in defs}),99)
   self.assertEqual(len({d['model']for d in defs}),99)
   with zipfile.ZipFile(out/'DuneRealms-Cooking-Beta-Bedrock-v1.mcpack')as z:
    textures=json.loads(z.read('textures/item_texture.json'))['texture_data'];manifest=json.loads(z.read('manifest.json'))
    self.assertNotEqual(manifest['header']['uuid'],manifest['modules'][0]['uuid'])
    self.assertEqual(len(textures),99)
    for row in rows:
     d=next(x for x in defs if x['model']==row['model']);key=d['bedrock_options']['icon'];self.assertIn(textures[key]['textures']+'.png',z.namelist())
     self.assertIn(d,mapping['items']['minecraft:'+row['material']])
     if row['kind']=='resource':self.assertEqual(d['components'],{'!minecraft:food':{},'!minecraft:consumable':{}})
     else:
      self.assertEqual(d['components']['minecraft:food']['nutrition'],row['nutrition']);self.assertEqual(d['components']['minecraft:food']['saturation'],row['saturation'])
      drink=row['kind']=='drink'or bool(row.get('alcohol'));self.assertEqual(d['components']['minecraft:food']['can_always_eat'],drink)
   first=(out/'DuneRealms-Cooking-Beta-Bedrock-v1.mcpack').read_bytes();b.build(ROOT,out);self.assertEqual(first,(out/'DuneRealms-Cooking-Beta-Bedrock-v1.mcpack').read_bytes())

if __name__=='__main__':unittest.main()
