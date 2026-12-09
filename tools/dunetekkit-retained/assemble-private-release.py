"""Compose the reviewed fleet JARs using the exact CI class donors."""

import argparse
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile

from importlib.util import module_from_spec, spec_from_file_location

HERE = Path(__file__).resolve().parent
WORLDS = ("arrakis", "caladan", "giedi_prime", "kaitain", "sigma_draconis_iv")
JAR = "DuneCore-1.0.10.jar"


def load(name):
    spec = spec_from_file_location(name, HERE / (name + ".py"))
    module = module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def run(script, *args):
    subprocess.run([sys.executable, "-B", str(HERE / script), *map(str, args)], check=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("preimages", "before", "scope-donors", "input-artifact", "output", "tools"):
        parser.add_argument("--"+name, type=Path, required=True)
    parser.add_argument("--paper-cp", required=True)
    parser.add_argument("--source", required=True)
    parser.add_argument("--ci-run", required=True)
    a = parser.parse_args()
    shim = load("compose-scoped-candidates")
    asm = [a.tools/"asm-9.9.1.jar", a.tools/"asm-tree-9.9.1.jar"]
    classpath = os.pathsep.join(map(str, (a.tools/"classes", *asm)))
    asm_cp = os.pathsep.join(map(str, asm))
    donors = a.input_artifact/"class-donors"
    core = donors/"DuneRealms-Core.jar"
    core_sha = shim.sha(core)
    final = a.output
    final.mkdir(parents=True, exist_ok=False)
    payload = final/"payload"
    with tempfile.TemporaryDirectory() as temp:
        work = Path(temp)
        scoped = work/"scoped"
        run("compose-scoped-candidates.py", "--preimages", a.preimages, "--before", a.before,
            "--scope-donors", a.scope_donors, "--output", scoped, "--classpath", classpath)
        run("compose-godworm-core.py", "--preimages", a.preimages, "--scoped", scoped, "--donor", core,
            "--donor-sha256", core_sha, "--output", work/"godworm", "--classpath", classpath)
        run("compose-jarvis-crops.py", "--preimages", a.preimages, "--retained-merge", scoped,
            "--donor", donors/"jarvistranslator.jar", "--output", work/"jarvis", "--classpath", classpath)
        gui_stage = work/"gui-stage"
        gui_stage.mkdir()
        (gui_stage/"preimages").symlink_to(a.preimages.resolve(), target_is_directory=True)
        (gui_stage/"retained-merge").symlink_to(scoped.resolve(), target_is_directory=True)
        run("merge-gui.py", "--stage", gui_stage, "--output", work/"gui", "--helper-classes", a.tools/"classes",
            "--pins", HERE/"gui-travel-input-pins.json", *[part for file in asm for part in ("--asm", file)])
        terrain = Path("servers/giedi_prime/plugins/DuneTerrain-1.0.7.jar")
        run("compose-terrain.py", "--live", a.preimages/terrain, "--before", a.before/"DuneRealms-Terrain.jar",
            "--donor", donors/"DuneRealms-Terrain.jar", "--scope-tool", HERE.parent/"CombinedRetainedMerge.java",
            "--asm-cp", asm_cp, "--paper-cp", a.paper_cp, "--output", payload/terrain)
        ixian = load("compose-arrakis-ixian")
        donor_entries = shim.read(core)
        for role in WORLDS:
            target = Path("servers")/role/"plugins"/JAR
            current = work/"godworm"/target
            bounded = work/"boundary"/target
            run("compose-machine-boundary.py", "--role", role, "--live", a.preimages/target,
                "--candidate", current, "--donor", a.scope_donors/"DuneRealms-Core.jar",
                "--asm-cp", asm_cp, "--output", bounded)
            if role == "arrakis":
                run("compose-arrakis-ixian.py", "--preimage", a.preimages/target, "--retained", bounded,
                    "--donor", core, "--donor-sha256", core_sha, "--classpath", classpath, "--output", payload/target)
            else:
                entries = shim.read(bounded)
                # Scoped inputs already contain the reviewed worker and journal families from the prior CI donor.
                # Replacing just that complete family keeps its nested-class ABI consistent after fuel retirement.
                source = {n: b for n, b in donor_entries.items() if ixian.is_ixian(n)}
                previous = {n for n in entries if ixian.is_ixian(n)}
                removed = previous - source.keys()
                if not source or not removed <= {ixian.RETIRED_FUEL, ixian.PKG+"IxianFarmWorker$1.class"}:
                    raise ValueError(f"{role}: unexpected Ixian closure change")
                entries = {n: b for n, b in entries.items() if n not in removed}
                shim.write(payload/target, entries | source)
                subprocess.run(["java", "-cp", classpath, "VerifyIxianClosure", str(a.preimages/target),
                                str(payload/target), str(core)], check=True)

        cookbook = shim.read(donors/"DunerealmsGUI.jar")["regional-cooking.json"]
        for role in (*WORLDS, "lobby"):
            parent = (Path("lobby") if role == "lobby" else Path("servers")/role)/"plugins"
            gui = parent/"DunerealmsGUI.jar"
            entries = shim.read(work/"gui"/gui)
            shim.write(payload/gui, entries | {"regional-cooking.json": cookbook})
            chest = parent/"DuneChest.jar"
            shutil.copyfile(a.input_artifact/"DuneTekkit.jar", payload/chest)
            if role != "lobby":
                jarvis = parent/"jarvistranslator.jar"
                shutil.copyfile(work/"jarvis"/jarvis, payload/jarvis)

    for name in ("SOURCE_COMMIT", "CI_RUN_ID"):
        (payload/name).write_text((a.source if name=="SOURCE_COMMIT" else a.ci_run)+"\n")
    files = []
    for path in sorted(payload.rglob("*.jar")):
        target = path.relative_to(payload)
        files.append({"target": target.as_posix(), "artifact": target.as_posix(),
                      "sha256": shim.sha(path), "beforeSha256": shim.sha(a.preimages/target)})
    plan={"sourceCommit": a.source, "ciRun": a.ci_run, "unresolvedConflicts": [], "files": files}
    (final/"plugin-plan.json").write_text(json.dumps(plan, indent=2)+"\n")
    print(f"CI composed {len(files)} retained plugin targets. Private boot acceptance is pending.")


if __name__ == "__main__":
    main()
