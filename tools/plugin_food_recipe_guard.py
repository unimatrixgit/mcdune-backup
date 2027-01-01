"""Package and graft only food fallback protection into four exact retained Jarvis variants."""
import argparse,hashlib,json,os,struct,subprocess,tempfile,zipfile
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
MAIN='com/dunerealms/jarvis/RegionalCooking.class'
LAYER='com/dunerealms/jarvis/FoodRecipeGuard.class'
BASE={'25e1c46f0905e4253594fa448f8072b2539565f616a5bcb4e6476dbe791a5d90','4676112c18b0e95f744d078aba1b459149efb1276e976bd519bc20f4ea33396a','7822e6aadf0f9c06d71ceb8e352a38f52d4d08aa71cfcf6bb5a54faaf4877988','c610de2f501ff3cbd9e28ed4aa92a26daad930ded07947bfb4e2fc06339032ce'}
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
def package(donor,out):
 data=entries(donor);require(LAYER in data and not any(n.startswith(LAYER[:-6]+'$')for n in data),'Unexpected layer class family');write(out,{LAYER:data[LAYER]})
def assemble(donor,baseline,out,classpath):
 before=sha(baseline.read_bytes());require(before in BASE,'Unknown retained Jarvis preimage');old=entries(baseline);d=entries(donor);require(set(d)=={LAYER}and LAYER not in old,'Unexpected layer scope')
 with tempfile.TemporaryDirectory(prefix='dune-food-recipe-guard-')as tmp:
  t=Path(tmp);(t/'before.class').write_bytes(old[MAIN]);helper=Path(__file__).with_name('FoodRecipeGuardMerge.java')
  subprocess.run(['javac','-cp',classpath,'-d',str(t),str(helper)],check=True)
  subprocess.run(['java','-cp',str(t)+os.pathsep+classpath,'FoodRecipeGuardMerge',str(t/'before.class'),str(t/'after.class')],check=True)
  expected=old|d;expected[MAIN]=(t/'after.class').read_bytes();write(out,expected)
 proof={'before':before,'sha256':sha(out.read_bytes()),'changed':[MAIN],'added':[LAYER],'entries':{n:sha(b)for n,b in expected.items()}}
 out.with_suffix('.jar.proof.json').write_text(json.dumps(proof,indent=2))
def main():
 p=argparse.ArgumentParser();s=p.add_subparsers(dest='operation',required=True)
 a=s.add_parser('package');a.add_argument('donor',type=Path);a.add_argument('output',type=Path)
 a=s.add_parser('assemble');a.add_argument('donor',type=Path);a.add_argument('baseline',type=Path);a.add_argument('output',type=Path);a.add_argument('--classpath',required=True)
 a=p.parse_args()
 if a.operation=='package':package(a.donor,a.output)
 else:assemble(a.donor,a.baseline,a.output,a.classpath)
if __name__=='__main__':main()
