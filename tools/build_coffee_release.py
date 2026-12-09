"""Build the additive coffee and seafood release assets."""
import argparse
import hashlib
import json
from pathlib import Path
import uuid

import build_regional_art as java
from build_regional_bedrock import Assets, archive, components, enc


def build(root, base, vanilla, output, source):
    cat = json.loads((root / "network/content-assets/cookbook/regional-cooking.json").read_bytes())
    overlay = root / "network/resource-pack/coffee/overlay"
    output.mkdir(parents=True, exist_ok=True)
    records = {p.relative_to(overlay).as_posix(): hashlib.sha256(p.read_bytes()).hexdigest()
               for p in overlay.rglob("*") if p.is_file()}
    manifest = output / "java-allowlist.json"
    manifest.write_bytes(enc({"paths": records}))
    java_proof = java.build(base, overlay, output / "network-coffee.zip", set(records), vanilla_path=vanilla,
                            expected_base_sha1="a902dfc27a2f595fb0b2917b52b00fefbbf85d87", expected_overlay_hashes=records)
    (output / "java-proof.json").write_bytes(enc(java_proof))
    assets = Assets([overlay])
    rows = [r for r in cat["items"] if f"assets/dunerealms/items/cooking/{r['id']}.json" in records]
    if len(rows) != len({r["model"] for r in rows}) or len(rows) != 104:
        raise ValueError("Unexpected coffee and seafood item models")
    for row in list(rows):
        if row["id"] in {"rock_lobster", "coastal_shrimp", "reef_oysters"}:
            premium = row["id"] + "_caladan_premium"
            rows.append(dict(row, id=premium, name=row["name"] + " (Caladan)",
                             model="dunerealms:cooking/" + premium, kind="produce",
                             nutrition=3, saturation=4))
    for age in range(3):
        rows.append(dict(id=f"coffee_pod_{age}", name=f"Coffee Pods (Stage {age})",
                         material="cocoa_beans", model=f"dunerealms:coffee/pod_{age}", kind="resource"))
    pack = {}
    mapping = {"format_version": 2, "items": {}}
    atlas = {}
    for row in rows:
        id = row["id"]
        carrier = "minecraft:" + row["material"]
        sprite, _ = assets.model_texture(row["model"])
        icon = "dr_coffee_seafood_" + id
        path = "textures/items/coffee_seafood/" + id
        pack[path + ".png"] = sprite
        atlas[icon] = {"textures": path}
        food = components(row)
        if id.endswith("_caladan_premium"):
            food["minecraft:food"] = {"nutrition": 3, "saturation": 4, "can_always_eat": True}
        mapping["items"].setdefault(carrier, []).append({
            "type": "definition", "model": row["model"], "bedrock_identifier": "dunerealms:" + icon,
            "display_name": row["name"], "bedrock_options": {"icon": icon, "allow_offhand": True,
                "creative_category": "items"}, "components": food,
        })
    identity = "https://www.dunerealms.com/packs/coffee-and-seafood/v1"
    pack["manifest.json"] = enc({"format_version": 2, "header": {
        "name": "DuneRealms Coffee & Seafood", "description": "Regional coffee and fishing items",
        "uuid": str(uuid.uuid5(uuid.NAMESPACE_URL, identity)), "version": [1, 0, 0],
        "min_engine_version": [1, 21, 0]},
        "modules": [{"type": "resources", "uuid": str(uuid.uuid5(uuid.NAMESPACE_URL, identity + "/resources")),
                     "version": [1, 0, 0]}]})
    pack["textures/item_texture.json"] = enc({"resource_pack_name": "dunerealms_coffee_seafood",
        "texture_name": "atlas.items", "texture_data": atlas})
    (output / "DuneRealms-Coffee-Seafood-v1.mcpack").write_bytes(archive(pack))
    (output / "dunerealms-coffee-seafood-v2.json").write_bytes(enc(mapping))
    worldgen = root / "network/worldgen/coffee-cherry-support"
    (output / "dunerealms-coffee-cherry-support.zip").write_bytes(archive({
        p.relative_to(worldgen).as_posix(): p.read_bytes() for p in worldgen.rglob("*") if p.is_file()}))
    (output / "SOURCE_COMMIT").write_text(source + "\n", encoding="ascii", newline="\n")
    print(f"{len(rows)} Bedrock item definitions and {len(records)} Java overlay files")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("root", "base", "vanilla", "output"):
        parser.add_argument(name, type=Path)
    parser.add_argument("source")
    args = parser.parse_args()
    build(args.root, args.base, args.vanilla, args.output, args.source)
