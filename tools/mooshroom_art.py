"""Generate original tileable Mooshroom textures, models and builder entries."""
from pathlib import Path
import random,json,math
from PIL import Image,ImageDraw
root=Path(__file__).resolve().parents[1]
a=root/'network/resource-pack/regional-foods/overlay/assets/dunerealms'
def save(file,content):
 p=a/file
 p.parent.mkdir(parents=True,exist_ok=True)
 if isinstance(content,Image.Image):content.save(p)
 else:p.write_text(json.dumps(content,indent=2)+'\n',encoding='utf8')
tiles={}
def texture(name,base):
 rng=random.Random(name)
 im=Image.new('RGBA',(32,32))
 for y in range(32):
  for x in range(32):
   v=rng.randint(-6,6)
   if name=='planks':
    u=(x+13*(y//8))%32
    v+=[-13,5,-4,12][y//8]+int(6*math.sin(3*y+math.sin(x*.393)))
    if y%8==0 or u==0:v-=38
    elif y%8==1 or u==1:v+=17
    if ((u-12)/3)**2+((y%8-4)/1.4)**2<1:v-=25
   elif name=='rings':
    r=math.hypot(x-15,y-16)+.6*math.sin(x+y*.4)
    v+=-33 if r%4<1 else int(12*math.sin(r*1.6))
    if min(x,y,31-x,31-y)<2:v-=56
   elif name=='leaves':
    v+=rng.randint(-18,18)+int(12*math.sin(x*1.1+y*.8))
    if rng.random()<.12:continue
   else:
    v+=int(14*math.cos(1.57*x+math.sin(.196*y)))+(-11 if x%7==2 else 0)
   im.putpixel((x,y),tuple(max(0,min(255,i+v)) for i in base)+(255,))
 d=ImageDraw.Draw(im)
 if name in ['leaves','log']:
  for x,y in [(3,4),(22,18),(9,24),(17,9),(28,2),(4,16),(26,27)][:7 if name=='leaves' else 3]:
   w=3 if name=='leaves' else 1
   d.rectangle((x,y,x+w,y+2),'#c3a78f');d.rectangle((x,y,x+w-1,y+1),'#fff1c8')
 tiles[name]=im
 save('textures/block/mooshroom/'+name+'.png',im)
for k,c in dict(planks=(83,54,102),log=(48,29,60),rings=(162,117,185),stripped=(99,57,116),leaves=(166,26,48)).items():texture(k,c)
sap=Image.new('RGBA',(32,32))
d=ImageDraw.Draw(sap)
d.rectangle((13,13,18,31),'#46284e');d.rectangle((16,17,17,31),'#9760a0')
for x,y,s in [(4,14,10),(17,19,10),(8,3,16)]:
 d.rectangle((x,y+3,x+s,y+7),'#96142a');d.rectangle((x+3,y,x+s-3,y+5),'#d83048')
 d.rectangle((x+3,y+2,x+5,y+4),'#fff2ce');d.rectangle((x,y+8,x+s,y+9),'#dac39a')
tiles['sapling']=sap
save('textures/block/mooshroom/sapling.png',sap)
wood='log wood stripped_log stripped_wood planks stairs slab fence fence_gate door trapdoor sign hanging_sign pressure_plate button boat chest_boat sapling leaves'.split()
def model(k,boxes):
 elements=[]
 for f,t,tile in boxes:
  faces={side:{'texture':'#'+('rings' if side in ['up','down'] and k in ('log','stripped_log') else tile)} for side in ['up','down','north','south','east','west']}
  elements.append({'from':f,'to':t,'faces':faces})
 save('models/item/mooshroom/'+k+'.json',{'parent':'minecraft:block/block','textures':{n:'dunerealms:block/mooshroom/'+n for n in tiles}|{'particle':'dunerealms:block/mooshroom/'+boxes[0][2]},'elements':elements})
def box(x,y,z,X,Y,Z,t='planks'):return ([x,y,z],[X,Y,Z],t)
for k in wood:
 tile='stripped' if k.startswith('stripped') else 'log' if k in ('log','wood') else k if k in tiles else 'planks'
 b=[box(0,0,0,16,16,16,tile)]
 if k=='stairs':b=[box(0,0,0,16,8,16),box(0,8,8,16,16,16)]
 if k=='slab':b=[box(0,0,0,16,8,16)]
 if k=='trapdoor':b=[box(0,0,0,16,3,16),box(6,3,1,10,3.2,2,'rings')]
 if k=='door':b=[box(2,0,7,14,16,9),box(2,13,6,14,16,10,'leaves'),box(10,6,6,12,8,7,'rings')]
 if k=='button':b=[box(5,0,6,11,2,10)]
 if k=='pressure_plate':b=[box(1,0,1,15,1,15)]
 if k in ('fence','fence_gate'):b=[box(x,0,6,x+3,16,10) for x in [0,13]]+[box(3,y,7,13,y+3,9) for y in [4,10]]
 if k in ('sign','hanging_sign'):b=[box(0,6,7,16,15,9),box(7,0,7,9,6,9)] if k=='sign' else [box(0,2,7,16,11,9)]+[box(x,11,7,x+1,16,8,'rings') for x in (2,13)]
 if 'boat' in k:
  b=[box(0,0,2,16,2,14),box(0,2,2,16,5,4),box(0,2,12,16,5,14),box(0,2,4,2,5,12),box(14,2,4,16,5,12)]
  if k=='chest_boat':b.append(box(3,2,5,9,9,11,'log'))
 if k=='sapling':save('models/item/mooshroom/sapling.json',{'parent':'minecraft:item/generated','textures':{'layer0':'dunerealms:block/mooshroom/sapling'}})
 else:model(k,b)
 save('items/mooshroom/'+k+'.json',{'model':{'type':'minecraft:model','model':'dunerealms:item/mooshroom/'+k}})
palette=root/'DunePalette/src/main/resources/palette.tsv'
rows=[r for r in palette.read_text(encoding='utf8').splitlines() if '\tmooshroom/' not in r]
for k in wood:rows.append('Blocks\tMooshroom '+k.replace('_',' ').title()+'\tmooshroom/'+k+'\tdisplay')
palette.write_text('\n'.join(sorted(rows))+'\n',encoding='utf8')
