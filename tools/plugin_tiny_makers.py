"""Replace only the maker presentation class and add the shared-worm model controller."""
import argparse,hashlib
from pathlib import Path
from zipfile import ZipFile,ZipInfo

PREFIX='com/example/dunerealms/'
ECOLOGY=PREFIX+'WormEcology.class'
NEW={PREFIX+'WormMakerModels.class',PREFIX+'WormMakerModels$Entry.class'}
BASELINE='c6230ba8e09f3e110b84c350fa3f2585bf3a7d3467f619fbbc43d6d4dd7ee819'
def sha(path):return hashlib.sha256(path.read_bytes()).hexdigest()
def package(jar,out):
 with ZipFile(jar)as source,ZipFile(out,'x')as target:
  for name in sorted(NEW|{ECOLOGY}):target.writestr(ZipInfo(name),source.read(name))
def assemble(donor,baseline,out):
 if sha(baseline)!=BASELINE:raise ValueError('Unexpected retained Arrakis Core')
 with ZipFile(donor)as capsule,ZipFile(baseline)as source:
  if set(capsule.namelist())!=NEW|{ECOLOGY}:raise ValueError('Unexpected maker class scope')
  if len(capsule.namelist())!=3 or len(source.namelist())!=len(set(source.namelist())):raise ValueError('Duplicate archive entry')
  if NEW&set(source.namelist())or ECOLOGY not in source.namelist():raise ValueError('Unexpected existing maker classes')
  with ZipFile(out,'x')as target:
   for entry in source.infolist():target.writestr(entry,capsule.read(ECOLOGY)if entry.filename==ECOLOGY else source.read(entry))
   for name in sorted(NEW):target.writestr(ZipInfo(name),capsule.read(name))
def main():
 parser=argparse.ArgumentParser(description=__doc__);commands=parser.add_subparsers(dest='command',required=True)
 p=commands.add_parser('package');p.add_argument('jar',type=Path);p.add_argument('out',type=Path)
 a=commands.add_parser('assemble');a.add_argument('donor',type=Path);a.add_argument('baseline',type=Path);a.add_argument('out',type=Path)
 args=parser.parse_args()
 if args.command=='package':package(args.jar,args.out)
 else:assemble(args.donor,args.baseline,args.out)
if __name__=='__main__':main()
