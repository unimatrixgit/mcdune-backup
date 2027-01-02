"""Deterministic small hydration HUD sprites and additive Java/Bedrock packs.

Java uses its own font; it never replaces default font, food, air or health art.
Bedrock inserts an actionbar factory into the native Classic/Pocket HUD panels.
"""
import argparse,hashlib,json,struct,uuid,zlib,zipfile
from pathlib import Path

def encoded(value):return (json.dumps(value,ensure_ascii=False,indent=2)+'\n').encode()
def png(width,height,pixels):
 def chunk(kind,data):return struct.pack('>I',len(data))+kind+data+struct.pack('>I',zlib.crc32(kind+data)&0xffffffff)
 raw=b''.join(b'\0'+bytes(pixels[y*width*4:(y+1)*width*4])for y in range(height))
 return b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',width,height,8,6,0,0,0))+chunk(b'IDAT',zlib.compress(raw,9))+chunk(b'IEND',b'')

def assets():
 width,height=81,9*21;pixels=bytearray(width*height*4)
 outline=(71,69,46,255);empty=(24,45,43,255);water=(75,168,174,255);light=(154,218,210,255)
 shape=['...#...','..###..','.#####.','#######','#######','#######','.#####.','..###..']
 for step in range(21):
  def put(x,y,rgba):pixels[((step*9+y)*width+x)*4:((step*9+y)*width+x)*4+4]=bytes(rgba)
  # A muted gold baseline fixes the exact bitmap advance at 82px on Java.
  for x in range(width):put(x,8,(103,91,53,255))
  for icon in range(10):
   half=max(0,min(2,step-icon*2))
   for y,line in enumerate(shape):
    for x,c in enumerate(line):
     if c!='#':continue
     edge=y==0 or x==0 or x==6 or (y>0 and shape[y-1][x]!='#') or (y<7 and shape[y+1][x]!='#') or (x>0 and line[x-1]!='#') or (x<6 and line[x+1]!='#')
     color=outline if edge else (water if half==2 or half==1 and y>=4 else empty)
     if not edge and half==2 and x==2 and y in [2,3]:color=light
     put(1+icon*8+x,y,color)
 sprite=png(width,height,pixels)
 providers=[{'type':'space','advances':{'\ue7f0':10,'\ue7f1':-92,'\ue7f2':0}}]
 for base,ascent in [(0xE800,-16),(0xE820,-6)]:
  providers.append({'type':'bitmap','file':'dunerealms:gui/hydration.png','height':9,'ascent':ascent,'chars':[chr(base+n)for n in range(21)]})
 java={'assets/dunerealms/font/hydration.json':encoded({'providers':providers}),'assets/dunerealms/textures/gui/hydration.png':sprite}
 ui={'namespace':'hud','hud_actionbar_text':{'$dr_text':"(($actionbar_text - '§r') - '§f')",'visible':"(($dr_text - 'DRHYD:') = $dr_text)"}}
 controls=[]
 for air in [False,True]:
  for step in range(21):
   token='DRHYD:'+str(step)+(':air'if air else'')
   controls.append({'water_'+str(step)+('_air'if air else''):{'type':'image','texture':'textures/ui/dunerealms_hydration','size':[81,9],'uv':[0,step*9],'uv_size':[81,9],'layer':32,'offset':[0,-10 if air else 0],'$dr_text':"(($actionbar_text - '§r') - '§f')",'visible':"($dr_text = '"+token+"')"}})
 ui['dunerealms_hydration']={'type':'panel','size':[81,9],'controls':controls,'alpha':'@hud.anim_actionbar_text_alpha_out'}
 import copy
 ui['dunerealms_hydration_pocket_display']=copy.deepcopy(ui['dunerealms_hydration'])
 for control in ui['dunerealms_hydration_pocket_display']['controls']:
  next(iter(control.values()))['offset']=[0,0]
 for kind,parent,offset,anchor in [('classic','centered_gui_elements_at_bottom_middle',[99,-50],'bottom_left'),('classic_touch','centered_gui_elements_at_bottom_middle_touch',[119,-50],'bottom_left'),('pocket','not_centered_gui_elements',[-83,2],'top_right')]:
  name='dunerealms_hydration_'+kind
  template='dunerealms_hydration_pocket_display'if kind=='pocket'else'dunerealms_hydration'
  ui[name]={'type':'panel','size':[81,9],'anchor_from':anchor,'anchor_to':'top_left','offset':offset,'factory':{'name':'hud_actionbar_text_factory','control_ids':{'hud_actionbar_text':'hud_actionbar_text@hud.'+template}}}
  ui[parent]={'modifications':[{'array_name':'controls','operation':'insert_front','value':[{name+'@hud.'+name:{}}]}]}
 # Pocket hunger starts at the top edge: reserve one row above it for hydration.
 ui['not_centered_gui_elements/hunger_rend']={'offset':[-2,12]}
 ui['not_centered_gui_elements/bubbles_rend_0']={'offset':[-1,22]}
 ui['not_centered_gui_elements/bubbles_rend_1']={'offset':[-1,42]}
 bedrock={'ui/hud_screen.json':encoded(ui),'textures/ui/dunerealms_hydration.png':sprite}
 packid=str(uuid.uuid5(uuid.NAMESPACE_URL,'https://www.dunerealms.com/packs/hydration-hud/v1'))
 module=str(uuid.uuid5(uuid.NAMESPACE_URL,'https://www.dunerealms.com/packs/hydration-hud/v1/resources'))
 bedrock['manifest.json']=encoded({'format_version':2,'header':{'name':'DuneRealms Hydration HUD','description':'Dune water droplets above hunger. Classic and Pocket layouts.','uuid':packid,'version':[1,0,0],'min_engine_version':[1,21,0]},'modules':[{'type':'resources','uuid':module,'version':[1,0,0]}]})
 return java,bedrock

