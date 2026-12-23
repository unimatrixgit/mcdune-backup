"""Deterministic narrow retained Core overlay; baseline, donor and helper must be source-pinned by caller."""
import argparse,hashlib,os,pathlib,subprocess,tempfile,zipfile
p=argparse.ArgumentParser();p.add_argument('baseline');p.add_argument('baseline_sha');p.add_argument('donor_class');p.add_argument('donor_sha');p.add_argument('output');p.add_argument('asm_classpath');a=p.parse_args()
sha=lambda b:hashlib.sha256(b).hexdigest()
base=pathlib.Path(a.baseline);donor=pathlib.Path(a.donor_class);target=pathlib.Path(a.output)
assert sha(base.read_bytes())==a.baseline_sha,'Retained baseline hash mismatch'
assert sha(donor.read_bytes())==a.donor_sha,'Donor class hash mismatch'
assert base.resolve()!=target.resolve(),'Never overwrite baseline'
java=pathlib.Path(os.environ['JAVA_HOME'])/'bin'/('java.exe'if os.name=='nt'else'java')
helper=pathlib.Path(__file__).with_name('HydrationMerge.java')
with tempfile.TemporaryDirectory()as tmp:
 subprocess.run([str(java),'--class-path',a.asm_classpath,str(helper),str(base),tmp],check=True)
 prefix='com/example/dunerealms/'
 changes={prefix+n:(pathlib.Path(tmp)/n).read_bytes()for n in ['DuneCore.class','SharedDatabase.class']}
 addition=prefix+'HydrationProfiles.class'
 with zipfile.ZipFile(base)as old:
  assert addition not in old.namelist(),'Hydration already installed'
  assert len(old.namelist())==len(set(old.namelist())),'Duplicate baseline archive entry'
  with zipfile.ZipFile(target,'w',compression=zipfile.ZIP_DEFLATED,compresslevel=9)as new:
   for info in old.infolist():
    if info.is_dir():continue
    new.writestr(info,changes.get(info.filename,old.read(info)))
   z=zipfile.ZipInfo(addition,(2026,1,1,0,0,0));z.compress_type=zipfile.ZIP_DEFLATED;new.writestr(z,donor.read_bytes())
 with zipfile.ZipFile(target)as new,zipfile.ZipFile(base)as old:
  previous={i.filename for i in old.infolist()if not i.is_dir()};now=set(new.namelist())
  assert now-previous=={addition}and previous-now==set()
  actual={n for n in previous if old.read(n)!=new.read(n)};assert actual==set(changes)
print('OUTPUT_SHA256',sha(target.read_bytes()),'CHANGED',','.join(sorted(changes)),'ADDED',addition)
