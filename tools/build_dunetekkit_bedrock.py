"""Build the additive Bedrock item icons and Geyser mappings for DuneTekkit."""

import argparse
from pathlib import Path
from uuid import NAMESPACE_URL, uuid5

from build_regional_bedrock import Assets, archive, enc, material, read, sha

RING_WORLDS = {
    "arrakis": "Arrakis",
    "caladan": "Caladan",
    "giedi_prime": "Giedi Prime",
    "kaitain": "Kaitain",
    "sigma_draconis_iv": "Ordos",
    "salusa_secundus": "Salusa Secundus",
}


def build(cookbook, roots, existing, output, source_commit):
    rows = [row for row in read(cookbook)["machineRecipes"] if row.get("model", "").startswith("dunerealms:tekkit/")]
    cookers = {"electric_furnace", "electric_blast_furnace", "electric_smoker"}
    rows.extend({**row, "model": row["model"] + "_lit"} for row in tuple(rows) if row.get("id") in cookers)
    pack_version = [1, 1, 1] if any(row.get("id") in cookers for row in rows) else [1, 0, 0]
    rows.extend({"model": "dunerealms:tekkit/voidring_" + world, "material": "amethyst_shard",
                 "name": label + " Voidring"} for world, label in RING_WORLDS.items())
    pairs = set()
    identifiers = set()
    for path in existing:
        for carrier, definitions in read(path)["items"].items():
            for definition in definitions:
                pairs.add((carrier, definition.get("model")))
                if definition.get("bedrock_identifier"):
                    identifiers.add(definition["bedrock_identifier"])

    if not rows:
        raise ValueError("No DuneTekkit items found")
    assets = Assets(roots)
    mapping = {"format_version": 2, "items": {}}
    textures = {}
    files = {}
    names = []
    for row in sorted(rows, key=lambda row: row["model"]):
        model = row["model"]
        carrier = material(row["material"])
        key = "dr_tekkit_" + model.rsplit("/", 1)[1]
        identifier = "dunerealms:" + key
        pair = (carrier, model)
        if pair in pairs or identifier in identifiers:
            raise ValueError(f"Existing Bedrock mapping collides with {pair} / {identifier}")
        pairs.add(pair)
        identifiers.add(identifier)
        png, _ = assets.model_texture(model, ("layer0", "north", "front", "side", "all", "particle"))
        path = "textures/items/tekkit/" + key
        files[path + ".png"] = png
        textures[key] = {"textures": path}
        mapping["items"].setdefault(carrier, []).append({
            "type": "definition", "model": model, "bedrock_identifier": identifier,
            "display_name": row["name"], "bedrock_options": {"icon": key, "allow_offhand": True},
        })
        names.append(f"item.{identifier}.name={row['name']}")

    identity = "https://www.dunerealms.com/packs/dunetekkit/bedrock/v1"
    files["manifest.json"] = enc({
        "format_version": 2,
        "header": {
            "name": "DuneTekkit", "description": "DuneTekkit item artwork",
            "uuid": str(uuid5(NAMESPACE_URL, identity)), "version": pack_version, "min_engine_version": [1, 21, 0],
        },
        "modules": [{"type": "resources", "uuid": str(uuid5(NAMESPACE_URL, identity + "/resources")),
                     "version": pack_version}],
    })
    files["textures/item_texture.json"] = enc({
        "resource_pack_name": "dunetekkit", "texture_name": "atlas.items", "texture_data": textures,
    })
    files["texts/en_US.lang"] = ("\n".join(names) + "\n").encode()
    files["pack_icon.png"] = files["textures/items/tekkit/dr_tekkit_voidring_universal.png"]
    pack = archive(files)
    mappings = enc(mapping)
    output.mkdir(parents=True, exist_ok=True)
    (output / "DuneTekkit-v1.mcpack").write_bytes(pack)
    (output / "dunetekkit-v2.json").write_bytes(mappings)
    (output / "manifest-proof.json").write_bytes(enc({
        "sourceCommit": source_commit, "itemDefinitions": len(rows),
        "packSha256": sha(pack), "mappingSha256": sha(mappings), "sourceAssets": assets.used,
    }))


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--cookbook", required=True, type=Path)
    cli.add_argument("--assets", required=True, action="append", type=Path)
    cli.add_argument("--existing", action="append", default=[], type=Path)
    cli.add_argument("--output", required=True, type=Path)
    cli.add_argument("--source-commit", required=True)
    args = cli.parse_args()
    build(args.cookbook, args.assets, args.existing, args.output, args.source_commit)
