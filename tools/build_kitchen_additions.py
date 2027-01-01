"""Build the kitchen-additions Java overlay: fuel items, Dough Maker and the other new kitchen items.

Every file is generated, so the committed overlay can be compared with a fresh build. Merge the overlay into the
next central pack version; never replace a pinned public pack URL.
"""
import json
import sys
from pathlib import Path

import dough_maker_art
import fuel_item_art
import kitchen_icon_art

REPO = Path(__file__).resolve().parents[1]
WORKSHOPS = REPO / "network/resource-pack/food-workshops/overlay"
ASSETS = "assets/dunerealms"


def dough_maker_files():
    files = dict(dough_maker_art.build(WORKSHOPS))
    mill = json.loads((WORKSHOPS / f"{ASSETS}/models/item/cooking/flour_mill.json").read_text())
    text = json.dumps(mill, indent=2).replace("flour_mill", "dough_maker") + "\n"
    files[f"{ASSETS}/models/item/cooking/dough_maker.json"] = text.encode()
    files[f"{ASSETS}/items/cooking/dough_maker.json"] = (
        '{\n  "model": {\n    "type": "minecraft:model",\n    "model": "dunerealms:item/cooking/dough_maker"\n  }\n}\n').encode()
    return files


def build():
    files = {}
    files.update(fuel_item_art.files())
    files.update(dough_maker_files())
    files.update(kitchen_icon_art.files())
    return files


if __name__ == "__main__":
    out = Path(sys.argv[1])
    for name, data in sorted(build().items()):
        target = out / name
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(data)
        print(name)
