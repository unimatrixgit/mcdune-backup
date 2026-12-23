"""Assemble the regional food release from the exact source donors and pinned retained jars."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess
import tempfile
import zipfile

MODULES = {
    "core": ("DuneRealms-minecraft-only", "DuneRealms-Core.jar"),
    "gui": ("DuneRealmsGUI", "DunerealmsGUI.jar"),
    "jarvis": ("JarvisConnector", "jarvistranslator.jar"),
    "terrain": ("DuneTerrain", "DuneRealms-Terrain.jar"),
}
C = "com/example/dunerealms/"
G = "com/dunerealms/gui/"
J = "com/dunerealms/jarvis/"
T = "com/example/duneterrain/"
SCOPES = {
    "core": {C + name for name in ("DuneCore", "HydrationProfiles")},
    "gui": {G + name for name in ("OrganisationMenus", "RegionalCookbook")},
    "jarvis": {J + name for name in (
        "CaneHarvestOrigins", "ExchangeInventory", "FoodRecipeGuard", "FoodWorkshops",
        "GoldenBuilding", "FloodgateViewer", "ItemMetadataOverlay", "ItemOrigin", "JarvisTranslator", "RegionalCooking",
        "RegionalCrops", "RegionalFoodAcquisition", "RegionalFoodItem", "RegionalFoodStations",
        "RegionalStackRules", "WingedStillsuitRepair",
    )},
    "terrain": {T + name for name in ("NativePlants", "TemperateLandscape")},
}


def digest(payload):
    return hashlib.sha256(payload).hexdigest()


def read(path):
    with zipfile.ZipFile(path) as archive:
        names = [name for name in archive.namelist() if not name.endswith("/")]
        if len(set(names)) != len(names):
            raise ValueError(f"Duplicate archive entry in {path}")
        return {name: archive.read(name) for name in names}


def write(path, files):
    with zipfile.ZipFile(path, "x", zipfile.ZIP_DEFLATED) as archive:
        for name, payload in sorted(files.items()):
            entry = zipfile.ZipInfo(name, (1980, 1, 1, 0, 0, 0))
            entry.compress_type = zipfile.ZIP_DEFLATED
            entry.external_attr = 0o100644 << 16
            archive.writestr(entry, payload)
    if read(path) != files:
        raise ValueError(f"Archive verification failed: {path}")


def built(root, role):
    module, jar = MODULES[role]
    return root / module / "build" / "libs" / jar


def scoped(role, path):
    return path.endswith(".class") and path[:-6].split("$", 1)[0] in SCOPES[role]


MODES = {
    J+"JarvisTranslator.class": "bootstrap",
    J+"ItemMetadataOverlay.class": "metadata",
    J+"ExchangeInventory.class": "repair",
    J+"ItemOrigin.class": "salusa-origin",
    G+"OrganisationMenus.class": "cookbook",
    T+"TemperateLandscape.class": "kaitain",
}
OWNED = {J+"FoodWorkshops.class", G+"RegionalCookbook.class"}


def splice(role, server, retained, before, donor, directory, classpath):
    result = dict(retained)
    drift = []
    for path in sorted(before.keys() | donor.keys()):
        if not scoped(role,path) or before.get(path)==donor.get(path) and MODES.get(path)!="salusa-origin":
            continue
        family = path[:-6].split("$", 1)[0]
        if role=="terrain" and family!=T+("TemperateLandscape" if server=="kaitain" else "NativePlants"):
            continue
        if family==J+"ExchangeInventory" and (server=="lobby" or path.endswith("$MergedFlight.class")):
            continue
        mode = MODES.get(path,"scoped")
        native, original, replacement = retained.get(path), before.get(path), donor.get(path)
        if path in OWNED and native is not None and replacement is not None:
            result[path]=replacement
            continue
        if native == original and mode=="scoped":
            if replacement is None:
                result.pop(path, None)
            else:
                result[path] = replacement
            continue
        if original is None or native is None or replacement is None:
            drift.append(f"{path}: class presence drift")
            continue
        paths = [directory / name for name in ("installed.class", "before.class", "donor.class", "result.class")]
        for file, payload in zip(paths, (native, original, replacement)):
            file.write_bytes(payload)
        merge = subprocess.run(
            ["java", "-cp", classpath, "RegionalFoodRetainedMerge", *map(str, paths), mode],
            capture_output=True, text=True,
        )
        if merge.returncode:
            report = merge.stderr.strip().splitlines()
            drift.append(f"{path}: {report[0] if report else 'member splice failed'}")
        else:
            result[path] = paths[-1].read_bytes()
    if drift:
        raise ValueError("\n".join(drift))
    if role in {"jarvis", "gui"}:
        expected = json.loads(before["regional-cooking.json"])
        installed = json.loads(retained["regional-cooking.json"])
        if installed != expected:
            raise ValueError("Retained regional cookbook differs from source baseline")
        result["regional-cooking.json"] = donor["regional-cooking.json"]
    if role == "jarvis":
        old = retained["plugin.yml"]
        command = donor["plugin.yml"].split(b"  repairwingedstillsuit:", 1)[1].split(b"  clanraid:", 1)[0]
        if old.count(b"commands:\n") != 1 or b"repairwingedstillsuit" in old:
            raise ValueError("Unexpected retained plugin command schema")
        result["plugin.yml"] = old.replace(b"commands:\n",b"commands:\n  repairwingedstillsuit:"+command,1)
    return result


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("baseline", type=Path)
    parser.add_argument("donor", type=Path)
    parser.add_argument("preimages", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--classpath", required=True)
    args = parser.parse_args()
    args.output.mkdir(exist_ok=True)
    manifest = json.loads((args.preimages / "manifest.json").read_text(encoding="utf-8-sig"))
    bases = {role:read(built(args.baseline,role)) for role in MODULES}
    donors = {role:read(built(args.donor,role)) for role in MODULES}
    seen = set()
    proof = {}
    failures = {}
    with tempfile.TemporaryDirectory() as work:
        root = Path(work)
        subprocess.run(["javac", "-cp", args.classpath, "-d", str(root),
                        str(Path(__file__).with_name("RegionalFoodRetainedMerge.java"))], check=True)
        for row in manifest.values():
            role, sha, file = row["role"], row["sha256"], row["file"]
            if role not in MODULES or file in seen:
                continue
            seen.add(file)
            baseline = args.preimages / file
            if digest(baseline.read_bytes()) != sha:
                raise ValueError(f"Unexpected retained jar hash: {file}")
            native = read(baseline)
            try:
                result = splice(role,row["server"],native,bases[role],donors[role],root,str(root)+os.pathsep+args.classpath)
            except ValueError as failure:
                failures[file] = str(failure)
                continue
            output = args.output / file
            write(output,result)
            proof[file] = {"before": sha, "sha256": digest(output.read_bytes()),
                           "added": sorted(result.keys()-native.keys()),
                           "changed": sorted(name for name in native.keys()&result.keys() if native[name]!=result[name]),
                           "removed": sorted(native.keys()-result.keys())}
    (args.output/"proof.json").write_text(json.dumps({"assembled":proof,"refused":failures},indent=2)+"\n",encoding="utf-8")
    print(f"Assembled {len(proof)} retained variants; refused {len(failures)}.")
    if failures:
        for name, issue in failures.items():
            print(name,issue)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
