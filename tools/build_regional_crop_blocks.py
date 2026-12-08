"""Build a block-only Java overlay for the regional crop stage models."""

import argparse
import json
from itertools import product
from pathlib import Path
from zipfile import ZipFile

CROPS = ("tomato", "lettuce", "cabbage", "white_grapes", "red_grapes")
TOPS = ("tomato", "white_grapes", "red_grapes")
SIDES = ("north", "east", "south", "west")
STATE_PATH = "assets/minecraft/blockstates/tripwire.json"
BLOCK_ATLAS = "assets/minecraft/atlases/blocks.json"
MODEL_ROOT = "assets/dunerealms/models/block/crops"


def cross(texture, bottom, top, inset=0.8):
    return [
        {"from": start, "to": end,
         "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": 45, "rescale": True},
         "shade": False, "faces": {face: {"uv": [0, 0, 16, 16], "texture": texture} for face in faces}}
        for start, end, faces in (
            ([inset, bottom, 8], [16-inset, top, 8], ("north", "south")),
            ([8, bottom, inset], [8, top, 16-inset], ("west", "east")),
        )
    ]


def wood(start, end):
    return {"from": start, "to": end, "faces": {
        face: {"texture": "#wood"} for face in (*SIDES, "up", "down")
    }}


def vineyard(crop, upper, fruit=True):
    textures = {"particle": "#leaves", "leaves": "minecraft:block/azalea_leaves",
                "wood": "minecraft:block/oak_log", "fruit": f"dunerealms:block/crops/{crop}_3"}
    if upper:
        elements = [wood([7, 0, 7], [9, 10, 9])]
        elements += cross("#leaves", 6, 15, 1.8)
        if fruit:
            elements += cross("#fruit", 2, 12, 0.8)
    else:
        elements = [wood([7, 0, 7], [9, 16, 9]),
                    wood([8, 12, 7.5], [14, 13, 8.5]),
                    wood([2, 10, 7.5], [8, 11, 8.5])]
        elements += cross("#leaves", 8, 14, 4)
    return {"ambientocclusion": False, "textures": textures, "elements": elements}


def models():
    stages = [f"dunerealms:block/crops/{crop}_{stage}" for crop in CROPS for stage in range(4)]
    overlay = {}
    for crop in CROPS:
        for stage in range(4):
            texture = f"dunerealms:block/crops/{crop}_{stage}"
            overlay[f"{MODEL_ROOT}/{crop}_{stage}.json"] = {
                "parent": "minecraft:block/cross",
                "ambientocclusion": False,
                "textures": {"cross": texture, "particle": texture},
            }
    for crop in CROPS[3:]:
        stages[CROPS.index(crop)*4+3] = f"dunerealms:block/crops/{crop}_stem"
        overlay[f"{MODEL_ROOT}/{crop}_stem.json"] = vineyard(crop, False)
        overlay[f"{MODEL_ROOT}/{crop}_top.json"] = vineyard(crop, True)
        overlay[f"{MODEL_ROOT}/{crop}_empty.json"] = vineyard(crop, True, False)
    overlay[f"{MODEL_ROOT}/tomato_top.json"] = {
        "parent": "minecraft:block/cross",
        "textures": {"cross": "dunerealms:block/crops/tomato_3"},
    }
    grown = [f"dunerealms:block/crops/{crop}_top" for crop in TOPS]
    bare = [f"dunerealms:block/crops/{crop}_{part}" for part in ("stem", "empty") for crop in CROPS[3:]]
    witloof = []
    for stage, height in enumerate((3, 6, 10, 15)):
        name = f"witloof_{stage}"
        texture = "dunerealms:block/crops/witloof"
        overlay[f"{MODEL_ROOT}/{name}.json"] = {
            "ambientocclusion": False,
            "textures": {"plant": texture, "particle": texture},
            "elements": cross("#plant",0,height,6-1.6*stage),
        }
        witloof.append(f"dunerealms:block/crops/{name}")
    return stages + grown + bare + witloof, overlay


def blockstates(vanilla, stages):
    result = {}
    for attached, disarmed, powered, *directions in product((False, True), repeat=7):
        state = dict(zip(("attached", "disarmed", "powered", *SIDES),
                         (attached, disarmed, powered, *directions), strict=True))
        vanilla_key = ",".join(f"{key}={str(state[key]).lower()}"
                               for key in ("attached", "east", "north", "south", "west"))
        index = 16*powered + sum(1 << bit for bit, enabled in enumerate(directions) if enabled)
        key = ",".join(f"{name}={str(value).lower()}" for name, value in sorted(state.items()))
        result[key] = {"model": stages[index]} if disarmed and not attached and index < len(stages) else vanilla[vanilla_key]
    return {"variants": result}


def build(client, output, asset_roots=None):
    stages, overlay = models()
    repo = Path(__file__).resolve().parents[1]
    roots = asset_roots or [
        repo / "network/resource-pack/regional-foods/overlay",
        repo / "network/resource-pack/caladan-witloof/overlay",
    ]
    sprites = [(f"assets/dunerealms/textures/item/crops/{crop}_{stage}.png",
                f"assets/dunerealms/textures/block/crops/{crop}_{stage}.png")
               for crop in CROPS for stage in range(4)]
    sprites.append(("assets/dunerealms/textures/item/cooking/witloof.png",
                    "assets/dunerealms/textures/block/crops/witloof.png"))
    pngs = {}
    for source, target in sprites:
        found = [(Path(root)/source).read_bytes() for root in roots if (Path(root)/source).is_file()]
        if not found or any(data != found[0] for data in found[1:]):
            raise ValueError("Missing or conflicting reviewed crop sprite: " + source)
        if not found[0].startswith(b"\x89PNG\r\n\x1a\n"):
            raise ValueError("Invalid crop PNG: " + source)
        pngs[target] = found[0]
    with ZipFile(client) as jar:
        states = json.loads(jar.read(STATE_PATH))["variants"]
    overlay[STATE_PATH] = blockstates(states, stages)
    overlay[BLOCK_ATLAS] = {"sources": [
        {"type": "single", "resource": f"dunerealms:block/crops/{crop}_{stage}"}
        for crop in CROPS for stage in range(4)
    ] + [{"type": "single", "resource": "dunerealms:block/crops/witloof"}]}
    for name, content in overlay.items():
        target = output / name
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(json.dumps(content, indent=2) + "\n", encoding="utf-8", newline="\n")
    for name, content in pngs.items():
        target = output / name
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(content)
    return set(overlay) | set(pngs)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("client", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    for path in sorted(build(args.client, args.output)):
        print(path)
