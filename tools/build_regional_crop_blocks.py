"""Build the Java overlay for regional crops: crop models, textures and item definitions.

Regional crops are real blocks (plugin: RegionalCrops/CropCatalog.carrier). Tomatoes and Brussels sprouts use
reserved, disarmed tripwire states so unmodified field crops and genuine tripwire keep their own models."""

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
# crop -> (plant block, growth property, highest value); must match CropCatalog.carrier/maxAge/migratedAge.
# No common field crop is used, so vanilla wheat, carrots, potatoes and beetroots are never re-skinned.
CARRIERS = {
    "red_grapes": ("pitcher_crop", "age", 4),
    "witloof": ("mangrove_propagule", "age", 4), "lettuce": ("torchflower_crop", "age", 1),
    "cabbage": ("acacia_sapling", "stage", 1),
}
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


def shift(elements, up=16):
    moved = []
    for element in elements:
        item = json.loads(json.dumps(element))
        item["from"][1] += up
        item["to"][1] += up
        if "rotation" in item:
            item["rotation"]["origin"][1] += up
        moved.append(item)
    return moved


def tall_models():
    """One-block models whose plant reaches into the block above (models may span -16..32)."""
    out = {}
    for crop in GRAPES:
        low = vineyard(crop, False)
        for name, top in (("tall_2", vineyard(crop, True, False)), ("tall_3", vineyard(crop, True))):
            out[f"{MODEL_ROOT}/{crop}_{name}.json"] = {
                "ambientocclusion": False, "textures": low["textures"],
                "elements": low["elements"] + shift(top["elements"])}
    out[f"{MODEL_ROOT}/empty.json"] = {
        "textures": {"particle": "dunerealms:block/crops/lettuce_3"}, "elements": []}
    return out


def model_for(crop, age, maximum, upper=False):
    """Model shown for a crop block at an age; mirrors CropCatalog.migratedAge."""
    if upper:
        return "empty"
    if maximum == 1:  # two-state plants: seedling and ripe
        return f"{crop}_3" if age == maximum else f"{crop}_0"
    if crop in GRAPES:
        if age <= 1:
            return f"{crop}_{age}"
        return f"{crop}_tall_3" if age == maximum else f"{crop}_tall_2"
    stage = 3 if age >= maximum else (age * 3) // maximum
    return f"{crop}_{stage}"


def block_states():
    states = {}
    for crop, (block, prop, maximum) in CARRIERS.items():
        variants = {}
        for value in range(maximum + 1):
            def model(upper=False, value=value, crop=crop, maximum=maximum):
                return {"model": "dunerealms:block/crops/" + model_for(crop, value, maximum, upper)}
            if block == "pitcher_crop":
                for half in ("lower", "upper"):
                    variants[f"age={value},half={half}"] = model(half == "upper")
            elif block == "mangrove_propagule":
                for hanging in ("false", "true"):
                    for stage in (0, 1):
                        for wet in ("false", "true"):
                            key = f"age={value},hanging={hanging},stage={stage},waterlogged={wet}"
                            if hanging == "true" and stage == 1 and wet == "false":
                                vine = model_for("white_grapes", value, maximum)
                                variants[key] = {"model": "dunerealms:block/crops/" + vine}
                            else:
                                variants[key] = model()
            else:
                variants[f"{prop}={value}"] = model()
        states[f"{STATE_ROOT}/{block}.json"] = {"variants": variants}
    states[f"{STATE_ROOT}/tripwire.json"] = compact_states()
    return states


def compact_states():
    # Native tripwire model and rotation for the N/E/S/W connection mask in RegionalCrops.
    native_shapes = (("ns", 0), ("n", 0), ("n", 90), ("ne", 0), ("n", 180), ("ns", 0), ("ne", 90), ("nse", 0),
                     ("n", 270), ("ne", 270), ("ns", 90), ("nse", 270), ("ne", 180), ("nse", 180), ("nse", 90), ("nsew", 0))
    reserved = {base + age: (crop, age) for crop, base in COMPACT.items() for age in range(COMPACT_LEVELS)}
    variants = {}
    for attached in (False, True):
        for disarmed in (False, True):
            for mask, (shape, rotation) in enumerate(native_shapes):
                sides = {side: bool(mask & (1 << bit)) for bit, side in enumerate(SIDES)}
                properties = dict(attached=attached, disarmed=disarmed, **sides)
                key = ",".join(f"{prop}={str(value).lower()}" for prop, value in sorted(properties.items()))
                if disarmed and not attached and mask in reserved:
                    crop, age = reserved[mask]
                    variants[key] = {"model": f"dunerealms:block/crops/{crop}_compact_{age}"}
                else:
                    prefix = "tripwire_attached_" if attached else "tripwire_"
                    variants[key] = {"model": f"minecraft:block/{prefix}{shape}"}
                    if rotation:
                        variants[key]["y"] = rotation
    return {"variants": variants}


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
    overlay.update(tall_models())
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
    for crop in (*CARRIERS, *COMPACT, "white_grapes"):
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
    args = parser.parse_args()
    for path in sorted(build(output=args.output)):
        print(path)
