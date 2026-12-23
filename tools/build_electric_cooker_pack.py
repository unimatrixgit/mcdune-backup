"""Extend the pinned live Java pack with the three electric cooker skins."""
import argparse
import hashlib
import json
import re
import urllib.request
import zipfile
from io import BytesIO
from pathlib import Path


BASE_COMMIT = "208f173d7ae30e5a5cbdf038298230cde1d45545"
BASE_SHA256 = "167ac7bace72da3de997059ec38bedd34841e9332e0d0ff7c3b099a140037ce4"
NETWORK_PACK_ID = "c24c7cf5-a292-539d-971f-a96d8b838162"
COOKERS = ("electric_furnace", "electric_blast_furnace", "electric_smoker")


def build(overlay, output, commit):
    if not re.fullmatch(r"[a-f0-9]{40}", commit):
        raise ValueError("Expected the exact pack source commit")
    url = f"https://www.dunerealms.com/downloads/DuneRealms-Network-{BASE_COMMIT}.zip"
    with urllib.request.urlopen(url, timeout=60) as response:
        baseline = response.read()
    if hashlib.sha256(baseline).hexdigest() != BASE_SHA256:
        raise ValueError("Live Java pack preimage differs")
    with zipfile.ZipFile(BytesIO(baseline)) as source:
        files = {name: source.read(name) for name in source.namelist()}
    variants = [machine + state for machine in COOKERS for state in ("", "_lit")]
    textures = [name + "_front" for name in variants] + [
        "electric_cooker_side", "electric_cooker_top", "electric_furnace_side",
        "electric_blast_furnace_side", "electric_smoker_side",
    ]
    additions = [f"assets/dunerealms/textures/block/tekkit/{texture}.png" for texture in textures]
    for name in variants:
        additions += [f"assets/dunerealms/items/tekkit/{name}.json",
                      f"assets/dunerealms/models/block/tekkit/{name}.json"]
    for name in additions:
        if name in files:
            raise ValueError(f"Unexpected preexisting cooker asset {name}")
        files[name] = (overlay / name).read_bytes()
    atlas_path = "assets/minecraft/atlases/items.json"
    atlas = json.loads(files[atlas_path])
    atlas["sources"].extend({"type": "single", "resource": "dunerealms:block/tekkit/" + name}
                            for name in textures)
    files[atlas_path] = (json.dumps(atlas, indent=2) + "\n").encode()
    output.mkdir(parents=True, exist_ok=True)
    target = output / f"DuneRealms-Network-{commit}.zip"
    with zipfile.ZipFile(target, "x", compression=zipfile.ZIP_DEFLATED) as result:
        for name, data in sorted(files.items()):
            result.writestr(zipfile.ZipInfo(name), data, compress_type=zipfile.ZIP_DEFLATED)
    archive = target.read_bytes()
    receipt = {"sourceCommit": commit, "baselineSha256": BASE_SHA256, "file": target.name,
               "packId": NETWORK_PACK_ID,
               "sha256": hashlib.sha256(archive).hexdigest(), "sha1": hashlib.sha1(archive).hexdigest(),
               "assets": sorted(additions)}
    (output / "proof.json").write_text(json.dumps(receipt, indent=2) + "\n")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--overlay", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--commit", required=True)
    options = parser.parse_args()
    build(options.overlay, options.output, options.commit)
