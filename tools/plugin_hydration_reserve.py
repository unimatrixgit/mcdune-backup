"""Package the shared thirst reserve and graft only profile SQL into five exact retained Core variants."""
import argparse,hashlib,json,os,subprocess,tempfile,zipfile
from pathlib import Path
PROFILE='com/example/dunerealms/HydrationProfiles.class'
DB='com/example/dunerealms/SharedDatabase.class'
PINS={
 'cd2093664ed413296ab336d667859aadd13aca5e07adc663fbe3504ac1f2b76f',
 '6f940b5f2ac049f0ba74060d72024aeba0194b4732b87433bd8c9628cce40d45',
 '5ea9c70e14f3089c1797e4f8e29b417b4af4b7dc586711f9b37740707045f410',
 'ef09c8b976a7d2ec523c91946b0bf04218d90d0f3457db08eece42558e9c670e',
 '6128e704b3a8ae3ea2256765f5e6929f8d899d668ced3a35c55b3ae52ea9d946',
}
def require(value,reason):
 if not value:raise ValueError(reason)
def sha(b):return hashlib.sha256(b).hexdigest()
def entries(path):
 with zipfile.ZipFile(path)as z:
  require(len(z.namelist())==len(set(z.namelist())),'Duplicate ZIP names')
  return{n:z.read(n)for n in z.namelist()if not n.endswith('/')}
def package(donor,out):
 data=entries(donor);require(PROFILE in data,'Hydration profile donor missing');require(not out.exists(),'Output exists')
 with zipfile.ZipFile(out,'w',compression=zipfile.ZIP_DEFLATED)as z:z.writestr(PROFILE,data[PROFILE])
def assemble(donor,baseline,out,classpath):
 before=sha(baseline.read_bytes());require(before in PINS,'Unrecognized retained Core preimage')
 require(not out.exists(),'Output exists');data=entries(donor);require(set(data)=={PROFILE},'Unexpected reserve capsule scope');old=entries(baseline)
 require({PROFILE,DB}<=old.keys(),'Native hydration profile is missing')
 with tempfile.TemporaryDirectory(prefix='dune-hydration-reserve-')as tmp:
  t=Path(tmp);(t/'before.class').write_bytes(old[DB]);helper=Path(__file__).with_name('HydrationReserveMerge.java')
  subprocess.run(['javac','-cp',classpath,'-d',str(t),str(helper)],check=True)
  subprocess.run(['java','-cp',str(t)+os.pathsep+classpath,'HydrationReserveMerge',str(t/'before.class'),str(t/'after.class')],check=True)
  expected=dict(old);expected[DB]=(t/'after.class').read_bytes();expected[PROFILE]=data[PROFILE]
  require(all(expected[n]!=old[n]for n in[DB,PROFILE]),'Reserve overlay did not change both intended classes')
  with zipfile.ZipFile(baseline)as a,zipfile.ZipFile(out,'w')as b:
   for info in a.infolist():b.writestr(info,expected[info.filename]if info.filename in[DB,PROFILE]else a.read(info.filename))
 require(entries(out)==expected,'Archive scope differs')
 proof={'before':before,'sha256':sha(out.read_bytes()),'changed':sorted([DB,PROFILE]),'added':[],'entries':{n:sha(b)for n,b in expected.items()}}
 out.with_suffix(out.suffix+'.proof.json').write_text(json.dumps(proof,indent=2))
def main():
 p=argparse.ArgumentParser();sub=p.add_subparsers(dest='operation',required=True)
 a=sub.add_parser('package');a.add_argument('donor',type=Path);a.add_argument('output',type=Path)
 a=sub.add_parser('assemble');a.add_argument('donor',type=Path);a.add_argument('baseline',type=Path);a.add_argument('output',type=Path);a.add_argument('--classpath',required=True)
 a=p.parse_args()
 if a.operation=='package':package(a.donor,a.output)
 else:assemble(a.donor,a.baseline,a.output,a.classpath)
if __name__=='__main__':main()
