import io,json,struct,tempfile,unittest,zipfile,zlib
from pathlib import Path
from build_hydration_hud import assets,build,archive

class HydrationHudTest(unittest.TestCase):
 def test_java_geometry_is_exact_and_default_assets_are_not_overridden(self):
  java,bedrock=assets();self.assertEqual(len(java),2)
  font=json.loads(java['assets/dunerealms/font/hydration.json']);spaces=font['providers'][0]['advances']
  self.assertEqual(spaces['\ue7f0']+82+spaces['\ue7f1'],0)
  self.assertEqual([x['ascent']for x in font['providers'][1:]],[-16,-6])
  for provider in font['providers'][1:]:self.assertEqual(len(provider['chars']),21);self.assertEqual(provider['height'],9)
  raw=java['assets/dunerealms/textures/gui/hydration.png'];self.assertEqual(struct.unpack('>II',raw[16:24]),(81,189))
  self.assertEqual(raw,bedrock['textures/ui/dunerealms_hydration.png'])
 def test_bedrock_uses_native_factories_and_leaves_existing_actionbars_available(self):
  _,bedrock=assets();ui=json.loads(bedrock['ui/hud_screen.json'])
  self.assertNotIn('root_panel',ui);self.assertNotIn('hud_actionbar_text_factory',ui)
  self.assertEqual(len(ui['dunerealms_hydration']['controls']),42)
  for kind in ['classic','classic_touch','pocket']:
   self.assertEqual(ui['dunerealms_hydration_'+kind]['factory']['name'],'hud_actionbar_text_factory')
   self.assertTrue(ui['dunerealms_hydration_'+kind]['factory']['control_ids']['hud_actionbar_text'].startswith('hud_actionbar_text@hud.'))
  self.assertEqual(ui['dunerealms_hydration_classic_touch']['offset'][0]-ui['dunerealms_hydration_classic']['offset'][0],20)
  for control in ui['dunerealms_hydration_pocket_display']['controls']:self.assertEqual(next(iter(control.values()))['offset'],[0,0])
  self.assertIn("DRHYD:",ui['hud_actionbar_text']['visible'])
  self.assertEqual(ui['not_centered_gui_elements/hunger_rend']['offset'],[-2,12])
 def test_additive_pack_keeps_every_old_byte_and_rejects_bad_baselines(self):
  import hashlib
  with tempfile.TemporaryDirectory()as tmp:
   root=Path(tmp);base=root/'base.zip';base.write_bytes(archive({'pack.mcmeta':b'{"pack":{}}','old/file.bin':b'keep me'}));digest=hashlib.sha256(base.read_bytes()).hexdigest()
   proof=build(root/'out',base,digest);self.assertEqual(proof['java']['retainedEntries'],2)
   with zipfile.ZipFile(root/'out/network-with-hydration.zip')as z:self.assertEqual(z.read('old/file.bin'),b'keep me')
   with self.assertRaises(ValueError):build(root/'bad',base,'0'*64)
if __name__=='__main__':unittest.main()
