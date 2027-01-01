#!/usr/bin/env python3
"""Generate the Livestock machine textures and the Milk Bottle art.

The four machines reuse the Boxing Machine frame (64x32: front on the left, sides and top on the right), recoloured per
machine, with a new front icon. The Milk Bottle is the pack's own Cream bottle recoloured to milk.
"""
import colorsys, json
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
PACK = ROOT / "network/resource-pack/livestock/overlay/assets/dunerealms"
FRAME = ROOT / "network/resource-pack/guild-freight/boxing_machine.png"
CREAM = ROOT / "network/resource-pack/cooking-beta/overlay/assets/dunerealms/textures/item/cooking/cream.png"
INK, SLATE, PALE, TEAL, ORANGE, BROWN, STEEL = (16,29,36), (35,50,57), (226,214,191), (112,237,202), (237,180,103), (166,85,44), (124,142,146)

def hue_shift(img, target_hue, sat=1.0, box=None):
    px = img.load()
    for y in range(img.height):
        for x in range(img.width):
            if box and not (box[0] <= x < box[2] and box[1] <= y < box[3]): continue
            r, g, b, a = px[x, y]
            h, s, v = colorsys.rgb_to_hsv(r/255, g/255, b/255)
            if a and s > .45 and .04 < h < .14:
                nr, ng, nb = colorsys.hsv_to_rgb(target_hue, min(1, s*sat), v)
                px[x, y] = (round(nr*255), round(ng*255), round(nb*255), a)

def clear_front(img):
    d = ImageDraw.Draw(img)
    d.rectangle([5, 5, 26, 26], fill=SLATE)
    d.rectangle([5, 24, 26, 25], fill=STEEL)
    return d

def heart(d, cx, cy, fill, ink):
    rows = ["..XX...XX..", ".XXXX.XXXX.", "XXXXXXXXXXX", "XXXXXXXXXXX", ".XXXXXXXXX.", "..XXXXXXX..", "...XXXXX...", "....XXX....", ".....X....."]
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch == "X": d.point((cx - 5 + x, cy - 4 + y), fill=fill)
    d.point((cx - 3, cy - 3), fill=(255, 220, 225)); d.point((cx - 2, cy - 3), fill=(255, 220, 225))

def breeder(img):
    d = clear_front(img)
    heart(d, 12, 13, (224, 84, 106), INK)
    heart(d, 20, 17, (240, 140, 156), INK)
    for x in range(7, 25, 3): d.line([x, 24, x + 1, 21], fill=(214, 190, 96)); d.point((x + 1, 20), fill=(240, 220, 120))

def milk(img):
    d = clear_front(img)
    d.rectangle([13, 8, 18, 10], fill=ORANGE)
    d.rectangle([14, 11, 17, 12], fill=(190, 200, 204))
    d.rectangle([11, 13, 20, 23], fill=(236, 242, 242)); d.rectangle([11, 13, 11, 23], fill=(190, 204, 208)); d.rectangle([20, 13, 20, 23], fill=(190, 204, 208))
    d.rectangle([12, 13, 19, 15], fill=(200, 216, 220))
    d.rectangle([13, 17, 15, 21], fill=(255, 255, 255))
    d.rectangle([22, 9, 23, 10], fill=TEAL); d.point((22, 12), fill=TEAL)

def butcher(img):
    d = clear_front(img)
    d.rectangle([8, 9, 21, 18], fill=(189, 198, 193)); d.rectangle([8, 9, 21, 10], fill=(232, 238, 234))
    d.rectangle([8, 17, 21, 18], fill=(104, 121, 130)); d.rectangle([11, 12, 13, 14], fill=SLATE)
    d.rectangle([21, 12, 26, 14], fill=BROWN); d.rectangle([21, 12, 26, 12], fill=(200, 120, 70))
    for x, y in ((10, 22), (14, 21), (18, 22)): d.rectangle([x, y, x + 1, y + 1], fill=(192, 69, 58))

def trout(img):
    d = clear_front(img)
    d.ellipse([7, 6, 25, 24], fill=ORANGE, outline=BROWN)
    d.ellipse([10, 9, 22, 21], fill=SLATE, outline=BROWN)
    for x, y in ((16, 5), (16, 25), (6, 15), (26, 15), (10, 8), (22, 8), (10, 22), (22, 22)): d.rectangle([x - 1, y - 1, x, y], fill=(255, 227, 171))
    d.polygon([(16, 11), (19, 16), (16, 21), (13, 16)], fill=TEAL); d.point((16, 14), fill=(220, 255, 245))

