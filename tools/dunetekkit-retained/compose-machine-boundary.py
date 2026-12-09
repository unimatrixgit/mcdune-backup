"""Enforce the existing Arrakis/Salusa spice-machine role boundary on staged Core."""
import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
import tempfile
from pathlib import Path
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED

PREFIX = "com/example/dunerealms/"
FAMILY = re.compile(re.escape(PREFIX) + r"Machine(?:Controller|Home(?:Artwork)?|Rig|Supplies)(?:\$[^/]+)?\.class")
ARTWORK = {PREFIX + "MachineHomeArtwork.class", PREFIX + "MachineHomeArtwork$1.class"}
NATIVE = {
    "arrakis": "a1f7e179aa60815bb4f3375f4ab1434d7cb3581c94b28b2594c66e603b6dd97e",
    "caladan": "cb58f93a6a6c173566d752ec138ac4474659f793b9864e72f3df40ee837c7780",
    "giedi_prime": "a98488cd6915a1e2fc28740997f3f250d1d80c03b844cec552066a0b204b530c",
    "kaitain": "7590f2488e85c1f8807360b9383ec34a1a332e4786dcd381b4a06047782c9d45",
    "sigma_draconis_iv": "515761b1a840e9a7fe6c0c534a25751ba53849f5c242e51524369f7b23a8fe8e",
}

def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()

def contents(path):
    with ZipFile(path) as jar:
        names=jar.namelist()
        if len(set(names)) != len(names):
            raise ValueError(f"duplicate zip entries in {path}")
        return {name:jar.read(name) for name in names}

def build(a):
    digest=sha(a.live)
    if digest!=NATIVE[a.role]:
        raise ValueError(f"{a.role}: retained Core identity changed")
    enabled=a.role in {"arrakis","kaitain"}
    live=contents(a.live)
    candidate=contents(a.candidate)
    donor=contents(a.donor)
    before={n for n in live if FAMILY.fullmatch(n)}
    after={n for n in candidate if FAMILY.fullmatch(n)}
    expected=before|ARTWORK if enabled else set()
    if enabled and (not before or ARTWORK&before or after!=expected):
        raise ValueError(f"{a.role}: unexpected retained machine closure change")
    if not enabled and (before or not after.issubset(ARTWORK)):
        raise ValueError(f"{a.role}: unexpected new spice machine implementation")
    for name in after&ARTWORK:
        if candidate[name]!=donor[name]:
            raise ValueError(f"{a.role}: unreviewed artwork class {name}")
    removed=after-expected
    result={name:data for name,data in candidate.items() if name not in removed}
    source=Path(__file__).with_name("MachineBoundaryVerifier.java")
    a.output.parent.mkdir(parents=True,exist_ok=True)
    if a.output.exists():
        raise FileExistsError(a.output)
    with tempfile.TemporaryDirectory() as work:
        work=Path(work)
        staged=work/"checked.jar"
        if removed:
            with ZipFile(staged,"x",compression=ZIP_DEFLATED) as jar:
                for name,data in sorted(result.items()):
                    info=ZipInfo(name,(1980,1,1,0,0,0)); info.compress_type=ZIP_DEFLATED
                    jar.writestr(info,data)
        else:
            shutil.copyfile(a.candidate,staged)
        subprocess.run(["javac","--release","21","-cp",a.asm_cp,"-d",str(work),str(source)],check=True)
        proof=subprocess.run(["java","-cp",os.pathsep.join((str(work),a.asm_cp)),"MachineBoundaryVerifier",
                              str(staged),str(enabled).lower()],text=True,capture_output=True,check=True)
        if contents(staged)!=result:
            raise ValueError("unapproved archive entry change")
        with a.output.open("xb") as dest,staged.open("rb") as src:
            shutil.copyfileobj(src,dest)
    print(json.dumps({"role":a.role,"machineRuntime":enabled,"liveSha256":digest,
        "inputCandidateSha256":sha(a.candidate),"donorSha256":sha(a.donor),"outputSha256":sha(a.output),
        "removed":sorted(removed),"linkage":proof.stdout.strip()},indent=2))

if __name__=="__main__":
    cli=argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--role",choices=NATIVE,required=True)
    for name in ("--live","--candidate","--donor","--output"):
        cli.add_argument(name,required=True,type=Path)
    cli.add_argument("--asm-cp",required=True)
    build(cli.parse_args())
