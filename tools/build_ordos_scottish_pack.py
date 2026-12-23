"""Build the Ordos item art over the verified live Java pack."""
import argparse
import hashlib
import json
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

BASE_SHA256 = "60603f13d28a4e2ca20c819490f1c29e734a73b84812d4fdc40b8ea0105d3c0f"
PACK_ID = "c24c7cf5-a292-539d-971f-a96d8b838162"
ROOT = Path(__file__).resolve().parents[1]
COOKBOOK = ROOT / "network/content-assets/cookbook/regional-cooking.json"
OVERLAY = ROOT / "network/resource-pack/coffee/overlay"
IDS = (
    "scottish_turnip_seeds", "scottish_turnip", "ordos_haggis", "ordos_mashed_potatoes",
    "ordos_mashed_neeps", "ordos_rumbledethumps", "ordos_venison_stovies", "ordos_cullen_skink",
    "ordos_scottish_fishcakes", "ordos_fish_and_chips", "ordos_scottish_whisky", "ordos_scotch_ale",
    "ordos_amber_soda", "ordos_scottish_shortbread", "ordos_cranachan", "ordos_clootie_dumpling",
    "ordos_scottish_tablet", "ordos_scottish_oatcakes", "ordos_selkirk_bannock",
)


def build(base, output, commit):
    if len(commit) != 40 or any(char not in "0123456789abcdef" for char in commit):
        raise ValueError("Expected the full source commit")
    if hashlib.sha256(base.read_bytes()).hexdigest() != BASE_SHA256:
        raise ValueError("Live Java baseline checksum differs")
    catalogue = json.loads(COOKBOOK.read_text(encoding="utf-8"))
    rows = {row["id"]: row for row in catalogue["items"]}
    with ZipFile(base) as archive:
        files = {name: archive.read(name) for name in archive.namelist() if not name.endswith("/")}
    assets = {}
    for item in IDS:
        key = f"cooking/{item}"
        if rows[item]["model"] != f"dunerealms:{key}" or rows[item]["productionWorlds"] != ["sigma_draconis_iv"]:
            raise ValueError(f"Unexpected Ordos item: {item}")
        item_path = f"assets/dunerealms/items/{key}.json"
        model_path = f"assets/dunerealms/models/item/{key}.json"
        texture_path = f"assets/dunerealms/textures/item/{key}.png"
        definition, model, image = [(OVERLAY / path).read_bytes() for path in (item_path, model_path, texture_path)]
        if (json.loads(definition)["model"]["model"] != f"dunerealms:item/{key}"
                or json.loads(model)["textures"]["layer0"] != f"dunerealms:item/{key}"
                or image[:8] != b"\x89PNG\r\n\x1a\n" or image[16:24] != bytes.fromhex("0000001000000010")):
            raise ValueError(f"Invalid Ordos item artwork: {item}")
        assets.update({item_path: definition, model_path: model, texture_path: image})
    if files.keys() & assets.keys():
        raise ValueError("Ordos artwork overlaps an existing network asset")

    output.mkdir(parents=True, exist_ok=True)
    pack = output / f"DuneRealms-Network-{commit}.zip"
    with ZipFile(pack, "x", ZIP_DEFLATED) as archive:
        for name, data in sorted((files | assets).items()):
            archive.writestr(ZipInfo(name), data, compress_type=ZIP_DEFLATED)
    payload = pack.read_bytes()
    receipt = {"sourceCommit": commit, "baselineSha256": BASE_SHA256, "file": pack.name,
               "packId": PACK_ID, "sha256": hashlib.sha256(payload).hexdigest(),
               "sha1": hashlib.sha1(payload).hexdigest(), "assets": sorted(assets), "itemIds": IDS}
    (output / "proof.json").write_text(json.dumps(receipt, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--commit", required=True)
    build(**vars(parser.parse_args()))
