"""Build the machine retexture against the exact published Java pack."""
import argparse
import hashlib
import json
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

BASE = "cd2cfede81df68c5f396fe0bcd77f8a58bbfe6d4"
BASE_SHA256 = "be25bf35d4dd6fb2ddb6bf3b8f9fe62c479a383399e9aed9a472ce20daf76070"
PACK_ID = "c24c7cf5-a292-539d-971f-a96d8b838162"
ATLAS = "assets/minecraft/atlases/items.json"
ASSETS = "assets/dunerealms/"
OVERLAY = Path(__file__).resolve().parents[1] / "network/resource-pack/machine-redesign/overlay"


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



def build(base, output, commit):
    if len(commit) != 40 or any(char not in "0123456789abcdef" for char in commit):
        raise ValueError("Expected the full source commit")
    if hashlib.sha256(base.read_bytes()).hexdigest() != BASE_SHA256:
        raise ValueError("Published Java pack SHA-256 mismatch")
    with ZipFile(base) as archive:
        files = {name: archive.read(name) for name in archive.namelist() if not name.endswith("/")}
    updates = {path.relative_to(OVERLAY).as_posix(): path.read_bytes()
               for path in OVERLAY.rglob("*") if path.is_file()}
    updates[ATLAS] = merge_atlas(files[ATLAS], updates[ATLAS])
    for name, data in updates.items():
        if name.startswith(ASSETS + "textures/block/") and name.endswith(".png"):
            if not data.startswith(b"\x89PNG\r\n\x1a\n") or data[16:24] not in (
                bytes.fromhex("0000001000000010"), bytes.fromhex("0000002000000020"),
            ):
                raise ValueError(f"Invalid machine texture {name}")
        elif name != ATLAS and not ((name.startswith(ASSETS + "models/block/tekkit/electric_") or name == ASSETS + "models/block/tekkit/industrial_incinerator.json")
                                    and name.endswith(".json") and name in files):
            raise ValueError(f"Unexpected asset {name}")

    files.update(updates)
    atlas = {entry.get("resource") for entry in json.loads(files[ATLAS])["sources"]}
    for name in updates:
        if "/models/" not in name:
            continue
        model = json.loads(files[name])
        for texture in model["textures"].values():
            namespace, sprite = texture.split(":", 1)
            if f"assets/{namespace}/textures/{sprite}.png" not in files or texture not in atlas:
                raise ValueError(f"{name} cannot resolve {texture}")

    output.mkdir(parents=True, exist_ok=True)
    pack = output / f"DuneRealms-Network-{commit}.zip"
    with ZipFile(pack, "x", ZIP_DEFLATED) as archive:
        for name, data in sorted(files.items()):
            archive.writestr(ZipInfo(name), data, compress_type=ZIP_DEFLATED)
    payload = pack.read_bytes()
    receipt = {"sourceCommit": commit, "baselineSha256": BASE_SHA256, "file": pack.name,
               "packId": PACK_ID, "sha256": hashlib.sha256(payload).hexdigest(),
               "sha1": hashlib.sha1(payload).hexdigest(), "assets": sorted(updates)}
    (output / "proof.json").write_text(json.dumps(receipt, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--commit", required=True)
    build(**vars(parser.parse_args()))
