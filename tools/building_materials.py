"""Build the immutable vanilla texture layer and graft its Lobby-only delivery hook."""
import argparse,hashlib,json,os,struct,subprocess,tempfile,zipfile
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
ART=ROOT/'network/resource-pack/dune-building-materials'
MAIN='com/dunerealms/gui/DuneGUI.class'
LAYER='com/dunerealms/gui/LobbyMaterialLayer.class'
BASE='a0c963e39bae8a78cc18d3c6edde553b873efe79fa1984df5216841b42fa7268'
def sha(b):return hashlib.sha256(b).hexdigest()
def require(v,s):
 if not v:raise ValueError(s)
def entries(p):
 with zipfile.ZipFile(p)as z:
  require(len(z.namelist())==len(set(z.namelist())),'Duplicate ZIP names')
  return{n:z.read(n)for n in z.namelist()if not n.endswith('/')}
def write(path,data):
 require(not path.exists(),'Output already exists')
 with zipfile.ZipFile(path,'x',compression=zipfile.ZIP_DEFLATED,compresslevel=9)as z:
  for n,b in sorted(data.items()):
   i=zipfile.ZipInfo(n,(1980,1,1,0,0,0));i.compress_type=zipfile.ZIP_DEFLATED;i.external_attr=0o100644<<16;z.writestr(i,b,compresslevel=9)
 require(entries(path)==data,'Archive content differs')
def build(out):
 m=json.loads((ART/'textures.json').read_text());data={str(p.relative_to(ART/'overlay')).replace('\\','/'):p.read_bytes()for p in(ART/'overlay').rglob('*')if p.is_file()}
 require(set(data)==set(m['entries'])and m['textureCount']==161,'Unexpected material scope')
 for n,b in data.items():
  require(sha(b)==m['entries'][n]['sha256'],'Texture differs '+n)
  if n.endswith('.png'):require(b[:8]==b'\x89PNG\r\n\x1a\n'and struct.unpack('>II',b[16:24])==(256,256)and b[24:26]==bytes([8,6]),'Invalid native PNG '+n)
 data['pack.mcmeta']=json.dumps({'pack':{'description':'DuneRealms | Realistic desert building materials','min_format':88,'max_format':97}},separators=(',',':')).encode()
 write(out,data);print(json.dumps({'textureCount':161,'entries':len(data),'sha256':sha(out.read_bytes()),'sha1':hashlib.sha1(out.read_bytes()).hexdigest()}))
def package(donor,out):
 data=entries(donor);require(LAYER in data and not any(n.startswith(LAYER[:-6]+'$')for n in data),'Unexpected layer class family');write(out,{LAYER:data[LAYER]})
def assemble(donor,baseline,out,classpath):
 before=sha(baseline.read_bytes());require(before==BASE,'Unknown Lobby GUI preimage');old=entries(baseline);d=entries(donor);require(set(d)=={LAYER}and LAYER not in old,'Unexpected layer scope')
 with tempfile.TemporaryDirectory(prefix='dune-building-layer-')as tmp:
  t=Path(tmp);(t/'before.class').write_bytes(old[MAIN]);helper=Path(__file__).with_name('BuildingLayerMerge.java')
  subprocess.run(['javac','-cp',classpath,'-d',str(t),str(helper)],check=True)
  subprocess.run(['java','-cp',str(t)+os.pathsep+classpath,'BuildingLayerMerge',str(t/'before.class'),str(t/'after.class')],check=True)
  expected=old|d;expected[MAIN]=(t/'after.class').read_bytes();write(out,expected)
 proof={'before':before,'sha256':sha(out.read_bytes()),'changed':[MAIN],'added':[LAYER],'entries':{n:sha(b)for n,b in expected.items()}}
 out.with_suffix('.jar.proof.json').write_text(json.dumps(proof,indent=2))
def main():
 p=argparse.ArgumentParser();s=p.add_subparsers(dest='operation',required=True)
 a=s.add_parser('build');a.add_argument('output',type=Path)
 a=s.add_parser('package');a.add_argument('donor',type=Path);a.add_argument('output',type=Path)
 a=s.add_parser('assemble');a.add_argument('donor',type=Path);a.add_argument('baseline',type=Path);a.add_argument('output',type=Path);a.add_argument('--classpath',required=True)
 a=p.parse_args()
 if a.operation=='build':build(a.output)
 elif a.operation=='package':package(a.donor,a.output)
 else:assemble(a.donor,a.baseline,a.output,a.classpath)
if __name__=='__main__':main()
