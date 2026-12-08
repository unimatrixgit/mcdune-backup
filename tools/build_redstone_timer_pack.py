"""Build the timer's additive resource assets and a strict Java preview."""
import argparse
import hashlib
import json
from pathlib import Path
import uuid

import build_regional_art as java
from build_regional_bedrock import archive, enc

FRONT = "assets/dunerealms/textures/block/redstone_timer_front.png"
ITEMS = ("redstone_timer", "redstone_timer_active")
ATLAS = "assets/minecraft/atlases/items.json"
ASSETS = {FRONT, ATLAS} | {
    path for name in ITEMS
    for path in (f"assets/dunerealms/items/{name}.json", f"assets/dunerealms/models/item/{name}.json")
}
BEDROCK_PACK = "DuneRealms-Redstone-Timer-v1.mcpack"
BEDROCK_MAPPING = "dunerealms-redstone-timer-v2.json"


def build(overlay, output, base=None, vanilla=None, menu=None):
    records = {p.relative_to(overlay).as_posix(): p.read_bytes()
               for p in overlay.rglob("*") if p.is_file()}
    if set(records) != ASSETS:
        raise ValueError("Unexpected timer asset paths")
    image = records[FRONT]
    if image[:8] != b"\x89PNG\r\n\x1a\n" or image[16:24] != bytes.fromhex("0000002000000020"):
        raise ValueError("Expected the 32×32 timer face")
    sprites = {row["resource"] for row in json.loads(records[ATLAS])["sources"]}
    for name in ITEMS:
        if json.loads(records[f"assets/dunerealms/items/{name}.json"])["model"]["model"] != f"dunerealms:item/{name}":
            raise ValueError("Unexpected timer model reference")
        model = json.loads(records[f"assets/dunerealms/models/item/{name}.json"])
        if set(model["textures"].values()) - sprites:
            raise ValueError("A timer face is missing from the item atlas")

    output.mkdir(parents=True, exist_ok=True)
    pack_id = "https://www.dunerealms.com/packs/redstone-timer/v1"
    atlas = {"resource_pack_name": "dunerealms_redstone_timer", "texture_name": "atlas.items",
             "texture_data": {"dr_redstone_timer": {"textures": "textures/items/redstone_timer"}}}
    pack = {"format_version": 2, "header": {
        "name": "DuneRealms Redstone Timer", "description": "Redstone Timer inventory art",
        "uuid": str(uuid.uuid5(uuid.NAMESPACE_URL, pack_id)), "version": [1, 0, 0],
        "min_engine_version": [1, 21, 0]},
        "modules": [{"type": "resources", "uuid": str(uuid.uuid5(uuid.NAMESPACE_URL, pack_id + "/resources")),
                     "version": [1, 0, 0]}]}
    data = {"textures/items/redstone_timer.png": image,
            "textures/item_texture.json": enc(atlas), "manifest.json": enc(pack)}
    (output / BEDROCK_PACK).write_bytes(archive(data))
    mapping = {"format_version": 2, "items": {"minecraft:lectern": [{
        "type": "definition", "model": "dunerealms:redstone_timer",
        "bedrock_identifier": "dunerealms:dr_redstone_timer", "display_name": "Redstone Timer",
        "bedrock_options": {"icon": "dr_redstone_timer", "allow_offhand": True,
                            "creative_category": "items"}
    }]}}
    (output / BEDROCK_MAPPING).write_bytes(enc(mapping))
    (output / "java-allowlist.json").write_bytes(enc({"paths": {
        name: hashlib.sha256(raw).hexdigest() for name, raw in records.items()
    }}))
    if base:
        if not vanilla:
            raise ValueError("The exact Minecraft client is required for Java model closure")
        proof = java.build(base, overlay, output / "network-timer.zip", ASSETS, vanilla_path=vanilla,
                           menu_base=menu, menu_output=(output / "menus-timer.jar") if menu else None,
                           expected_base_sha1=hashlib.sha1(base.read_bytes()).hexdigest())
        (output / "java-proof.json").write_bytes(enc(proof))


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("overlay", type=Path)
    cli.add_argument("output", type=Path)
    cli.add_argument("--base", type=Path)
    cli.add_argument("--vanilla", type=Path)
    cli.add_argument("--menu", type=Path)
    build(**vars(cli.parse_args()))
