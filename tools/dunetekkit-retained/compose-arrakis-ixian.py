"""Close the reviewed Arrakis Ixian worker/journal bytecode set on a staged Core."""
import argparse
import hashlib
import json
import subprocess
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

PKG = "com/example/dunerealms/"
PREFIXES = (PKG + "IxianFarmWorker", PKG + "IxianFarmJournal")
REVIEWED_CORE = "a1f7e179aa60815bb4f3375f4ab1434d7cb3581c94b28b2594c66e603b6dd97e"
RETIRED_FUEL = PKG + "IxianFarmWorker$Fuel.class"
REVIEWED_FUEL = "250b14babb8ebe8698dedfd41c44a13756a3f80f0783b53b538bed06cffbe1ec"
REVIEWED_GAPS = {
    PKG + "IxianFarmWorker$HarvestOutput.class": "cc126cf52734325b0755b3c3226985564a641fb1c39dcf03f7f719f1f641678a",
    PKG + "IxianFarmWorker.class": "c903a4e14dd900fb277f804b31e869face7e7196d63f6c36814e0eceea07122d",
    PKG + "IxianFarmJournal.class": "18c7e2bbc8dbf6d5f6154ee3b65692624ef03116e33a649b6ee53666ed085189",
}


def sha(data):
    return hashlib.sha256(data).hexdigest()


def read(path):
    with ZipFile(path) as jar:
        names = jar.namelist()
        if len(set(names)) != len(names):
            raise ValueError(f"{path}: duplicate members")
        return {name: jar.read(name) for name in names}


def require_hash(value, digest, label):
    if sha(value) != digest:
        raise ValueError(f"{label}: fingerprint changed")


def is_ixian(name):
    return name.endswith(".class") and name.startswith(PREFIXES)


def compose(args):
    if args.output.resolve() in (p.resolve() for p in (args.preimage, args.retained, args.donor)):
        raise ValueError("Output must be distinct from all inputs")
    require_hash(args.preimage.read_bytes(), REVIEWED_CORE, "Original Arrakis Core")
    require_hash(args.donor.read_bytes(), args.donor_sha256, "CI donor")
    before = read(args.retained)
    donor = {n: b for n, b in read(args.donor).items() if is_ixian(n)}
    if len(donor) != 9 or RETIRED_FUEL in donor or PKG + "IxianFarmWorker$HarvestOutput.class" not in donor:
        raise ValueError("Wrong Worker/Journal donor closure")
    for name, digest in REVIEWED_GAPS.items():
        require_hash(before[name], digest, name + " retained preimage")
    if not donor.keys() <= before.keys():
        raise ValueError("Existing scoped merge lacks an Ixian closure member")
    after = before | {name: donor[name] for name in REVIEWED_GAPS}
    removed = set()
    if RETIRED_FUEL in after:
        require_hash(after.pop(RETIRED_FUEL), REVIEWED_FUEL, "Scoped legacy fuel class")
        removed.add(RETIRED_FUEL)
    changed = REVIEWED_GAPS.keys() | removed
    if {n for n in before.keys() | after.keys() if before.get(n) != after.get(n)} != changed:
        raise ValueError("Unexpected patch scope")
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with ZipFile(args.output, "w", ZIP_DEFLATED) as jar:
        for name in sorted(after):
            entry = ZipInfo(name, (1980, 1, 1, 0, 0, 0))
            entry.compress_type = ZIP_DEFLATED
            jar.writestr(entry, after[name])
    if read(args.output) != after:
        raise ValueError("Read-back mismatch")
    verification = subprocess.check_output(
        ["java", "-cp", args.classpath, "VerifyIxianClosure", str(args.preimage), str(args.output), str(args.donor)],
        text=True,
    ).strip()
    receipt = {
        "deployable": False,
        "role": "arrakis",
        "originalSha256": REVIEWED_CORE,
        "retainedSha256": sha(args.retained.read_bytes()),
        "donorSha256": args.donor_sha256,
        "jarSha256": sha(args.output.read_bytes()),
        "changedMembers": sorted(changed),
        "verification": verification,
    }
    args.output.with_suffix(".ixian-proof.json").write_text(json.dumps(receipt, indent=2) + "\n", encoding="utf-8")
    print(verification)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--preimage", type=Path, required=True)
    parser.add_argument("--retained", type=Path, required=True)
    parser.add_argument("--donor", type=Path, required=True)
    parser.add_argument("--donor-sha256", required=True, help="Artifact SHA-256 from the validated CI receipt")
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--classpath", required=True, help="Classpath with compiled VerifyIxianClosure and ASM")
    compose(parser.parse_args())
