"""Build the versioned Java pack for the universal Tekkit grid from the pinned live pack."""
import argparse
import hashlib
import json
import struct
import zlib
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

from build_tekkit_directional_pack import PACK_ID

BASE_SHA256 = "cb76d4bc9b3403259c8d9166c024545c9b8fb5d5834905aa967549323fc2333a"
ASSETS = "assets/dunerealms/"
COLORS = {
    "frame": (80, 77, 72), "rim": (156, 153, 144), "bevel": (112, 109, 102),
    "shadow": (39, 43, 46), "panel": (55, 62, 66), "white": (210, 216, 212),
    "copper": (180, 118, 72), "orange": (234, 151, 65), "green": (144, 221, 130),
    "red": (181, 81, 64), "blue": (94, 195, 220), "teal": (48, 115, 124),
}


def json_bytes(data):
    return json.dumps(data, separators=(",", ":"), ensure_ascii=False).encode() + b"\n"


def png(rows):
    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))

    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 16, 16, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(b"".join(b"\0" + bytes(v for pixel in row for v in pixel)
                                                   for row in rows), 9))
            + chunk(b"IEND", b""))


def sprite(draw):
    rows = [[(0, 0, 0, 0) for _ in range(16)] for _ in range(16)]

    def rect(x, y, width, height, color):
        pixel = (*COLORS[color], 255)
        for row in rows[y:y + height]:
            row[x:x + width] = [pixel] * width

    draw(rect)
    return png(rows)


def chassis(rect):
    rect(0, 0, 16, 16, "shadow")
    rect(0, 0, 16, 1, "rim")
    rect(0, 1, 1, 14, "bevel")
    rect(1, 1, 14, 14, "frame")
    rect(2, 2, 12, 12, "bevel")
    rect(3, 3, 10, 10, "panel")
    for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
        rect(x, y, 1, 1, "white")


def machine_face(name, face):
    def draw(rect):
        chassis(rect)
        if face != "front":
            rect(6, 5, 4, 6, "shadow")
            rect(7, 7, 2, 2, "copper")
            return
        if name.startswith("machine_connector"):
            rect(4, 4, 8, 8, "shadow")
            rect(5, 5, 6, 3, "copper")
            rect(6, 9, 4, 2, "green" if name.endswith("_on") else "red")
        elif name == "lithium_battery":
            rect(4, 4, 8, 8, "shadow")
            for x in (5, 8, 11):
                rect(x, 6, 1, 4, "blue")
                rect(x, 5, 1, 1, "white")
        elif name == "reactor_core":
            rect(5, 4, 6, 8, "teal")
            rect(6, 5, 4, 6, "blue")
            rect(7, 6, 2, 4, "white")
            rect(3, 7, 2, 2, "copper")
            rect(11, 7, 2, 2, "copper")
        else:
            rect(4, 5, 8, 7, "shadow")
            rect(5, 6, 6, 2, "copper")
            rect(6, 9, 4, 2, "orange")
    return sprite(draw)


def water_cell(rect):
    rect(5, 2, 6, 2, "rim")
    rect(4, 4, 8, 9, "shadow")
    rect(5, 5, 6, 7, "teal")
    rect(6, 6, 4, 5, "blue")
    rect(6, 6, 1, 3, "white")
    rect(5, 13, 6, 1, "copper")


def overlay():
    output = {}
    textures = set()
    for name in ("generator", "lithium_battery", "machine_connector", "machine_connector_on", "reactor_core"):
        model = f"dunerealms:block/tekkit/{name}"
        output[f"{ASSETS}items/tekkit/{name}.json"] = json_bytes({
            "model": {"type": "minecraft:model", "model": model}
        })
        layers = {face: f"{model}_{face}" for face in ("front", "side")}
        for face, texture in layers.items():
            output[f"{ASSETS}textures/{texture.split(':', 1)[1]}.png"] = machine_face(name, face)
            textures.add(texture)
        block = {"particle": layers["side"], "north": layers["front"]}
        block.update({side: layers["side"] for side in ("south", "east", "west", "up", "down")})
        output[f"{ASSETS}models/block/tekkit/{name}.json"] = json_bytes({
            "parent": "minecraft:block/cube", "ambientocclusion": False, "textures": block
        })
    cell = "heavy_water_power_cell"
    model = f"dunerealms:item/tekkit/{cell}"
    output[f"{ASSETS}items/tekkit/{cell}.json"] = json_bytes({"model": {"type": "minecraft:model", "model": model}})
    output[f"{ASSETS}models/item/tekkit/{cell}.json"] = json_bytes({
        "parent": "minecraft:item/generated", "textures": {"layer0": model}
    })
    output[f"{ASSETS}textures/item/tekkit/{cell}.png"] = sprite(water_cell)
    textures.add(model)
    return output, textures


def build(base, output, commit):
    raw = base.read_bytes()
    if hashlib.sha256(raw).hexdigest() != BASE_SHA256:
        raise ValueError("Current Java pack checksum differs")
    if len(commit) != 40 or any(c not in "0123456789abcdef" for c in commit):
        raise ValueError("Expected the full source commit")
    with ZipFile(base) as archive:
        files = {name: archive.read(name) for name in archive.namelist() if not name.endswith("/")}
    updates, textures = overlay()
    if files.keys() & updates.keys():
        raise ValueError("New machine assets already exist in the baseline")
    for name in ("assets/minecraft/atlases/items.json", "assets/minecraft/atlases/blocks.json"):
        atlas = json.loads(files[name])
        sprites = {row.get("resource") for row in atlas["sources"]}
        atlas["sources"].extend({"type": "single", "resource": item} for item in sorted(textures - sprites))
        updates[name] = json_bytes(atlas)
    files.update(updates)
    output.mkdir(parents=True, exist_ok=True)
    pack = output / f"DuneRealms-Network-{commit}.zip"
    with ZipFile(pack, "x", ZIP_DEFLATED) as archive:
        for name, data in sorted(files.items()):
            archive.writestr(ZipInfo(name), data, compress_type=ZIP_DEFLATED)
    payload = pack.read_bytes()
    (output / "proof.json").write_bytes(json_bytes({
        "file": pack.name, "packId": PACK_ID, "sourceCommit": commit, "baselineSha256": BASE_SHA256,
        "sha1": hashlib.sha1(payload).hexdigest(), "sha256": hashlib.sha256(payload).hexdigest(),
        "assets": sorted(updates)
    }))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--commit", required=True)
    build(**vars(parser.parse_args()))
