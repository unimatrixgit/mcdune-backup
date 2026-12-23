"""Dependency-free verification of the vanilla material layer, including actual PNG alpha/UVs."""
import binascii
import copy
from functools import lru_cache
import hashlib
import json
from pathlib import Path
import re
import struct
import zlib

ROOT=Path(__file__).resolve().parents[1]
ART=ROOT/'network/resource-pack/vanilla-art'
PREFIX='assets/minecraft/textures/'
DIRECTORIES=('block/','item/','entity/chest/','entity/banner/','entity/shield/',
 'entity/conduit/','entity/decorated_pot/','entity/bell/','entity/enchantment/')
TRIMS={PREFIX+'trims/items/'+kind+'_trim.png' for kind in ('helmet','chestplate','leggings','boots')}
SHULKER=tuple('entity/shulker/shulker'+suffix+'.png' for suffix in ('','_white','_orange','_magenta','_light_blue','_yellow','_lime','_pink','_gray','_light_gray','_cyan','_purple','_blue','_brown','_green','_red','_black'))
SINGLE=SHULKER+('entity/trident/trident.png',)
PROTECTED={PREFIX+'block/'+n+'.png' for n in ('dried_kelp_bottom','dried_kelp_side','dried_kelp_top','suspicious_sand_0','suspicious_sand_1','suspicious_sand_2','suspicious_sand_3')}

def selected(key):return key.startswith(PREFIX) and key.endswith('.png') and (key[len(PREFIX):].startswith(DIRECTORIES) or key[len(PREFIX):] in SINGLE)
def authored(key):
 return key.startswith(PREFIX+'item/') and Path(key).stem in {'iron_ingot','gold_ingot','copper_ingot','netherite_ingot','raw_iron','raw_gold','raw_copper'}

