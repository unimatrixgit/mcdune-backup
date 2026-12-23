"""Produce the additive Bedrock food item mapping from the Caladan catalogue."""

import argparse
from pathlib import Path
from uuid import NAMESPACE_URL, uuid5

from build_regional_bedrock import archive, components, enc, material, read

IDS = {
    "witloof", "witloof_seeds", "witloof_ham_cheese", "witloof_soup", "caladan_roasted_malt",
    "caladan_dark_beer", "caladan_beef_stew_fries", "caladan_beef_stew_mash",
}


def build(source, destination):
    rows = read(source / "network/content-assets/cookbook/regional-cooking.json")["items"]
    sprites = source / "network/resource-pack/caladan-witloof/overlay/assets/dunerealms/textures/item/cooking"
    records = {row["id"]: row for row in rows if row["id"] in IDS}
    if set(records) != IDS:
        raise ValueError("Incomplete Caladan food catalogue")
    packs = {}
    definitions = {}
    atlas = {}
    for identifier, row in sorted(records.items()):
        model = f"dunerealms:cooking/{identifier}"
        if row["model"] != model or row["world"] != "caladan":
            raise ValueError("Unexpected Caladan item identity: " + identifier)
        icon = "dr_caladan_" + identifier
        path = f"textures/items/caladan/{identifier}"
        packs[path + ".png"] = (sprites / (identifier + ".png")).read_bytes()
        atlas[icon] = {"textures": path}
        definitions.setdefault(material(row["material"]), []).append({
            "type": "definition", "model": model, "bedrock_identifier": "dunerealms:caladan_" + identifier,
            "display_name": row["name"], "bedrock_options": {"icon": icon, "creative_category": "items"},
            "components": components(row),
        })
    packs["textures/item_texture.json"] = enc({
        "resource_pack_name": "dunerealms_caladan_foods", "texture_name": "atlas.items", "texture_data": atlas,
    })
    namespace = "https://www.dunerealms.com/packs/caladan-foods/bedrock/v1"
    packs["manifest.json"] = enc({
        "format_version": 2,
        "header": {"name": "DuneRealms Caladan Foods", "description": "Caladan food and seed sprites",
                   "uuid": str(uuid5(NAMESPACE_URL, namespace)), "version": [1, 0, 0], "min_engine_version": [1, 21, 0]},
        "modules": [{"type": "resources", "uuid": str(uuid5(NAMESPACE_URL, namespace + "/resources")),
                     "version": [1, 0, 0]}],
    })
    destination.mkdir(parents=True, exist_ok=True)
    (destination / "DuneRealms-Caladan-Foods-Bedrock-v1.mcpack").write_bytes(archive(packs))
    (destination / "dunerealms-caladan-foods-v2.json").write_bytes(enc({"format_version": 2, "items": definitions}))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("destination", type=Path)
    args = parser.parse_args()
    build(args.source,args.destination)
