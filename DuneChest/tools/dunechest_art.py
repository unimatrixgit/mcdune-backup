#!/usr/bin/env python3
"""Generates DuneChest wrench + Speed Hopper (MK1-3) textures/models/item definitions into a resource-pack overlay dir.
usage: dunechest_art.py <overlay assets/dunerealms dir>"""
import json, os, random, sys
from PIL import Image, ImageDraw
root = sys.argv[1]; rng = random.Random(2049); S = 32

def w(rel, obj):
    p = os.path.join(root, rel); os.makedirs(os.path.dirname(p), exist_ok=True); open(p, "w").write(json.dumps(obj, separators=(",", ":")))
def save(rel, im):
    p = os.path.join(root, rel); os.makedirs(os.path.dirname(p), exist_ok=True); im.save(p)

# ---- Speed Hopper textures: dark steel with a tier-coloured accent stripe ----
STEEL = [(54, 56, 64), (60, 62, 72), (48, 50, 58), (66, 68, 78)]
ACCENT = {1: ((214, 168, 70), (246, 214, 120), (150, 108, 40)),      # gold
          2: ((70, 200, 220), (150, 235, 245), (36, 120, 140)),      # diamond
          3: ((150, 90, 220), (200, 150, 255), (88, 50, 140))}       # netherite/violet
for t in (1, 2, 3):
    a, hi, lo = ACCENT[t]
    im = Image.new("RGBA", (S, S)); px = im.load()
    for y in range(S):
        for x in range(S): px[x, y] = rng.choice(STEEL) + (255,)
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, S - 1, S - 1], outline=(20, 20, 26, 255))
    d.line([(1, 1), (S - 2, 1)], fill=(96, 98, 112, 255)); d.line([(1, 1), (1, S - 2)], fill=(80, 82, 96, 255))
    for y0 in (6, 24):                                                   # accent bands
        d.rectangle([0, y0, S - 1, y0 + 3], fill=a + (255,)); d.line([(0, y0), (S - 1, y0)], fill=hi + (255,)); d.line([(0, y0 + 3), (S - 1, y0 + 3)], fill=lo + (255,))
    for x in (4, S - 5): d.ellipse([x - 1, 14, x + 1, 16], fill=hi + (255,), outline=lo + (255,))
    for i in range(t):                                                   # one pip per tier
        d.rectangle([13 + i * 4, 13, 15 + i * 4, 17], fill=a + (255,), outline=lo + (255,))
    save(f"textures/block/speed_hopper_{t}.png", im)

WALLS = [([0,10,0],[16,16,2]), ([0,10,14],[16,16,16]), ([0,10,2],[2,16,14]), ([14,10,2],[16,16,14])]
def hopper_elements(side):
    els = [{"from": f, "to": t, "faces": {k: {"texture": "#t"} for k in ("down","up","north","south","west","east")}} for f, t in WALLS]
    els.append({"from": [2,10,2], "to": [14,11,14], "faces": {k: {"texture": "#t"} for k in ("down","up")}})
    els.append({"from": [4,4,4], "to": [12,10,12], "faces": {k: {"texture": "#t"} for k in ("down","up","north","south","west","east")}})
    spout = ([6,4,10],[10,8,16]) if side else ([6,0,6],[10,4,10])
    els.append({"from": spout[0], "to": spout[1], "faces": {k: {"texture": "#t"} for k in ("down","up","north","south","west","east")}})
    return els
for t in (1, 2, 3):
    for side in (False, True):
        n = f"speed_hopper_{t}" + ("_side" if side else "")
        w(f"models/block/{n}.json", {"parent": "minecraft:block/block", "textures": {"particle": f"dunerealms:block/speed_hopper_{t}", "t": f"dunerealms:block/speed_hopper_{t}"}, "elements": hopper_elements(side)})
        w(f"models/item/{n}.json", {"parent": f"dunerealms:block/{n}"})
        w(f"items/{n}.json", {"model": {"type": "minecraft:model", "model": f"dunerealms:item/{n}"}})

# ---- Wrench: 32px handheld sprite, diagonal brass-and-iron spanner ----
im = Image.new("RGBA", (S, S), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
IRON = (150, 154, 164, 255); IRON_HI = (200, 204, 214, 255); IRON_LO = (88, 92, 102, 255); BR = (214, 168, 70, 255); BR_HI = (246, 214, 120, 255); BR_LO = (150, 108, 40, 255); OUT = (24, 24, 30, 255)
for i in range(7, 24):                                                    # handle, bottom-left to upper-right
    x, y = i, S - 1 - i
    for dx in (-1, 0, 1):
        d.point((x + dx, y), fill=IRON); d.point((x, y + dx), fill=IRON)
    d.point((x - 1, y - 1), fill=IRON_HI); d.point((x + 1, y + 1), fill=IRON_LO)
for i in range(3, 9):                                                     # brass grip
    x, y = i, S - 1 - i
    for dx in (-1, 0, 1):
        d.point((x + dx, y), fill=BR); d.point((x, y + dx), fill=BR)
    d.point((x - 1, y - 1), fill=BR_HI); d.point((x + 1, y + 1), fill=BR_LO)
d.ellipse([19, 2, 29, 12], fill=IRON, outline=OUT)                         # open-ended head
d.ellipse([22, 5, 27, 10], fill=(0, 0, 0, 0)); d.rectangle([25, 2, 30, 7], fill=(0, 0, 0, 0))
d.arc([19, 2, 29, 12], 110, 330, fill=IRON_HI)
# outline pass
src = im.copy(); sp = src.load(); op = im.load()
for y in range(S):
    for x in range(S):
        if sp[x, y][3] == 0:
            for dx, dy in ((1,0),(-1,0),(0,1),(0,-1)):
                nx, ny = x + dx, y + dy
                if 0 <= nx < S and 0 <= ny < S and sp[nx, ny][3] and sp[nx, ny][:3] != OUT[:3]: op[x, y] = OUT; break
save("textures/item/wrench.png", im)
w("models/item/wrench.json", {"parent": "minecraft:item/handheld", "textures": {"layer0": "dunerealms:item/wrench"}})
w("items/wrench.json", {"model": {"type": "minecraft:model", "model": "dunerealms:item/wrench"}})
print("wrote DuneChest art to", root)
