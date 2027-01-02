from pathlib import Path
from PIL import Image,ImageDraw
import json
root=Path(__file__).resolve().parents[1]/'network/resource-pack'
a=root/'regional-foods/overlay/assets/dunerealms'
def write(p,v):
 p.parent.mkdir(parents=True,exist_ok=True)
 if isinstance(v,Image.Image):v.save(p)
 else:p.write_text(json.dumps(v,indent=2)+'\n',encoding='utf8')
for charged in [False,True]:
 name='frequency_brush'+('_charged' if charged else '')
 im=Image.new('RGBA',(32,32))
 d=ImageDraw.Draw(im)
 d.line((4,28,18,14),'#241d26',6)
 d.line((4,28,18,14),'#994a28',4)
 d.line((4,27,17,14),'#e6a761',1)
 for i,c in enumerate(['#f23850','#ffca30','#32cad7'] if charged else ['#c78471','#fff0c9','#839fb3']):
  x,y=11+i*4,11+i*4
  d.polygon([(x,y),(x+9,y-9),(x+13,y-5),(x+4,y+4)],fill=c,outline='#37253c')
  d.line((x+3,y-1,x+9,y-7),'#fff2cd')
 for i,c in enumerate(['#222537','#879098','#faffff','#475366','#273341']):
  d.line((9+i,14-i,18+i,23-i),c,2)
 write(a/f'textures/item/{name}.png',im)
 write(a/f'models/item/{name}.json',{'parent':'minecraft:item/handheld','textures':{'layer0':'dunerealms:item/'+name}})
 write(a/f'items/{name}.json',{'model':{'type':'minecraft:model','model':'dunerealms:item/'+name}})
# New original pixel sprites with a common brushed metal chassis.
def face(k,side):
 im=Image.new('RGB',(32,32),'#222933')
 d=ImageDraw.Draw(im)
 def rect(x,y,u,v,c):d.rectangle((x,y,u,v),fill='#'+c)
 def panel(x,y,u,v):
  rect(x,y,u,v,'eef1ee');rect(x+1,y+1,u,v,'68747a');rect(x+1,y+1,u-1,v-1,'bac3c4')
 panel(1,1,30,30)
 for x in [3,27]:
  for y in [3,27]:
   rect(x,y,x+1,y+1,'394653');rect(x,y,x,y,'758089')
 dark='1b222d';steel='778691';light='eef0df';gold='f5ae45';cyan='45dcec'
 if k=='solar_panel' and side=='top':
  for x in range(3,30,7):
   for y in range(3,30,7):
    rect(x,y,x+5,y+5,'223461');rect(x,y,x+5,y,'5579aa')
 elif side!='front':
  panel(5,5,26,26)
  if side=='top':
   for i in range(8,24,3):rect(i,9,i+1,22,'424c55')
  else:
   for i in range(16,24,3):rect(9,i,22,i+1,'465460')
   rect(8,8,14,10,'dce1de')
 else:
  rect(4,6,27,25,'687780');rect(5,7,26,24,dark)
  if k=='flour_mill':
   for x in [10,21]:
    for j in range(4):rect(x-6+j,12-j,x+6-j,20+j,steel)
    rect(x-3,13,x+3,19,dark);rect(x-1,15,x+1,17,light)
    for y in [10,21]:rect(x-1,y,x+1,y+1,gold)
  elif 'electric_' in k or k=='industrial_incinerator':
   glow='ff8b23' if '_lit' in k else '573631'
   rect(7,12,24,21,glow)
   if 'blast' in k:
    for x in range(8,25,4):rect(x,10,x+1,22,steel)
   elif 'smoker' in k:
    for y in range(11,23,4):rect(7,y,24,y+1,steel)
   elif 'incinerator' in k:
    for x in range(6,24,4):rect(x,8,x+1,11,gold);rect(x,20,x+1,23,gold)
   else:rect(6,9,25,11,steel);rect(6,19,25,22,steel)
  elif k in ('battery_box','batbox','power_transformer'):
   if k=='power_transformer':
    for y in range(9,24,3):rect(9,y,22,y+1,'e38342')
   else:
    for x in range(8,24,6):
     rect(x,10,x+3,21,steel);rect(x,13,x+3,20,cyan if k=='battery_box' else gold)
  else:
   colors={'fluid_pump':'32b6f4','lava_harvester':'fc6529','ice_maker':'acffff','fermenter':'79d695','dehumidifier':'7589ea','fusion_reactor':'9ce660','cold_fusion_reactor':'bb9bff','windtrap':'96ced3','chopblock':'db9154','quarry':'ffb236','dough_maker':'e3ce9f'}
   c=colors[k]
   if k in ('chopblock','quarry'):
    for y in range(9,22,3):rect(7+(y-9)//2,y,24-(y-9)//2,y+1,c)
    if k=='chopblock':rect(15,9,16,22,light)
   elif 'reactor' in k:
    d.ellipse((9,9,22,22),outline='#'+c,width=3);rect(14,14,17,17,light)
   elif k=='ice_maker':rect(10,10,21,21,c);rect(11,11,19,12,light)
   elif k=='windtrap':
    for y in range(10,23,4):rect(8,y,23,y+1,c)
   else:
    for y in range(9,19):rect(15-(y-9)//2,y,16+(y-9)//2,y,c)
    rect(12,19,19,20,c);rect(14,21,17,21,c)
    if k=='dehumidifier':rect(6,9,8,22,steel)
    if k=='fermenter':rect(22,9,24,22,steel)
  rect(7,27,10,28,'399565');rect(12,27,15,28,'ca5433')
 return im
for k in 'flour_mill electric_furnace electric_furnace_lit electric_blast_furnace electric_blast_furnace_lit electric_smoker electric_smoker_lit industrial_incinerator battery_box batbox power_transformer fluid_pump lava_harvester ice_maker fermenter dehumidifier fusion_reactor cold_fusion_reactor windtrap chopblock quarry dough_maker solar_panel'.split():
 for side in ['front','side','back','bottom','top']:
  if k=='solar_panel' and side=='front':continue
  for path in (root/'machine-redesign/overlay/assets/dunerealms/textures/block').glob('*/'+k+'_'+side+'.png'):
   write(path,face(k,side))