@lru_cache(maxsize=8192)
def decode_png(data):
 if not data.startswith(b'\x89PNG\r\n\x1a\n'):raise ValueError('Invalid PNG signature')
 pos=8;header=None;palette=None;transparency=b'';compressed=bytearray();ended=False
 while pos<len(data):
  if pos+12>len(data):raise ValueError('Truncated PNG chunk')
  size=struct.unpack('>I',data[pos:pos+4])[0];kind=data[pos+4:pos+8];payload=data[pos+8:pos+8+size];end=pos+12+size
  if end>len(data) or binascii.crc32(kind+payload)&0xffffffff!=struct.unpack('>I',data[pos+8+size:end])[0]:raise ValueError('PNG chunk CRC differs')
  if kind==b'IHDR':
   if header is not None or pos!=8 or size!=13:raise ValueError('Invalid PNG header')
   header=struct.unpack('>IIBBBBB',payload)
  elif kind==b'PLTE':palette=[payload[i:i+3] for i in range(0,len(payload),3)]
  elif kind==b'tRNS':transparency=payload
  elif kind==b'IDAT':compressed.extend(payload)
  elif kind==b'IEND':ended=True;pos=end;break
  pos=end
 if not ended or pos!=len(data) or header is None:raise ValueError('Incomplete PNG')
 w,h,depth,mode,compression,filtering,interlace=header
 channels={0:1,2:3,3:1,4:2,6:4}.get(mode)
 if not channels or not w or not h or w*h>16_777_216 or compression or filtering or interlace or depth not in (1,2,4,8):raise ValueError('Unsupported PNG layout')
 if mode not in (0,3) and depth!=8:raise ValueError('Unsupported PNG sample depth')
 stride=(w*channels*depth+7)//8;bpp=max(1,(channels*depth+7)//8)
 inflater=zlib.decompressobj();raw=inflater.decompress(bytes(compressed),(stride+1)*h+1)
 if not inflater.eof or len(raw)!=(stride+1)*h:raise ValueError('PNG scanline size differs')
 result=bytearray();previous=bytearray(stride);p=0
 for y in range(h):
  f=raw[p];p+=1;row=bytearray(raw[p:p+stride]);p+=stride
  if f>4:raise ValueError('Invalid PNG filter')
  if f:
   for i in range(stride):
    a=row[i-bpp] if i>=bpp else 0;b=previous[i];c=previous[i-bpp] if i>=bpp else 0
    if f==1:predict=a
    elif f==2:predict=b
    elif f==3:predict=(a+b)//2
    else:
     q=a+b-c;da,db,dc=abs(q-a),abs(q-b),abs(q-c);predict=a if da<=db and da<=dc else b if db<=dc else c
    row[i]=(row[i]+predict)&255
  previous=row
  if mode==6:result.extend(row);continue
  for x in range(w):
   if mode==2:
    rgb=bytes(row[x*3:x*3+3]);alpha=0 if transparency and tuple(rgb)==struct.unpack('>HHH',transparency) else 255;result.extend(rgb+bytes((alpha,)))
   elif mode==4:
    gray,alpha=row[x*2:x*2+2];result.extend((gray,gray,gray,alpha))
   else:
    bit=x*depth;sample=(row[bit//8]>>(8-depth-bit%8))&((1<<depth)-1)
    if mode==3:
     if palette is None or sample>=len(palette):raise ValueError('Invalid PNG palette index')
     result.extend(palette[sample]+bytes((transparency[sample] if sample<len(transparency) else 255,)))
    else:
     gray=sample*255//((1<<depth)-1);alpha=0 if transparency and sample==struct.unpack('>H',transparency)[0] else 255;result.extend((gray,gray,gray,alpha))
 return w,h,bytes(result)

def upsample_alpha(source,w,h,scale):
 alpha=source[3::4];out=bytearray()
 for y in range(h):
  row=bytearray()
  for x in range(w):row.extend(bytes((alpha[y*w+x],))*scale)
  for _ in range(scale):out.extend(row)
 return bytes(out)

def compatibility_inputs(art=ART):
 meta=json.loads((art/'compatibility.json').read_text(encoding='utf-8'))
 root_only=[PREFIX+'item/filled_map_markings.png',PREFIX+'item/light.png']
 if meta['version']!='26.2' or meta['client']['sha1']!='2dc72797acbc1b63fc16a11c4ac393605f453754' or meta['rootOnly']!=root_only or meta['overlays']!=[] or set(meta['inputs'])!=set(root_only):raise ValueError('Compatibility source contract differs')
 inputs={p.relative_to(art/'compatibility-inputs').as_posix():p.read_bytes() for p in (art/'compatibility-inputs').rglob('*') if p.is_file()}
 if set(inputs)!=set(meta['inputs']) or any(hashlib.sha256(v).hexdigest()!=meta['inputs'][k] for k,v in inputs.items()):raise ValueError('Compatibility source bytes differ')
 return inputs,meta

def load(vanilla,art=ART):
 manifest=json.loads((art/'material-manifest.json').read_text(encoding='utf-8'));scale=manifest['scale']
 if manifest['sourceClientSha1']!='e877b6a07acd633fb3bb475002175cec036e7b87' or scale!=2:raise ValueError('Artwork source/scale differs')
 compat,compat_meta=compatibility_inputs(art)
 if manifest.get('compatibilityClientSha1')!=compat_meta['client']['sha1']:raise ValueError('Compatibility client pin differs')
 source=dict(vanilla)
 for key in compat_meta['rootOnly']:
  if key in source:raise ValueError('Legacy asset unexpectedly replaces current client')
  source[key]=compat[key]
 entries=manifest['entries'];indexed={e['path']:e for e in entries}
 expected={k for k in source if selected(k)}
 if len(indexed)!=len(entries) or set(indexed)!=expected:raise ValueError('Incomplete/duplicate vanilla artwork coverage')
 files={p.relative_to(art/'overlay').as_posix():p.read_bytes() for p in sorted((art/'overlay').rglob('*')) if p.is_file()}
 if set(files)&PROTECTED:raise ValueError('Protected spice artwork overwritten')
 allowed=set();families={};authored_count=0;animated_count=0
 for key in sorted(expected):
  entry=indexed[key]
  if key in PROTECTED:
   if entry['status']!='preserved-central-spice-art' or key in files:raise ValueError('Protected spice artwork overwritten')
   continue
  allowed.add(key)
  if key not in files or hashlib.sha256(files[key]).hexdigest()!=entry['sha256']:raise ValueError('Artwork bytes differ: '+key)
  sw,sh,original=decode_png(source[key]);w,h,pixels=decode_png(files[key]);families[entry['family']]=families.get(entry['family'],0)+1
  if (w,h)!=(entry['width'],entry['height']):raise ValueError('Artwork dimensions differ')
  if entry['family']=='future-metal-item':
   valid=authored(key)
   if not valid or (w,h)!=(64,64) or not any(pixels[3::4]) or all(pixels[3::4]):raise ValueError('Invalid authored item silhouette')
   authored_count+=1
  else:
   if (w,h)!=(sw*scale,sh*scale) or pixels[3::4]!=upsample_alpha(original,sw,sh,scale):raise ValueError('UV/transparent/animated alpha changed: '+key)
  if key+'.mcmeta' in source:
   mk=key+'.mcmeta';allowed.add(mk);want=copy.deepcopy(json.loads(source[mk]));anim=want.get('animation',{})
   for dim in ('width','height'):
    if dim in anim:anim[dim]*=scale
   if mk not in files or json.loads(files[mk])!=want or hashlib.sha256(files[mk]).hexdigest()!=entry['metadataSha256']:raise ValueError('Animation or texture metadata differs: '+key)
   animated_count+=int('animation' in want)
 if set(files)!=allowed or sum(families.values())!=manifest['generated'] or families!=manifest['families']:raise ValueError('Unexpected/incomplete artwork files or family totals')
 if set(files)&TRIMS:raise ValueError('Native trim templates must remain original for familiar armour silhouettes')
 return files,{'textures':sum(families.values()),'protectedSpiceTextures':len(PROTECTED),'authoredItemTextures':authored_count,'preservedNativeTrimTemplates':len(TRIMS),'animationSheets':animated_count,'sourceClientSha1':manifest['sourceClientSha1'],'compatibilityClientSha1':compat_meta['client']['sha1'],'compatibilityItemPaths':len(compat_meta['rootOnly']),'playerAndMobHeadSkins':'preserved'}
