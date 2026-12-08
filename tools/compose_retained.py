"""Guarded local-only composition. Never installs outputs or edits inputs."""
import argparse,hashlib,json,os,subprocess,tempfile,zipfile,sys
from pathlib import Path
HERE=Path(__file__).parent
SPECS={
 'core':('DuneRealms-minecraft-only','DuneRealms-Core.jar','DuneCore-1.0.10.jar','com/example/dunerealms/',
   {'DuneCore','HarvesterWorkArea','HarvesterLandmarks','IxianChunkSave','IxianFarmWorker','IxianFarmJournal','IxianTurtle','MachineProtection','MachineController','MachineHarvesterWorker','MachineRoutes','MachineSupplies'}),
 'jarvis':('JarvisConnector','jarvistranslator.jar','jarvistranslator.jar','com/dunerealms/jarvis/',
   {'JarvisTranslator','RegionalCrops','RaidWorldGuard'}),
 'gui':('DuneRealmsGUI','DunerealmsGUI.jar','DunerealmsGUI.jar','com/dunerealms/gui/',{'RegionalCookbook'})}
def sha(raw):return hashlib.sha256(raw).hexdigest()
def entries(p):
 with zipfile.ZipFile(p) as z:
  names=[n for n in z.namelist() if not n.endswith('/')]
  if len(names)!=len(set(names)):raise ValueError('Duplicate archive entry')
  return {n:z.read(n) for n in names}
def write(p,data):
 with zipfile.ZipFile(p,'w',zipfile.ZIP_DEFLATED) as z:
  for k,v in sorted(data.items()):
   i=zipfile.ZipInfo(k,(1980,1,1,0,0,0));i.compress_type=zipfile.ZIP_DEFLATED;z.writestr(i,v)
 assert entries(p)==data
def run(a):
 a.output.mkdir(parents=True,exist_ok=True)
 live=json.loads((a.preimages/'manifest.json').read_text());result={};failures={}
 cp=os.pathsep.join([str(HERE),a.asm])
 subprocess.run([str(a.jdk/'javac.exe'),'-cp',a.asm,'-d',str(HERE),str(HERE/'CombinedRetainedMerge.java')],check=True)
 for kind,(module,donorname,livename,prefix,families) in SPECS.items():
  before=entries(a.before/module/'build/libs'/donorname);donor=entries(a.donors/module/'build/libs'/donorname)
  selected={n for n in before.keys()|donor.keys() if n.startswith(prefix) and n.endswith('.class') and n[len(prefix):].split('$')[0].removesuffix('.class') in families}
  for sid,roles in live['servers'].items():
   if kind=='core' and sid=='lobby':continue
   key=sid+'-'+kind;path=a.preimages/roles[livename]['file'];raw=path.read_bytes()
   if sha(raw)!=roles[livename]['sha256']:raise ValueError('Input hash mismatch '+key)
   working=entries(path);patched=dict(working);log=[]
   try:
    with tempfile.TemporaryDirectory(prefix='dune-method-splice-') as td:
     tmp=Path(td)
     ordered=sorted(selected,key=lambda n:(n.endswith('RegionalCrops$1.class'),n))
     for name in ordered:
      if kind=='jarvis' and sid=='lobby':continue
      if kind=='core' and sid not in {'arrakis','kaitain'} and any(name.startswith(prefix+family) for family in ('MachineController','MachineHarvesterWorker','MachineRoutes','MachineSupplies')):continue
      b=before.get(name);d=donor.get(name);r=working.get(name)
      if kind=='jarvis' and name.startswith(prefix+'RegionalCrops'):
       # Root authorized a complete feature-class rewrite on gameplay roles:
       # old event-handler methods are replaced, not retained alongside new ones.
       # Whole JAR and all unrelated feature classes remain retained.
       if d is not None:patched[name]=d;log.append('authorized-crop-feature-class '+name)
       elif r is not None:log.append('preserve-retained-unused-class '+name)
       continue
      if kind=='core' and name.startswith(prefix+'MachineProtection'):
       if r is None:
        if d is None:raise ValueError('Missing source protection helper')
        patched[name]=d;log.append('add-ixian-protection-closure '+name)
       continue
      if b==d:continue
      if d is None:
       if name.endswith('RegionalCrops$Skin.class'):
        log.append('preserve-retained-unused-class '+name);continue
       raise ValueError('Source class removal requires explicit policy '+name)
      if b is None:
       if r is not None:raise ValueError('New class collides with retained '+name)
       patched[name]=d;log.append('add '+name);continue
      if r is None:raise ValueError('Retained class missing '+name)
      files=[tmp/(n+'.class') for n in ('native','before','after','merged')]
      for p,v in zip(files,(r,b,d)):p.write_bytes(v)
      mode='core' if name==prefix+'DuneCore.class' else 'scoped'
      if name.endswith('RegionalCrops$1.class'):
       # Only carrierDrop uses this compiler table. All existing consumers must
       # have become exact donor methods before changing its ordinal mapping.
       outer=prefix+'RegionalCrops.class'
       for p,v in zip(files,(patched[outer],before[outer],donor[outer])):p.write_bytes(v)
       guard=subprocess.run([str(a.jdk/'java.exe'),'-cp',cp,'CombinedRetainedMerge',*map(str,files),'switch-consumers'],capture_output=True,text=True)
       if guard.returncode:raise ValueError(guard.stderr.strip())
       log.extend(guard.stdout.splitlines())
       for p,v in zip(files,(r,b,d)):p.write_bytes(v)
       mode='synthetic-table'
      process=subprocess.run([str(a.jdk/'java.exe'),'-cp',cp,'CombinedRetainedMerge',*map(str,files),mode],capture_output=True,text=True)
      if process.returncode:raise ValueError(name+': '+process.stderr.strip())
      patched[name]=files[-1].read_bytes();log.extend(process.stdout.splitlines())
    if kind in {'jarvis','gui'}:
     if json.loads(working['regional-cooking.json'])!=json.loads(before['regional-cooking.json']):raise ValueError('Retained catalogue source-preimage differs')
     patched['regional-cooking.json']=donor['regional-cooking.json']
    output=a.output/(key+'.jar');write(output,patched)
    result[key]={'file':str(output),'before':str(path),'beforeSha256':sha(raw),'sha256':sha(output.read_bytes()),
     'added':sorted(set(patched)-set(working)),'changed':sorted(k for k in working if working[k]!=patched[k]),
     'entries':{k:sha(v) for k,v in patched.items()},'method_splice_log':log}
   except Exception as error:failures[key]=str(error)
 report={'outputs':result,'refused':failures,'status':'PASS' if not failures else 'HELD'}
 (a.output/'raw-entry-proof.json').write_text(json.dumps(report,indent=2)+'\n')
 print(json.dumps({'outputs':len(result),'refused':failures},indent=2))
 if failures:raise SystemExit(2)
if __name__=='__main__':
 cli=argparse.ArgumentParser(description=__doc__)
 for n in ('before','donors','preimages','output','jdk'):cli.add_argument('--'+n,type=Path,required=True)
 cli.add_argument('--asm',required=True);run(cli.parse_args())
