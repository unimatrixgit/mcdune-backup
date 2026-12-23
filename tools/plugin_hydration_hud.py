"""Replace only the tested hydration presenter in an already hydrated Core JAR."""
import argparse,hashlib,zipfile
from pathlib import Path
from build_hydration_hud import archive

PREFIX='com/example/dunerealms/'
OLD='59dc487f44227445300e855a37269751b0ec567a60a8bf48e00bddab59b10c96'
NAMES={PREFIX+n for n in ['HydrationProfiles.class','HydrationHud.class','HydrationHud$Output.class']}
def sha(b):return hashlib.sha256(b).hexdigest()
def entries(path):
 with zipfile.ZipFile(path)as z:
  if len(z.namelist())!=len(set(z.namelist())):raise ValueError('Duplicate archive entry')
  return {i.filename:z.read(i)for i in z.infolist()if not i.is_dir()}
def patch(baseline,expected,donor,donor_sha,output):
 baseline,donor,output=map(Path,[baseline,donor,output])
 if output.resolve()in[baseline.resolve(),donor.resolve()]or output.exists():raise ValueError('New output path required')
 if sha(baseline.read_bytes())!=expected or sha(donor.read_bytes())!=donor_sha:raise ValueError('Unverified input')
 before,delta=entries(baseline),entries(donor)
 if set(delta)!=NAMES:raise ValueError('Unexpected donor scope')
 if sha(before.get(PREFIX+'HydrationProfiles.class',b''))!=OLD:raise ValueError('Unexpected existing hydration presenter')
 if (NAMES-{PREFIX+'HydrationProfiles.class'})&set(before):raise ValueError('HUD already present')
 output.write_bytes(archive(before|delta));after=entries(output)
 assert set(after)-set(before)==NAMES-{PREFIX+'HydrationProfiles.class'}
 assert {n for n in before if before[n]!=after[n]}=={PREFIX+'HydrationProfiles.class'}
 return sha(output.read_bytes())
if __name__=='__main__':
 p=argparse.ArgumentParser(description=__doc__)
 for name in ['baseline','baseline_sha','donor','donor_sha','output']:p.add_argument(name)
 a=p.parse_args();print(patch(a.baseline,a.baseline_sha,a.donor,a.donor_sha,a.output))