MACHINES = {"animal_breeder": (0.33, 1.0, breeder), "milk_station": (0.53, 0.55, milk),
            "butcher_block": (0.0, 1.0, butcher), "sandtrout_breeder": (0.075, 1.15, trout)}

def machine(name, hue, sat, icon):
    img = Image.open(FRAME).convert("RGBA")
    hue_shift(img, hue, sat)
    icon(img)
    out = PACK / "textures/block/tekkit" / f"{name}.png"
    out.parent.mkdir(parents=True, exist_ok=True); img.save(out)
    for sub, doc in ((f"items/tekkit/{name}.json", {"model": {"type": "minecraft:model", "model": f"dunerealms:block/tekkit/{name}"}}),
                     (f"models/block/tekkit/{name}.json", None)):
        path = PACK / sub; path.parent.mkdir(parents=True, exist_ok=True)
        if doc is None:
            tex = f"dunerealms:block/tekkit/{name}"
            faces = {f: {"texture": "#box", "uv": [8, 0, 16, 16] if f in ("up", "down") else [0, 0, 8, 16]} for f in ("up", "down", "north", "south", "west", "east")}
            doc = {"parent": "minecraft:block/block", "textures": {"box": tex, "particle": tex},
                   "elements": [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": faces}]}
        path.write_text(json.dumps(doc))

def milk_bottle():
    img = Image.open(CREAM).convert("RGBA"); px = img.load()
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = px[x, y]
            h, s, v = colorsys.rgb_to_hsv(r/255, g/255, b/255)
            if a and s < .45 and r > b + 8:  # the beige filling, not the saturated cork
                nr, ng, nb = colorsys.hsv_to_rgb(0.56, 0.05 + s*.25, min(1, v*1.06 + .04))
                px[x, y] = (round(nr*255), round(ng*255), round(nb*255), a)
    out = PACK / "textures/item/cooking/milk_bottle.png"; out.parent.mkdir(parents=True, exist_ok=True); img.save(out)
    (PACK / "items/cooking").mkdir(parents=True, exist_ok=True); (PACK / "models/item/cooking").mkdir(parents=True, exist_ok=True)
    (PACK / "items/cooking/milk_bottle.json").write_text(json.dumps({"model": {"type": "minecraft:model", "model": "dunerealms:item/cooking/milk_bottle"}}))
    (PACK / "models/item/cooking/milk_bottle.json").write_text(json.dumps({"parent": "minecraft:item/generated", "textures": {"layer0": "dunerealms:item/cooking/milk_bottle"}}))

if __name__ == "__main__":
    for name, (hue, sat, icon) in MACHINES.items(): machine(name, hue, sat, icon)
    milk_bottle()
    print("livestock art written")

def apple_seeds():
    """Apple Seeds: the coffee-cherry pod icon recoloured from green to apple red."""
    src = ROOT / "network/resource-pack/coffee/overlay/assets/dunerealms/textures/item/cooking/coffee_beans.png"
    img = Image.open(src).convert("RGBA"); hue_shift_all(img)
    out = PACK / "textures/item/cooking/apple_seeds.png"; out.parent.mkdir(parents=True, exist_ok=True); img.save(out)
    (PACK / "items/cooking/apple_seeds.json").write_text(json.dumps({"model": {"type": "minecraft:model", "model": "dunerealms:item/cooking/apple_seeds"}}))
    (PACK / "models/item/cooking/apple_seeds.json").write_text(json.dumps({"parent": "minecraft:item/generated", "textures": {"layer0": "dunerealms:item/cooking/apple_seeds"}}))

def hue_shift_all(img):
    px = img.load()
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = px[x, y]
            h, s, v = colorsys.rgb_to_hsv(r/255, g/255, b/255)
            if a and s > .15:
                nr, ng, nb = colorsys.hsv_to_rgb(0.99, min(1, s*1.9), v * (0.98 if v > .5 else 1.0))
                px[x, y] = (round(nr*255), round(ng*255), round(nb*255), a)

apple_seeds()
