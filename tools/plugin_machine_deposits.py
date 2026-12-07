"""Package the tested producer method or splice it into the exact current Arrakis Terrain archive."""
import argparse,hashlib,json,os,subprocess,tempfile,zipfile
from pathlib import Path
ENTRY='com/example/duneterrain/SpiceDepositProvenance.class'
BASELINE='31fde4bdefb2818795cc434fdc3fa25334b45ded5d67cdfdacfd9bc9086aac6b'
def sha(b):return hashlib.sha256(b).hexdigest()
def require(value,reason):
 if not value:raise ValueError(reason)
def entries(path):
 with zipfile.ZipFile(path)as z:
  names=z.namelist();require(len(names)==len(set(names)),'Duplicate ZIP names')
  return {n:z.read(n)for n in names if not n.endswith('/')}
def package(donor,out):
 data=entries(donor);require(ENTRY in data,'Producer class missing');require(not out.exists(),'Output already exists')
 with zipfile.ZipFile(out,'w',compression=zipfile.ZIP_DEFLATED)as z:z.writestr(ENTRY,data[ENTRY])
def assemble(donor,baseline,out,classpath):
 require(sha(baseline.read_bytes())==BASELINE,'Exact retained Arrakis Terrain preimage differs')
 original=entries(baseline);capsule=entries(donor);require(set(capsule)=={ENTRY},'Unexpected donor scope')
 require(not out.exists(),'Output already exists')
 with tempfile.TemporaryDirectory(prefix='dune-machine-deposit-')as tmp:
  t=Path(tmp);(t/'retained.class').write_bytes(original[ENTRY]);(t/'donor.class').write_bytes(capsule[ENTRY]);helper=Path(__file__).with_name('MachineDepositMerge.java')
  subprocess.run(['javac','-cp',classpath,'-d',str(t),str(helper)],check=True)
  subprocess.run(['java','-cp',str(t)+os.pathsep+classpath,'MachineDepositMerge',str(t/'retained.class'),str(t/'donor.class'),str(t/'result.class')],check=True)
  changed=(t/'result.class').read_bytes();require(changed!=original[ENTRY],'Producer method did not change')
  with zipfile.ZipFile(baseline)as before,zipfile.ZipFile(out,'w')as after:
   for info in before.infolist():after.writestr(info,changed if info.filename==ENTRY else before.read(info.filename))
 expected=dict(original);expected[ENTRY]=changed;require(entries(out)==expected,'Archive scope differs')
 proof={'before':BASELINE,'sha256':sha(out.read_bytes()),'changed':[ENTRY],'added':[],'entries':{n:sha(b)for n,b in expected.items()}}
 out.with_suffix(out.suffix+'.proof.json').write_text(json.dumps(proof,indent=2))
def main():
 p=argparse.ArgumentParser();sub=p.add_subparsers(dest='operation',required=True)
 a=sub.add_parser('package');a.add_argument('donor',type=Path);a.add_argument('output',type=Path)
 a=sub.add_parser('assemble');a.add_argument('donor',type=Path);a.add_argument('baseline',type=Path);a.add_argument('output',type=Path);a.add_argument('--classpath',required=True)
 a=p.parse_args()
 if a.operation=='package':package(a.donor,a.output)
 else:assemble(a.donor,a.baseline,a.output,a.classpath)
if __name__=='__main__':main()
