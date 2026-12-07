"""Exact Kaitain-only retained portal/dry-generator/lifecycle repair."""
import argparse,hashlib,json,os,subprocess,tempfile,zipfile
from pathlib import Path
J='com/dunerealms/jarvis/';T='com/example/duneterrain/';C='com/example/dunerealms/'
PINS={'jarvis':'45f4064ffe29f08a0e77689cee5506db0b923ac063ac895d2b6857cfa5a1a867','terrain':'61285269736432a0fb6337eed9544936b562b1757ca96b595e924260df26e894','core':'f0e45d9b2637e41ac35d2392c43c031da7bd47dc0ed214d566d509c043e138c0'}
SCOPE={'jarvis':{J+'NetherAccess.class'},'terrain':{T+'SalusaTerrain.class',T+'SalusaTerrain$DryTerrain.class'},'core':{C+'WormEcology.class',C+'WormMakerModels.class'}}
def sha(b):return hashlib.sha256(b).hexdigest()
def read(p):
 with zipfile.ZipFile(p)as z:
  assert len(z.namelist())==len(set(z.namelist()))
  return {n:z.read(n)for n in z.namelist()if not n.endswith('/')}
def write(p,d):
 assert not p.exists()
 with zipfile.ZipFile(p,'x',zipfile.ZIP_DEFLATED)as z:
  for n,b in sorted(d.items()):
   i=zipfile.ZipInfo(n,(1980,1,1,0,0,0));i.compress_type=zipfile.ZIP_DEFLATED;i.external_attr=0o100644<<16;z.writestr(i,b,compresslevel=9)
 assert read(p)==d
def main():
 p=argparse.ArgumentParser();p.add_argument('op',choices=['package','assemble']);p.add_argument('kind',choices=list(PINS));p.add_argument('donor',type=Path);p.add_argument('output',type=Path);p.add_argument('--baseline',type=Path);p.add_argument('--classpath');a=p.parse_args();d=read(a.donor)
 if a.op=='package':write(a.output,{n:d[n]for n in SCOPE[a.kind]});return
 assert set(d)==SCOPE[a.kind];assert sha(a.baseline.read_bytes())==PINS[a.kind];old=read(a.baseline);result=dict(old)
 if a.kind=='core':
  with tempfile.TemporaryDirectory()as w:
   w=Path(w);subprocess.run(['javac','-cp',a.classpath,'-d',str(w),str(Path(__file__).with_name('SalusaPortalDryMerge.java'))],check=True)
   for simple,mode in [('WormEcology','ecology'),('WormMakerModels','models')]:
    n=C+'SalusaV2'+simple+'.class';(w/'old').write_bytes(old[n]);(w/'donor').write_bytes(d[C+simple+'.class']);subprocess.run(['java','-cp',str(w)+os.pathsep+a.classpath,'SalusaPortalDryMerge',mode,str(w/'old'),str(w/'donor'),str(w/'out')],check=True);result[n]=(w/'out').read_bytes()
 else: result.update(d)
 added=sorted(set(result)-set(old));changed=sorted(n for n in old if result[n]!=old[n]);assert len(changed)==(2 if a.kind=='core'else 1);assert len(added)==(1 if a.kind=='terrain'else 0)
 write(a.output,result);a.output.with_suffix('.jar.proof.json').write_text(json.dumps({'before':sha(a.baseline.read_bytes()),'sha256':sha(a.output.read_bytes()),'added':added,'changed':changed,'entries':{n:sha(b)for n,b in result.items()}},indent=2))
if __name__=='__main__':main()
