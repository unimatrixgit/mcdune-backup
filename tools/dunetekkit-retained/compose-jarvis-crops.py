"""Resolve the reviewed Jarvis crop closure and cookbook on the five planet outputs."""
import argparse
import hashlib
import json
import subprocess
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

PACKAGE = "com/dunerealms/jarvis/"
COOKBOOK = "regional-cooking.json"
CROPS = PACKAGE + "RegionalCrops.class"
CATALOG = PACKAGE + "CropCatalog.class"
SWITCH = PACKAGE + "RegionalCrops$1.class"
CATALOG_SWITCH = PACKAGE + "CropCatalog$1.class"

OLD_CROPS = "b26e870a26783028364ce3424c91756dfa6cef7505334324b77d52d5d9c80a40"
OLD_MERGED_CATALOG = "0cb542eee7189942426359005a1eccff304a58fc36cd1fa8baf6d8b4fcc2b3a1"
NEW_MEMBERS = {
    CROPS: "9e188f06a66401d16e205e34a0e8fccbf357f8f2b6c1027aebfe808bcfe0c8d4",
    CATALOG: "0bf4fb0c940cab5533ea440768c7df299ca6887742c428a62e1e3cd4319f01a7",
    COOKBOOK: "ffdf1cd5dce44608e84d2359b0c0082f5f3b71162713e2cb2dbd6098589fc3be",
}
OLDER_RESOURCE = "b140986186354791154b3a016b3e69001782956f7cf25485e6dfced9fe288223"
MAIN_RESOURCE = "a6c3ab39d462ea026be69cac8012149922d98356839cb24a98a0a6a79804646b"
REVIEWED = {
    "arrakis": ("61790cf80c28ab4ec9c9492ecc95830c56895483c86c165fe40f49bf69086149", OLDER_RESOURCE, True),
    "giedi_prime": ("2d4e50d3db577efde3577ef600568290166e31f477e1fb3f6af112544d764ce7", OLDER_RESOURCE, True),
    "sigma_draconis_iv": ("c22b57317585bdb27eade7e8082c4058730db06eb1e006564be6ef760bf14fd7",
                          "8582ff30f8ea99966721ab2771036c046f052f0bcfd4a28b3904e6a1eb93f0cd", True),
    "caladan": ("4872bde83e86dd7c47f4d6b183dfc39a1df2762b0ab8865fbf88db9d0f3ed7a3", MAIN_RESOURCE, False),
    "kaitain": ("d949e2d844270803430c029610af7ededfda10faa9baebd487ed869d0178499d", MAIN_RESOURCE, False),
}


def sha(data):
    return hashlib.sha256(data).hexdigest()


def read_jar(path):
    with ZipFile(path) as jar:
        names = jar.namelist()
        if len(set(names)) != len(names):
            raise ValueError(f"{path}: duplicate zip members")
        return {name: jar.read(name) for name in names}


def verify_hash(data, expected, label):
    actual = sha(data)
    if actual != expected:
        raise ValueError(f"{label}: expected {expected}, found {actual}")
    return actual


def compose(args):
    if args.output.resolve() in (args.preimages.resolve(), args.retained_merge.resolve()):
        raise ValueError("Output must be separate from both inputs")
    donor = read_jar(args.donor)
    for name, digest in NEW_MEMBERS.items():
        verify_hash(donor[name], digest, f"source-bound Jarvis donor {name}")

    result = {}
    for world, (base_hash, resource_hash, older) in REVIEWED.items():
        rel = Path("servers") / world / "plugins" / "jarvistranslator.jar"
        base = args.preimages / rel
        target = args.output / rel
        verify_hash(base.read_bytes(), base_hash, f"{world} original Jarvis")
        before = read_jar(args.retained_merge / rel)
        verify_hash(before[CROPS], OLD_CROPS if older else NEW_MEMBERS[CROPS], f"{world} RegionalCrops")
        verify_hash(before[CATALOG], OLD_MERGED_CATALOG if older else NEW_MEMBERS[CATALOG], f"{world} CropCatalog")
        verify_hash(before[COOKBOOK], resource_hash, f"{world} cookbook preimage")
        if any(before[name] != donor[name] for name in (SWITCH, CATALOG_SWITCH)):
            raise ValueError(f"{world} crop switch classes are out of sync")

        after = before | {name: donor[name] for name in NEW_MEMBERS}
        changed = sorted(name for name in before if before[name] != after[name])
        if changed != sorted((COOKBOOK, CROPS, CATALOG) if older else (COOKBOOK,)):
            raise ValueError(f"{world} unexpected member delta: {changed}")
        target.parent.mkdir(parents=True, exist_ok=True)
        with ZipFile(target, "w", ZIP_DEFLATED) as jar:
            for name in sorted(after):
                entry = ZipInfo(name, (1980, 1, 1, 0, 0, 0))
                entry.compress_type = ZIP_DEFLATED
                jar.writestr(entry, after[name])
        if read_jar(target) != after:
            raise ValueError(f"{world}: read-back mismatch")

        verification = subprocess.check_output(
            ["java", "-cp", args.classpath, "VerifyCrops", str(target), str(base)], text=True
        ).strip()
        result[world] = {
            "originalSha256": base_hash,
            "jarSha256": sha(target.read_bytes()),
            "containedChanges": changed,
            "verification": verification,
        }
        print(world, verification)
    (args.output / "jarvis-resolution.json").write_text(json.dumps({
        "deployable": False,
        "candidates": result,
        "cookbookSha256": NEW_MEMBERS[COOKBOOK],
    }, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--preimages", type=Path, required=True)
    parser.add_argument("--retained-merge", type=Path, required=True)
    parser.add_argument("--donor", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--classpath", required=True, help="Classpath with compiled VerifyCrops and ASM")
    compose(parser.parse_args())
