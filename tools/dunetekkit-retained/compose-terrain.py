"""Build the Giedi Prime Terrain JAR from CI JARs and the reviewed retained JAR."""
import argparse
import hashlib
import json
import os
import subprocess
import sys
import tempfile
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

LIVE_SHA = "97f4e03daf18ee59e2b9c29e4e11eac84ff27de9e5e72460bfa29526739e2f39"
PREFIX = "com/example/duneterrain/"
CHANGED = ("NativePlants.class", "PlanetMobs.class", "TemperateLandscape.class")
HELPER = PREFIX + "RetainedCreakingTree.class"

def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()

def contents(path):
    with ZipFile(path) as jar:
        names=jar.namelist()
        if len(set(names)) != len(names):
            raise ValueError(f"duplicate zip entries in {path}")
        return {name:jar.read(name) for name in names}

def run(*command):
    subprocess.run([str(token) for token in command], check=True, stdout=sys.stderr)

def build(args):
    if sha(args.live)!=LIVE_SHA:
        raise ValueError("Giedi Prime retained Terrain identity changed")
    for archive, expected in ((args.before,args.before_sha256),(args.donor,args.donor_sha256)):
        if expected and sha(archive) != expected.lower():
            raise ValueError(f"CI JAR hash mismatch: {archive}")
    source = Path(__file__).resolve().parent
    original = contents(args.live)
    before = contents(args.before)
    donor = contents(args.donor)
    entries = dict(original)
    if HELPER in entries:
        raise ValueError("retained JAR already has the Creaking helper")
    with tempfile.TemporaryDirectory() as work:
        work = Path(work)
        run("javac", "--release", "21", "-cp", args.asm_cp, "-d", work, args.scope_tool,
            source/"CreakingRetainedMerge.java")
        run("javac", "--release", "21", "-cp", args.paper_cp, "-d", work,
            source/"RetainedCreakingTree.java")
        asm = os.pathsep.join((str(work), args.asm_cp))
        native, a, b, result = [work/f"{name}.class" for name in ("native","before","after","result")]
        for suffix in CHANGED[:2]:
            name = PREFIX+suffix
            for path, data in zip((native,a,b),(original,before,donor)):
                path.write_bytes(data[name])
            run("java","-cp",asm,"CombinedRetainedMerge",native,a,b,result,"scoped")
            if suffix=="PlanetMobs.class":
                run("java","-cp",asm,"CreakingRetainedMerge",result,b,native)
                entries[name]=native.read_bytes()
            else:
                entries[name]=result.read_bytes()
        terrain=PREFIX+CHANGED[2]
        native.write_bytes(original[terrain])
        run("java","-cp",asm,"CreakingRetainedMerge",native,result)
        entries[terrain]=result.read_bytes()
        entries[HELPER]=(work/HELPER).read_bytes()
    if {n for n in entries if entries.get(n)!=original.get(n)}!={PREFIX+n for n in CHANGED}|{HELPER}:
        raise ValueError("unexpected retained mutations")
    args.output.parent.mkdir(parents=True,exist_ok=True)
    with ZipFile(args.output,"x",compression=ZIP_DEFLATED) as jar:
        for name,data in sorted(entries.items()):
            info=ZipInfo(name,(1980,1,1,0,0,0)); info.compress_type=ZIP_DEFLATED
            jar.writestr(info,data)
    if contents(args.output)!=entries:
        raise ValueError("candidate differs from verified entries")
    proof={"liveSha256":LIVE_SHA,"beforeSha256":sha(args.before),"donorSha256":sha(args.donor),
           "candidateSha256":sha(args.output),"changed":list(CHANGED)+[HELPER]}
    print(json.dumps(proof,indent=2))

if __name__=="__main__":
    cli=argparse.ArgumentParser(description=__doc__)
    for name in ("--live","--before","--donor","--scope-tool","--output"):
        cli.add_argument(name,required=True,type=Path)
    cli.add_argument("--before-sha256")
    cli.add_argument("--donor-sha256")
    cli.add_argument("--asm-cp",required=True)
    cli.add_argument("--paper-cp",required=True)
    build(cli.parse_args())
