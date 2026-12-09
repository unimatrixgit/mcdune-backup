"""Build the scoped intermediate JARs from reviewed retained and CI bytecode."""

import argparse
import hashlib
import json
from pathlib import Path
import subprocess
import tempfile
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

SPECS = {
    "DuneCore-1.0.10.jar": ("DuneRealms-Core.jar", "com/example/dunerealms/"),
    "jarvistranslator.jar": ("jarvistranslator.jar", "com/dunerealms/jarvis/"),
    "DunerealmsGUI.jar": ("DunerealmsGUI.jar", "com/dunerealms/gui/"),
    "DuneTerrain-1.0.7.jar": ("DuneRealms-Terrain.jar", "com/example/duneterrain/"),
}


def sha(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def read(path):
    with ZipFile(path) as jar:
        names = jar.namelist()
        if len(set(names)) != len(names):
            raise ValueError(f"{path.name}: duplicate archive entries")
        return {name: jar.read(name) for name in names if not name.endswith("/")}


def write(path, contents):
    path.parent.mkdir(parents=True, exist_ok=True)
    with ZipFile(path, "x", ZIP_DEFLATED) as jar:
        for name, payload in sorted(contents.items()):
            item = ZipInfo(name, (1980, 1, 1, 0, 0, 0))
            item.compress_type = ZIP_DEFLATED
            jar.writestr(item, payload)
    if read(path) != contents:
        raise ValueError(f"{path.name}: archive readback differs")


def patch(path, before, donor, expected_holds, prefix, classpath):
    live = read(path)
    merged = dict(live)
    candidates = {k for k in before.keys() | donor.keys()
                  if k.startswith(prefix) and k.endswith(".class") and before.get(k) != donor.get(k)}
    if not expected_holds <= candidates:
        raise ValueError(f"Adapter scope changed: {path.name}")
    with tempfile.TemporaryDirectory() as working:
        a, b, c, out = (Path(working)/name for name in ("live", "before", "after", "result"))
        for name in sorted(candidates - expected_holds):
            existing, prior, latest = live.get(name), before.get(name), donor.get(name)
            if latest == existing:
                continue
            if existing == prior:
                if latest is None:
                    merged.pop(name, None)
                else:
                    merged[name] = latest
                continue
            if None in (existing, prior, latest):
                raise ValueError(f"Unhandled presence drift: {path.name} {name}")
            for temp, data in zip((a, b, c), (existing, prior, latest)):
                temp.write_bytes(data)
            run = subprocess.run(
                ["java", "-cp", classpath, "CombinedRetainedMerge", str(a), str(b), str(c), str(out), "scoped"],
                capture_output=True, text=True,
            )
            if run.returncode:
                raise ValueError(f"Unreviewed member drift: {path.name} {name}: {run.stderr.splitlines()[0]}")
            merged[name] = out.read_bytes()
    return merged


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("preimages", "before", "scope-donors", "output"):
        parser.add_argument("--"+name, type=Path, required=True)
    parser.add_argument("--classpath", required=True)
    args = parser.parse_args()
    pins = json.loads(Path(__file__).with_name("release-preimages.json").read_text())
    archives = {name: (read(args.before/name), read(args.scope_donors/name))
                for name, _ in SPECS.values()}
    for target, rule in pins.items():
        relative = Path(target)
        preimage = args.preimages/relative
        if sha(preimage) != rule["sha256"]:
            raise ValueError(f"Live preimage drift: {target}")
        if relative.parts[0] == "lobby" or relative.name not in SPECS:
            continue
        donor, prefix = SPECS[relative.name]
        old, new = archives[donor]
        write(args.output/relative, patch(preimage, old, new, set(rule["adapters"]), prefix, args.classpath))
    print("Verified scoped JARs for all reviewed planet roles")


if __name__ == "__main__":
    main()
