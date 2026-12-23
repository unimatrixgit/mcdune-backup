import argparse, hashlib, json, os, subprocess, tempfile
from pathlib import Path
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED

def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()

def members(path):
    with ZipFile(path) as jar:
        names=jar.namelist()
        if len(set(names)) != len(names):
            raise RuntimeError(f"duplicate entry in {path}")
        return {name:jar.read(name) for name in names}

def content_sha(entries):
    digest=hashlib.sha256()
    for name,payload in sorted(entries.items()):
        name=name.encode("utf-8")
        digest.update(len(name).to_bytes(4,"big"))
        digest.update(name)
        digest.update(len(payload).to_bytes(8,"big"))
        digest.update(payload)
    return digest.hexdigest()

def build(stage, output, helper, asm, pins):
    result=[]
    classes=[f"com/dunerealms/gui/{name}.class" for name in ("DuneGUI","OrganisationMenus")]
    classpath=os.pathsep.join(map(str,(helper,*asm)))
    for target, expected in sorted(pins.items()):
        relative=Path(target)
        baseline=stage/"preimages"/relative
        jar=baseline if relative.parts[0]=="lobby" else stage/"retained-merge"/relative
        if sha(baseline)!=expected["baselineSha256"] or content_sha(members(jar))!=expected["scopedContentSha256"]:
            raise RuntimeError(f"unreviewed retained GUI inputs for {target}")
        original=members(jar)
        resolved=dict(original)
        with tempfile.TemporaryDirectory() as td:
            a,b=(Path(td)/name for name in ("before.class","after.class"))
            for entry in classes:
                a.write_bytes(original[entry])
                subprocess.run(["java","-cp",classpath,"RetainedTravelMerge",str(a),str(b)],check=True)
                resolved[entry]=b.read_bytes()
        destination=output/relative
        destination.parent.mkdir(parents=True,exist_ok=True)
        with ZipFile(destination,"w",ZIP_DEFLATED) as candidate:
            for name,data in sorted(resolved.items()):
                entry=ZipInfo(name,(1980,1,1,0,0,0))
                entry.compress_type=ZIP_DEFLATED
                candidate.writestr(entry,data)
        actual=members(destination)
        if actual != resolved or {n for n in actual if actual[n]!=original[n]} != set(classes):
            raise RuntimeError(f"unexpected archive mutation for {relative}")
        result.append(dict(target=relative.as_posix(), baselineSha256=sha(baseline), scopedInputSha256=sha(jar),
                           candidateSha256=sha(destination), changedClassEntries=classes))
    if len(result)!=6:
        raise RuntimeError(f"expected five planet JARs and the lobby JAR, received {len(result)}")
    (output/"gui-travel-staging.json").write_text(json.dumps(dict(deployable=False, scope="house and clan world travel entry points", candidates=result),indent=2))
    print(f"Verified that each of {len(result)} candidates changes only the two targeted entries")

if __name__=="__main__":
    cli=argparse.ArgumentParser()
    cli.add_argument("--stage",type=Path,required=True)
    cli.add_argument("--output",type=Path,required=True)
    cli.add_argument("--helper-classes",type=Path,required=True)
    cli.add_argument("--asm",action="append",type=Path,required=True)
    cli.add_argument("--pins",type=Path,required=True)
    a=cli.parse_args()
    build(a.stage,a.output,a.helper_classes,a.asm,json.loads(a.pins.read_text()))
