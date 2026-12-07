"""Source-bound dairy/workshop overlays; retain all unrelated native classes, grades and assets."""
import argparse,hashlib,json,os,subprocess,tempfile,zipfile
from pathlib import Path
PINS={'jarvis': ['25389f74ef465734872fbec999628d83e05be19073a8c9bb76256c8e30ee9e2e', '8ffbd011ee97212dc6f53b274bed72c4956945022ff73a8470f84e4b1c750509', 'f01c55ffda4e6ca9cd505bc121f8161c32d8b5f62450c5a0ad08397c03fb20e2', 'f8459d602c3fa4905f7985523908e70be4798eb2a1730d1578ef423ed1be1779'], 'gui': ['2cfed2c435803aac2c89fa37b73b5e1dbecdcaa93070fef09b3aeb29abd4d3b3', '337b4933127cf3da915c3d8f850d8bff1a57d6ffed231fd31967af8d4e198994', 'fc94b1e27eef68c18417fe37683cc1584f226b3ee690bc65d208492b70bf5d93'], 'menus': ['1ac36df0c5b3d1edefadc1f038107324f331f5900c2020cdf7388c2b75ed7d7d', '2526ebdcd83b0fbcd00f7c368c551bbc5dd606f8d2c7bb1602cf323934f4726a']}
PINS['fuel']=['ee8a24678d9fb07dad17c1cd93c354225e284fc2a47026535ef4098a5c95dfae','1815d9670681a4eae08a89bbf80cc0310245f6d22f29362f0da91b0731e2d763','878ab75287ce9771a297cb0e0c4d47a60949d72422bbf12b531d8fcbdb174fdf','c9280ef42912c10dd27ffaf31ec35edc682bf26f49ea571c2c963be5056f637c']
J='com/dunerealms/jarvis/';G='com/dunerealms/gui/'
NEW={J+'FoodWorkshops.class',J+'FoodWorkshops$1.class',J+'HazelnutPodVisuals.class'}
OLD={J+'RegionalCooking.class',J+'HazelnutPods.class'}
CAT='regional-cooking.json'
IDS={'flour_sack':'PAPER','flour_mill':'FURNACE','fermenter':'FURNACE'}
def sha(data):return hashlib.sha256(data).hexdigest()
def read(path):
 with zipfile.ZipFile(path)as z:
  assert len(z.namelist())==len(set(z.namelist()))
  return {n:z.read(n)for n in z.namelist()if not n.endswith('/')}
def write(path,files):
 assert not path.exists(),'Never overwrite a baseline or previous candidate'
 with zipfile.ZipFile(path,'x',zipfile.ZIP_DEFLATED)as z:
  for n,b in sorted(files.items()):
   info=zipfile.ZipInfo(n,(1980,1,1,0,0,0));info.compress_type=zipfile.ZIP_DEFLATED;info.external_attr=0o100644<<16;z.writestr(info,b,compresslevel=9)
 assert read(path)==files

def package(kind,jar,out):
 data=read(jar);scope=NEW|OLD|{CAT} if kind=='jarvis'else {J+'FoodWorkshops.class'} if kind=='fuel' else {G+'RegionalCookbook.class',CAT}
 assert scope<=set(data)
 write(out,{n:data[n]for n in scope})

def assemble(kind,donor,baseline,out,classpath):
 assert sha(baseline.read_bytes())in PINS[kind],'Unknown retained native preimage'
 old=read(baseline);data=read(donor);result=dict(old)
 if kind=='fuel':
  name=J+'FoodWorkshops.class'
  assert set(data)=={name} and name in old,'Wrong workshop fuel scope'
  with tempfile.TemporaryDirectory() as work:
   folder=Path(work)
   subprocess.run(['javac','-cp',classpath,'-d',str(folder),str(Path(__file__).with_name('FoodWorkshopsMerge.java'))],check=True)
   before,source,after=(folder/name for name in ('old.class','donor.class','new.class'))
   before.write_bytes(old[name]);source.write_bytes(data[name])
   subprocess.run(['java','-cp',str(folder)+os.pathsep+classpath,'FoodWorkshopsMerge','fuel',str(before),str(source),str(after)],check=True)
   result[name]=after.read_bytes()
 elif kind=='jarvis':
  assert set(data)==NEW|OLD|{CAT}and not NEW&set(old),'Wrong Jarvis scope or already installed'
  with tempfile.TemporaryDirectory()as work:
   w=Path(work);subprocess.run(['javac','-cp',classpath,'-d',str(w),str(Path(__file__).with_name('FoodWorkshopsMerge.java'))],check=True)
   for name,mode in [('RegionalCooking','cooking'),('HazelnutPods','pods')]:
    n=J+name+'.class';(w/'old').write_bytes(old[n]);(w/'donor').write_bytes(data[n]);subprocess.run(['java','-cp',str(w)+os.pathsep+classpath,'FoodWorkshopsMerge',mode,str(w/'old'),str(w/'donor'),str(w/'new')],check=True);result[n]=(w/'new').read_bytes()
  for n in NEW:result[n]=data[n]
  templates=json.loads(old['item-templates.json']);before=json.loads(old['item-templates.json'])
  for ident,material in IDS.items():
   assert ident not in templates['templates'];templates['templates'][ident]={'policy':templates['policy'],'material':material,'quality':'uncommon','equipmentMark':3,'itemClass':'resource'}
  assert {k:v for k,v in templates['templates'].items()if k not in IDS}==before['templates']and templates['materialGrades']==before['materialGrades']
  result['item-templates.json']=(json.dumps(templates,indent=2)+'\n').encode()
 elif kind=='gui':
  assert set(data)=={G+'RegionalCookbook.class',CAT};result[G+'RegionalCookbook.class']=data[G+'RegionalCookbook.class']
 else:raise ValueError('Class assembly only jarvis or gui')
 if kind!="fuel":result[CAT]=data[CAT]
 added=sorted(set(result)-set(old));changed=sorted(n for n in old if old[n]!=result[n]);write(out,result)
 proof={'before':sha(baseline.read_bytes()),'sha256':sha(out.read_bytes()),'added':added,'changed':changed,'entries':{n:sha(b)for n,b in result.items()}}
 out.with_suffix('.jar.proof.json').write_text(json.dumps(proof,indent=2));return proof

def main():
 p=argparse.ArgumentParser();p.add_argument('op',choices=['package','assemble']);p.add_argument('kind',choices=['jarvis','gui','fuel']);p.add_argument('input',type=Path);p.add_argument('output',type=Path);p.add_argument('--baseline',type=Path);p.add_argument('--classpath');a=p.parse_args()
 if a.op=='package':package(a.kind,a.input,a.output)
 else:assemble(a.kind,a.input,a.baseline,a.output,a.classpath)
if __name__=='__main__':main()
