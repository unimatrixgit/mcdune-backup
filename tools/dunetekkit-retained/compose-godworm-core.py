"""Apply the Godworm and worm-ecology adapters to hash-pinned retained Core JARs."""

import argparse
import hashlib
import json
from pathlib import Path
import subprocess
import tempfile
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

PACKAGE = "com/example/dunerealms/"
JAR = "DuneCore-1.0.10.jar"
LIVE = {
    "arrakis": "a1f7e179aa60815bb4f3375f4ab1434d7cb3581c94b28b2594c66e603b6dd97e",
    "caladan": "cb58f93a6a6c173566d752ec138ac4474659f793b9864e72f3df40ee837c7780",
    "giedi_prime": "a98488cd6915a1e2fc28740997f3f250d1d80c03b844cec552066a0b204b530c",
    "kaitain": "7590f2488e85c1f8807360b9383ec34a1a332e4786dcd381b4a06047782c9d45",
    "sigma_draconis_iv": "515761b1a840e9a7fe6c0c534a25751ba53849f5c242e51524369f7b23a8fe8e",
}


def sha(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def entries(path):
    with ZipFile(path) as jar:
        if len(set(jar.namelist())) != len(jar.namelist()):
            raise ValueError(f"Duplicate JAR entry in {path.name}")
        return {name: jar.read(name) for name in jar.namelist()}


def family(name, simple):
    return name == f"{PACKAGE}{simple}.class" or name.startswith(f"{PACKAGE}{simple}$") and name.endswith(".class")


def patch(raw, role, classpath):
    with tempfile.TemporaryDirectory() as work:
        before = Path(work) / "before.class"
        after = Path(work) / "after.class"
        before.write_bytes(raw)
        subprocess.run(["java", "-cp", classpath, "RetainedGodwormHooks", str(before), str(after), role], check=True)
        return after.read_bytes()


def compose(role, live_path, scoped_path, donor, output, classpath):
    live_sha = sha(live_path)
    if live_sha != LIVE[role]:
        raise ValueError(f"Retained Core changed after review on {role}")
    live = entries(live_path)
    scoped = entries(scoped_path)
    core = PACKAGE + "DuneCore.class"
    if live[core] != scoped[core]:
        raise ValueError(f"Unexpected DuneCore changes in the scoped input on {role}")

    result = dict(scoped)
    for name in scoped.keys() | live.keys():
        if family(name, "WormEcology"):
            if name in live:
                result[name] = live[name]
            else:
                result.pop(name, None)
        if role != "arrakis" and family(name, "GodwormSpiceTrail") and name not in live:
            result.pop(name, None)
    for name, payload in donor.items():
        if family(name, "GodwormEquipment") or role == "arrakis" and family(name, "GodwormSpiceTrail"):
            result[name] = payload
    if PACKAGE + "GodwormEquipment.class" not in donor:
        raise ValueError("CI Core donor lacks Godworm equipment")

    targets = [core]
    if role == "arrakis":
        targets += [PACKAGE + name + ".class" for name in ("WormHooks", "WormEcology")]
        for helper in ("GodwormSpiceTrail", "MachineDepositGeneration"):
            if PACKAGE + helper + ".class" not in result:
                raise ValueError(f"Arrakis helper missing: {helper}")
    for name in targets:
        result[name] = patch(live[name], role, classpath)

    output.parent.mkdir(parents=True, exist_ok=True)
    with ZipFile(output, "x", ZIP_DEFLATED) as jar:
        for name, payload in sorted(result.items()):
            item = ZipInfo(name, (1980, 1, 1, 0, 0, 0))
            item.compress_type = ZIP_DEFLATED
            jar.writestr(item, payload)
    if entries(output) != result:
        raise ValueError(f"Core archive readback differs on {role}")
    return {
        "world": role, "baselineSha256": live_sha, "scopedSha256": sha(scoped_path),
        "candidateSha256": sha(output), "patched": targets,
        "changedFromScoped": sorted(n for n in result.keys() | scoped.keys() if result.get(n) != scoped.get(n)),
    }


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    for name in ("preimages", "scoped", "donor", "output"):
        cli.add_argument("--" + name, type=Path, required=True)
    cli.add_argument("--donor-sha256", required=True)
    cli.add_argument("--classpath", required=True)
    args = cli.parse_args()
    donor_sha = sha(args.donor)
    if donor_sha != args.donor_sha256:
        raise ValueError("CI Core donor checksum differs")
    donor = entries(args.donor)
    proof = []
    for role in LIVE:
        relative = Path("servers") / role / "plugins" / JAR
        proof.append(compose(role, args.preimages / relative, args.scoped / relative,
                             donor, args.output / relative, args.classpath))
    (args.output / "godworm-core-proof.json").write_text(json.dumps({
        "donorSha256": donor_sha, "candidates": proof,
    }, indent=2))
    print(f"Verified Godworm adapter archives for {len(proof)} retained Core JARs")
