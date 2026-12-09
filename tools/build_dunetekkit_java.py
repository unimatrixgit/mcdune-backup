"""Build the DuneTekkit Java pack from a verified live pack and a source commit."""

import argparse
import hashlib
import json
from pathlib import Path, PurePosixPath
import subprocess
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo


ROOT = Path(__file__).resolve().parents[1]
LAYERS = ("regional-foods", "regional-crop-blocks", "food-workshops", "kitchen-additions", "batbox", "coffee")
ATLAS = "assets/minecraft/atlases/"
STEMS = {f"assets/minecraft/blockstates/{plant}_stem.json" for plant in ("melon", "pumpkin")}


def git(*args):
    return subprocess.check_output(["git", *args], cwd=ROOT)


def sha(data):
    return hashlib.sha256(data).hexdigest()


def json_bytes(value):
    return (json.dumps(value, indent=2, ensure_ascii=False) + "\n").encode()


def merge_atlas(current, update):
    old = json.loads(current)
    new = json.loads(update)
    if set(old) != {"sources"} or set(new) != {"sources"}:
        raise ValueError("Unexpected atlas fields")
    result = []
    seen = set()
    for entry in old["sources"] + new["sources"]:
        normalized = dict(entry)
        normalized["type"] = normalized["type"].removeprefix("minecraft:")
        if normalized["type"] == "single":
            normalized.setdefault("sprite", normalized["resource"])
        key = json.dumps(normalized, sort_keys=True)
        if key not in seen:
            seen.add(key)
            result.append(entry)
    return json_bytes({"sources": result})


def build(base, expected_sha, old_source, new_source, out):
    if sha(base.read_bytes()) != expected_sha.lower():
        raise ValueError("Java pack baseline SHA-256 mismatch")
    old_source = git("rev-parse", "--verify", f"{old_source}^{{commit}}").decode().strip()
    new_source = git("rev-parse", "--verify", f"{new_source}^{{commit}}").decode().strip()
    git("merge-base", "--is-ancestor", old_source, new_source)
    prefix = "network/resource-pack/"
    roots = tuple(f"{prefix}{layer}/overlay/" for layer in LAYERS)
    changed = git("diff", "--name-only", "-z", "--no-renames", old_source, new_source, "--", *roots)
    changed = set(changed.decode().rstrip("\0").split("\0")) - {""}
    replacements = {}
    removed = set()
    with ZipFile(base) as archive:
        files = [entry for entry in archive.infolist() if not entry.is_dir()]
        if any(PurePosixPath(e.filename).is_absolute() or ".." in PurePosixPath(e.filename).parts for e in files):
            raise ValueError("Invalid baseline pack archive path")
        previous = {entry.filename: archive.read(entry) for entry in files}
    if len(previous) != len(files) or "pack.mcmeta" not in previous:
        raise ValueError("Invalid baseline pack archive")
    for root in roots:
        for path in sorted(changed):
            if not path.startswith(root):
                continue
            asset = path[len(root):]
            if not asset.startswith("assets/"):
                raise ValueError(f"Unexpected overlay path: {path}")
            ref = f"{new_source}:{path}"
            exists = subprocess.run(["git", "cat-file", "-e", ref], cwd=ROOT, capture_output=True).returncode == 0
            if not exists:
                if asset in STEMS:
                    replacements[asset] = git("show", f"{new_source}:{prefix}excalibur/overlay/{asset}")
                else:
                    removed.add(asset)
                continue
            payload = git("show", ref)
            if asset.startswith(ATLAS) and asset in replacements:
                payload = merge_atlas(replacements[asset], payload)
            elif asset.startswith(ATLAS) and asset in previous:
                payload = merge_atlas(previous[asset], payload)
            replacements[asset] = payload
    removed -= set(replacements)
    final = previous | replacements
    for name in removed:
        final.pop(name, None)
    if not replacements:
        raise ValueError("No changed Java pack assets")
    with ZipFile(out, "x", ZIP_DEFLATED, compresslevel=9) as archive:
        for name, payload in sorted(final.items()):
            entry = ZipInfo(name, (1980, 1, 1, 0, 0, 0))
            entry.compress_type = ZIP_DEFLATED
            archive.writestr(entry, payload)
    return {
        "baseSource": old_source, "baseSha256": expected_sha.lower(), "source": new_source,
        "sha256": sha(out.read_bytes()), "updated": sorted(replacements),
        "removed": sorted(removed & set(previous)),
    }


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", required=True, type=Path)
    parser.add_argument("--base-sha256", required=True)
    parser.add_argument("--base-source", required=True)
    parser.add_argument("--source", required=True)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    proof = build(args.base, args.base_sha256, args.base_source, args.source, args.output)
    args.output.with_suffix(".proof.json").write_bytes(json_bytes(proof))