def archive(entries):
 import io
 stream=io.BytesIO()
 with zipfile.ZipFile(stream,'w',compression=zipfile.ZIP_DEFLATED,compresslevel=9)as z:
  for name,data in sorted(entries.items()):
   info=zipfile.ZipInfo(name,(2026,1,1,0,0,0));info.compress_type=zipfile.ZIP_DEFLATED;info.create_system=3;info.external_attr=0o100644<<16;z.writestr(info,data)
 return stream.getvalue()

def build(output,baseline=None,expected_sha=None):
 output=Path(output);output.mkdir(parents=True,exist_ok=True);java,bedrock=assets();proof={}
 if baseline:
  raw=Path(baseline).read_bytes()
  if hashlib.sha256(raw).hexdigest()!=expected_sha:raise ValueError('Unverified Java baseline')
  with zipfile.ZipFile(baseline)as z:
   if len(z.namelist())!=len(set(z.namelist())):raise ValueError('Duplicate baseline entries')
   old={i.filename:z.read(i)for i in z.infolist()if not i.is_dir()}
  if set(old)&set(java):raise ValueError('HUD already present')
  result=archive(old|java);(output/'network-with-hydration.zip').write_bytes(result)
  with zipfile.ZipFile(output/'network-with-hydration.zip')as z:assert all(z.read(n)==b for n,b in old.items())
  proof['java']={'sha256':hashlib.sha256(result).hexdigest(),'sha1':hashlib.sha1(result).hexdigest(),'added':sorted(java),'retainedEntries':len(old)}
 for name,data in java.items():
  p=output/'java'/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_bytes(data)
 pack=archive(bedrock);(output/'DuneRealms-Hydration-HUD-v1.mcpack').write_bytes(pack)
 proof['bedrock']={'sha256':hashlib.sha256(pack).hexdigest(),'entries':{n:hashlib.sha256(b).hexdigest()for n,b in bedrock.items()}}
 (output/'hydration-hud-proof.json').write_bytes(encoded(proof));return proof

if __name__=='__main__':
 p=argparse.ArgumentParser(description=__doc__);p.add_argument('output',type=Path);p.add_argument('--baseline',type=Path);p.add_argument('--baseline-sha');a=p.parse_args();print(json.dumps(build(a.output,a.baseline,a.baseline_sha)))
