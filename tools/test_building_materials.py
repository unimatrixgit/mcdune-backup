import json,struct,tempfile,unittest,zipfile,zlib
from pathlib import Path
import building_materials as b

def rgba(path):
 data=path.read_bytes();w,h=struct.unpack('>II',data[16:24]);compressed=b'';p=8
 while p<len(data):
  n=struct.unpack('>I',data[p:p+4])[0];kind=data[p+4:p+8]
  if kind==b'IDAT':compressed+=data[p+8:p+8+n]
  p+=n+12
 raw=zlib.decompress(compressed);stride=w*4;last=bytearray(stride);rows=[];p=0
 for _ in range(h):
  mode=raw[p];p+=1;row=bytearray(raw[p:p+stride]);p+=stride
  for i in range(stride):
   a=row[i-4]if i>=4 else 0;c=last[i-4]if i>=4 else 0;up=last[i]
   if mode==1:v=a
   elif mode==2:v=up
   elif mode==3:v=(a+up)//2
   elif mode==4:
    q=a+up-c;pa,pb,pc=abs(q-a),abs(q-up),abs(q-c);v=a if pa<=pb and pa<=pc else up if pb<=pc else c
   else:v=0
   row[i]=(row[i]+v)&255
  rows.append(row);last=row
 return lambda x,y:tuple(rows[y][x*4:x*4+4])

class MaterialsTest(unittest.TestCase):
 def test_texture_layer_is_complete_deterministic_and_never_overrides_gui(self):
  with tempfile.TemporaryDirectory()as d:
   a,c=Path(d)/'a.zip',Path(d)/'c.zip';b.build(a);b.build(c);self.assertEqual(a.read_bytes(),c.read_bytes())
   data=b.entries(a);self.assertEqual(len(data),163)
   self.assertTrue(all(n=='pack.mcmeta'or n.startswith('assets/minecraft/textures/block/')for n in data))
   self.assertEqual(json.loads(data['pack.mcmeta'])['pack']['min_format'],88)
 def test_glass_and_pane_uvs_remain_see_through(self):
  root=b.ART/'overlay/assets/minecraft/textures/block'
  clear=rgba(root/'glass.png');self.assertEqual(clear(128,128)[3],0)
  pane=rgba(root/'glass_pane_top.png');self.assertEqual(pane(0,128)[3],0);self.assertGreater(pane(128,128)[3],0)
  for color in 'white orange magenta light_blue yellow lime pink gray light_gray cyan purple blue brown green red black'.split():
   glass=rgba(root/(color+'_stained_glass.png'));self.assertLessEqual(glass(128,128)[3],40);self.assertEqual(glass(2,128)[3],255)
  self.assertEqual(rgba(root/'tinted_glass.png')(128,128)[3],255)
 def test_species_and_colour_variants_are_not_aliases(self):
  data=json.loads((b.ART/'textures.json').read_text())['entries'];values=[v['sha256']for n,v in data.items()if n.endswith('.png')]
  self.assertEqual(len(values),161);self.assertEqual(len(set(values)),161)
 def test_unknown_lobby_jar_is_rejected(self):
  with tempfile.TemporaryDirectory()as d:
   x=Path(d)/'wrong.jar';x.write_bytes(b'wrong')
   with self.assertRaisesRegex(ValueError,'Unknown Lobby'):b.assemble(x,x,Path(d)/'out.jar','unused')
if __name__=='__main__':unittest.main()
