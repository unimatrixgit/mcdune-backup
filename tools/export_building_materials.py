"""Export authored material atlases to native 256px Minecraft texture/alpha layouts."""
from pathlib import Path
import hashlib,json
from PIL import Image

ROOT=Path(__file__).resolve().parents[1]/'network/resource-pack/dune-building-materials'
COLOURS='white orange magenta light_blue yellow lime pink gray light_gray cyan purple blue brown green red black'.split()
OUT=ROOT/'overlay/assets/minecraft/textures/block'
def sha(b):return hashlib.sha256(b).hexdigest()
def tile(name,x,y,n=4):
 im=Image.open(ROOT/'sources'/f'{name}.png').convert('RGBA');w,h=im.size
 return im.crop((round(x*w/n),round(y*h/n),round((x+1)*w/n),round((y+1)*h/n))).resize((256,256),Image.Resampling.LANCZOS)
def save(name,im,opaque=True):
 if opaque:im.putalpha(255)
 im.save(OUT/f'{name}.png',compress_level=9)
def pane(im):
 # Native pane models sample the central 2/16 of this vertical edge sprite.
 out=Image.new('RGBA',(256,256));edge=im.crop((2,0,10,256)).resize((32,256));out.paste(edge,(112,0));return out
def main():
 OUT.mkdir(parents=True,exist_ok=True)
 for family in ['wool','concrete','terracotta','glazed']:
  for i,c in enumerate(COLOURS):save(c+('_glazed_terracotta'if family=='glazed'else'_'+family),tile(family,i%4,i//4))
 clear=tile('clear',0,0,2)
 # Clear glass uses the game's binary cutout, stained glass uses native translucent alpha.
 clear.putalpha(clear.getchannel('A').point(lambda a:255 if a>=128 else 0))
 save('glass',clear,False);save('glass_pane_top',pane(clear),False)
 save('tinted_glass',tile('clear',1,0,2));save('terracotta',tile('clear',1,1,2))
 for i,c in enumerate(COLOURS):
  im=tile('glass',i%4,i//4);px=im.load()
  for y in range(256):
   for x in range(256):
    r,g,b,a=px[x,y]
    # Export an actual see-through stained-glass material, not an opaque atlas preview.
    px[x,y]=(r,g,b,255 if min(x,y,255-x,255-y)<6 else min(a,40))
  save(c+'_stained_glass',im,False);save(c+'_stained_glass_pane_top',pane(im),False)
 species=['oak','spruce','birch','jungle','acacia','dark_oak','mangrove','cherry','pale_oak','crimson','warped','bamboo']
 for i,s in enumerate(species):
  sheet='wood-'+chr(ord('a')+i//4);row=i%4
  stem=s+('_stem'if s in ['crimson','warped']else'_block'if s=='bamboo'else'_log')
  for col,name in enumerate([stem,stem+'_top','stripped_'+stem,'stripped_'+stem+'_top']):save(name,tile(sheet,col,row))
  save(s+'_planks',tile('planks',i%4,i//4))
 save('bamboo_mosaic',tile('planks',0,3))
 (OUT/'glass.png.mcmeta').write_text('{"texture":{"mipmap_strategy":"mean"}}\n')
 files={str(p.relative_to(ROOT/'overlay')).replace('\\','/'):{'sha256':sha(p.read_bytes()),'bytes':p.stat().st_size}for p in sorted(OUT.iterdir())}
 assert sum(n.endswith('.png')for n in files)==161
 receipt={'size':256,'textureCount':161,'inputs':{p.name:sha(p.read_bytes())for p in sorted((ROOT/'sources').glob('*.png'))},'entries':files,'families':{'glassAndPanes':35,'wool':16,'concrete':16,'terracotta':17,'glazedTerracotta':16,'wood':61}}
 (ROOT/'textures.json').write_text(json.dumps(receipt,indent=2)+'\n');print('Exported 161 native textures')
if __name__=='__main__':main()
