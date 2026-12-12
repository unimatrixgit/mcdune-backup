"""Build the Java overlay for regional crops: crop models, textures and item definitions.

Regional crops are real blocks (plugin: RegionalCrops/CropCatalog). Every crop is one reserved, unattached tripwire
state listed in regional-crop-blocks/crop-states.json, so no vanilla plant (stems, saplings, propagules, wheat, berry
bushes) is re-skinned and genuine tripwire keeps its own models."""

import argparse
import json
from pathlib import Path

import crop_growth_art

CROPS = ("tomato", "lettuce", "cabbage", "white_grapes", "red_grapes")
TOPS = ("tomato", "white_grapes", "red_grapes")
SIDES = ("north", "east", "south", "west")
BLOCK_ATLAS = "assets/minecraft/atlases/blocks.json"
MODEL_ROOT = "assets/dunerealms/models/block/crops"
STATE_ROOT = "assets/minecraft/blockstates"
SEED_CROPS = ("red_grapes", "witloof", "lettuce", "cabbage")
GRAPES = ("white_grapes", "red_grapes")
COMPACT = {"brussels_sprouts": 0, "tomato": 8}
COMPACT_LEVELS = 5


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
    textures = {"particle": "#leaves", "leaves": f"dunerealms:block/crops/{crop}_leaves",
                "wood": f"dunerealms:block/crops/{crop}_wood", "fruit": f"dunerealms:block/crops/{crop}_3"}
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


SPEC = Path(__file__).resolve().parents[1] / "network/resource-pack/regional-crop-blocks/crop-states.json"
# Native tripwire model and rotation for each north/east/south/west connection mask.
NATIVE_SHAPES = (("ns", 0), ("n", 0), ("n", 90), ("ne", 0), ("n", 180), ("ns", 0), ("ne", 90), ("nse", 0),
                 ("n", 270), ("ne", 270), ("ns", 90), ("nse", 270), ("ne", 180), ("nse", 180), ("nse", 90), ("nsew", 0))


def crop_codes(spec=None):
    """Model of every reserved state code 1.., in table order."""
    spec = json.loads(SPEC.read_text(encoding="utf-8")) if spec is None else spec
    codes = {}
    for entry in spec["crops"]:
        for model in entry["models"]:
            codes[len(codes) + 1] = (entry["id"], model)
    if len(codes) > 63:
        raise ValueError("Too many reserved crop states")
    return codes


def tripwire_states(spec=None):
    """All 128 tripwire states with explicit keys. Crops take code = mask | powered << 4 | disarmed << 5."""
    codes = crop_codes(spec)
    variants = {}
    for attached in (False, True):
        for disarmed in (False, True):
            for powered in (False, True):
                for mask, (shape, rotation) in enumerate(NATIVE_SHAPES):
                    sides = {side: bool(mask & (1 << bit)) for bit, side in enumerate(SIDES)}
                    properties = dict(attached=attached, disarmed=disarmed, powered=powered, **sides)
                    key = ",".join(f"{prop}={str(value).lower()}" for prop, value in sorted(properties.items()))
                    code = mask | (16 if powered else 0) | (32 if disarmed else 0)
                    if not attached and code in codes:
                        variants[key] = {"model": codes[code][1]}
                    else:
                        prefix = "tripwire_attached_" if attached else "tripwire_"
                        variants[key] = {"model": f"minecraft:block/{prefix}{shape}"}
                        if rotation:
                            variants[key]["y"] = rotation
    return {"variants": variants}


def block_states():
    return {f"{STATE_ROOT}/tripwire.json": tripwire_states()}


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
    for stage in range(4):
        name = f"witloof_{stage}"
        texture = "dunerealms:block/crops/witloof" if stage == 3 else f"dunerealms:block/crops/{name}"
        overlay[f"{MODEL_ROOT}/{name}.json"] = {
            "ambientocclusion": False,
            "textures": {"plant": texture, "particle": texture},
            "elements": cross("#plant", 0, 16, 0.8),
        }
        witloof.append(f"dunerealms:block/crops/{name}")
    for stage in range(4):
        name = f"brussels_sprouts_{stage}"
        overlay[f"{MODEL_ROOT}/{name}.json"] = {
            "ambientocclusion": False,
            "textures": {"plant": f"dunerealms:block/crops/{name}", "particle": f"dunerealms:block/crops/{name}"},
            "elements": cross("#plant", 0, 16, 0.8),
        }
        witloof.append(f"dunerealms:block/crops/{name}")
    for crop in COMPACT:
        for age, (sprite, height, inset) in enumerate(((0, 5, 5), (1, 8, 3.5), (2, 10, 2.5), (2, 13, 1.4), (3, 14, 0.8))):
            texture = f"dunerealms:block/crops/{crop}_{sprite}"
            overlay[f"{MODEL_ROOT}/{crop}_compact_{age}.json"] = {
                "ambientocclusion": False,
                "textures": {"plant": texture, "particle": texture},
                "elements": cross("#plant", 0, height, inset),
            }
    overlay.update(block_states())
    return stages + grown + bare + witloof, overlay


def build(client=None, output=None, asset_roots=None):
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
    pngs.update(crop_growth_art.growth_pngs())
    seed_art = repo / "network/resource-pack/regional-crop-blocks/overlay"
    for crop in (*SEED_CROPS, *COMPACT, "white_grapes"):
        texture = f"assets/dunerealms/textures/item/cooking/{crop}_seeds.png"
        pngs[texture] = (seed_art / texture).read_bytes()
    # Cuboid item models use the block atlas so the vine fruit, wood and leaves share one atlas.
    overlay[BLOCK_ATLAS] = {"sources": [
        {"type": "single", "resource": f"dunerealms:block/crops/{crop}_{stage}"}
        for crop in CROPS for stage in range(4)
    ] + [{"type": "single", "resource": "dunerealms:block/crops/witloof"}] + [
        {"type": "single", "resource": f"dunerealms:block/crops/{crop}_{part}"}
        for crop in GRAPES for part in ("leaves", "wood")]
        + [{"type": "single", "resource": f"dunerealms:block/crops/witloof_{stage}"} for stage in range(3)]
        + [{"type": "single", "resource": f"dunerealms:block/crops/brussels_sprouts_{stage}"} for stage in range(4)]}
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
    parser.add_argument("output", type=Path)
    parser.add_argument("--states-only", action="store_true",
                        help="write only the reserved tripwire blockstate, leaving every other overlay file alone")
    args = parser.parse_args()
    if args.states_only:
        for name, content in block_states().items():
            target = args.output / name
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_text(json.dumps(content, indent=2) + "\n", encoding="utf-8", newline="\n")
            print(name)
        raise SystemExit(0)
    for path in sorted(build(output=args.output)):
        print(path)
