"""Append the reviewed worm-release artwork to the current network pack."""
import argparse
import hashlib
import json
from pathlib import Path
import struct
import uuid
from zipfile import ZipFile, ZipInfo

from plugin_wild_update import digest, write_archive

BASELINE = "27a415999a6604eca78aee1abee0791f4c550a95323ccff524de261075d4aa57"
ROOT = "assets/dunerealms"
MODELS = {
    "spice_refined_smuggled": "Refined smuggled spice",
    "spice_polluted_refined_smuggled": "Contaminated smuggled spice",
}


def encode(content):
    return (json.dumps(content, ensure_ascii=False, indent=2) + "\n").encode()


def reviewed_entries(generated):
    entries = {}
    for model in MODELS:
        item, geometry, texture = (
            f"{ROOT}/items/{model}.json",
            f"{ROOT}/models/item/{model}.json",
            f"{ROOT}/textures/item/{model}.png",
        )
        for path in (item, geometry, texture):
            entries[path] = (generated / path).read_bytes()
        if json.loads(entries[item]) != {"model": {"type": "minecraft:model",
                "model": f"dunerealms:item/{model}"}}:
            raise ValueError(f"Unclosed item model: {item}")
        if json.loads(entries[geometry]) != {
                "parent": "minecraft:item/generated",
                "textures": {"layer0": f"dunerealms:item/{model}"},
        }:
            raise ValueError(f"Unclosed model geometry: {geometry}")
        png = entries[texture]
        if png[:16] != b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR" or not all(struct.unpack(">II", png[16:24])):
            raise ValueError(f"Invalid PNG: {texture}")
    return entries


def append(base, destination, entries):
    with ZipFile(base) as original:
        names = original.namelist()
        if len(set(names)) != len(names) or set(names) & entries.keys():
            raise ValueError("Duplicate or unexpected existing artwork entry")
        with ZipFile(destination, "x") as archive:
            for info in original.infolist():
                archive.writestr(info, original.read(info))
            for name, value in sorted(entries.items()):
                info = ZipInfo(name)
                info.create_system = 0
                archive.writestr(info, value)


def bedrock(entries, output):
    models, textures, files, names = [], {}, {}, []
    for model, label in MODELS.items():
        key = "dr_" + model
        identifier = "dunerealms:" + model
        models.append({
            "type": "definition", "model": identifier, "bedrock_identifier": identifier,
            "display_name": label, "bedrock_options": {"icon": key, "creative_category": "items"},
        })
        texture = "textures/items/" + model
        textures[key] = {"textures": texture}
        files[texture + ".png"] = entries[f"{ROOT}/textures/item/{model}.png"]
        names.append(f"item.{identifier}.name={label}")
    url = "https://www.dunerealms.com/packs/worm-spice/bedrock/v1"
    files["manifest.json"] = encode({
        "format_version": 2,
        "header": {
            "name": "DuneRealms Arrakis Spice", "description": "Refined Arrakis spice artwork",
            "uuid": str(uuid.uuid5(uuid.NAMESPACE_URL, url)),
            "version": [1, 0, 0], "min_engine_version": [1, 21, 0],
        },
        "modules": [{"type": "resources", "uuid": str(uuid.uuid5(uuid.NAMESPACE_URL, url + "/resources")),
                     "version": [1, 0, 0]}],
    })
    files["textures/item_texture.json"] = encode({"resource_pack_name": "dunerealms_worm_spice",
                                                  "texture_name": "atlas.items", "texture_data": textures})
    files["texts/en_US.lang"] = ("\n".join(names) + "\n").encode()
    files["pack_icon.png"] = entries[f"{ROOT}/textures/item/spice_refined_smuggled.png"]
    pack = write_archive(files)
    mappings = encode({"format_version": 2, "items": {"minecraft:orange_dye": models}})
    (output / "DuneRealms-Worm-Spice-Bedrock-v1.mcpack").write_bytes(pack)
    (output / "dunerealms-worm-spice-v2.json").write_bytes(mappings)
    return {"packSha256": digest(pack), "mappingSha256": digest(mappings)}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("baseline", type=Path)
    parser.add_argument("generated", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--menu-baseline", type=Path)
    args = parser.parse_args()
    if digest(args.baseline.read_bytes()) != BASELINE:
        raise ValueError("Unexpected network baseline")
    args.output.mkdir(parents=True, exist_ok=True)
    entries = reviewed_entries(args.generated)
    path = args.output / "network-worm-spice.zip"
    append(args.baseline, path, entries)
    if args.menu_baseline:
        append(args.menu_baseline, args.output / "menus-worm-spice.jar",
               {"menu-art/pack/" + path: data for path, data in entries.items()})
    data = path.read_bytes()
    proof = {
        "javaSha256": digest(data), "javaSha1": hashlib.sha1(data).hexdigest(),
        "addedRawEntries": {name: digest(raw) for name, raw in entries.items()},
        "bedrock": bedrock(entries, args.output),
    }
    (args.output / "worm-artwork-proof.json").write_bytes(encode(proof))


if __name__ == "__main__":
    main()
