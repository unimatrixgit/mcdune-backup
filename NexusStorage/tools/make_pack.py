#!/usr/bin/env python3
"""Generates the NexusStorage resource pack (generic sci-fi theme): textures, models, item definitions, pack.mcmeta.
usage: make_pack.py <output dir>   (requires Pillow)"""
import json, os, random, sys
from PIL import Image, ImageDraw

OUT = sys.argv[1]; NS = "nexusstorage"; S = 32; rng = random.Random(4242)
A = os.path.join(OUT, "assets", NS)

def w(rel, obj):
    p = os.path.join(A, rel); os.makedirs(os.path.dirname(p), exist_ok=True); open(p, "w").write(json.dumps(obj, separators=(",", ":")))
def save(rel, im):
    p = os.path.join(A, rel); os.makedirs(os.path.dirname(p), exist_ok=True); im.save(p)

GUN = [(30, 36, 48), (34, 41, 55), (26, 31, 42), (39, 47, 62)]      # gunmetal panels
EDGE = (10, 13, 20); SEAM = (58, 72, 96); CYAN = (64, 220, 255); CYAN_HI = (190, 248, 255); CYAN_LO = (24, 120, 150)
ACC = {1: ((64, 220, 255), (190, 248, 255), (24, 120, 150)), 2: ((255, 190, 60), (255, 230, 150), (150, 100, 20)), 3: ((255, 90, 200), (255, 170, 235), (140, 30, 110))}

def panel():
    im = Image.new("RGBA", (S, S)); px = im.load()
    for y in range(S):
        for x in range(S): px[x, y] = rng.choice(GUN) + (255,)
    d = ImageDraw.Draw(im); d.rectangle([0, 0, S - 1, S - 1], outline=EDGE + (255,)); d.rectangle([1, 1, S - 2, S - 2], outline=SEAM + (255,))
    for x, y in ((3, 3), (S - 4, 3), (3, S - 4), (S - 4, S - 4)): d.point((x, y), fill=CYAN_LO + (255,))
    return im

def strip(im, y0, y1, col=CYAN, hi=CYAN_HI, lo=CYAN_LO):
    d = ImageDraw.Draw(im); d.rectangle([2, y0, S - 3, y1], fill=col + (255,)); d.line([(2, y0), (S - 3, y0)], fill=hi + (255,)); d.line([(2, y1), (S - 3, y1)], fill=lo + (255,))

# ---------- Quantum Chest ----------
side = panel(); strip(side, 4, 5)
front = panel(); strip(front, 4, 5)
d = ImageDraw.Draw(front); cx, cy = S // 2, 19
d.rectangle([cx - 7, cy - 6, cx + 6, cy + 6], fill=(8, 12, 20, 255), outline=CYAN_LO + (255,))
d.ellipse([cx - 5, cy - 5, cx + 4, cy + 4], fill=CYAN_LO + (255,), outline=CYAN + (255,)); d.ellipse([cx - 3, cy - 3, cx + 2, cy + 2], fill=CYAN_HI + (255,))
d.rectangle([S // 2 - 2, 6, S // 2 + 1, 10], fill=(150, 160, 178, 255), outline=EDGE + (255,))       # latch
top = panel(); d = ImageDraw.Draw(top)
for i in range(3):
    c = int(round((i + 0.5) / 3 * S)); d.rectangle([c - 5, S // 2 - 5, c + 5, S // 2 + 5], fill=(6, 9, 15, 255), outline=CYAN + (255,))
bottom = panel()
for n, im in (("quantum_chest_side", side), ("quantum_chest_front", front), ("quantum_chest_top", top), ("quantum_chest_bottom", bottom)): save(f"textures/block/{n}.png", im)

def face(tex, uv): return {"texture": "#" + tex, "uv": uv}
w("models/block/ender_chest.json", {"parent": "minecraft:block/block",
    "textures": {"particle": f"{NS}:block/quantum_chest_side", "side": f"{NS}:block/quantum_chest_side", "front": f"{NS}:block/quantum_chest_front", "top": f"{NS}:block/quantum_chest_top", "bottom": f"{NS}:block/quantum_chest_bottom"},
    "elements": [
        {"from": [1, 0, 1], "to": [15, 10, 15], "faces": {"down": face("bottom", [1, 1, 15, 15]), "up": face("side", [1, 1, 15, 15]), "north": face("side", [1, 6, 15, 16]), "south": face("front", [1, 6, 15, 16]), "west": face("side", [1, 6, 15, 16]), "east": face("side", [1, 6, 15, 16])}},
        {"from": [1, 10, 1], "to": [15, 14, 15], "faces": {"up": face("top", [1, 1, 15, 15]), "down": face("side", [1, 1, 15, 15]), "north": face("side", [1, 0, 15, 4]), "south": face("front", [1, 0, 15, 4]), "west": face("side", [1, 0, 15, 4]), "east": face("side", [1, 0, 15, 4])}},
        {"from": [7, 9, 15], "to": [9, 13, 16], "faces": {k: face("front", [7, 3, 8.5, 5]) for k in ("south", "north", "up", "down", "west", "east")}}]})
w("models/item/ender_chest.json", {"parent": f"{NS}:block/ender_chest"}); w("items/ender_chest.json", {"model": {"type": "minecraft:model", "model": f"{NS}:item/ender_chest"}})

# ---------- Turbo Hopper Mk I-III ----------
for t in (1, 2, 3):
    a, hi, lo = ACC[t]; im = panel(); strip(im, 6, 9, a, hi, lo); strip(im, 24, 27, a, hi, lo); d = ImageDraw.Draw(im)
    for i in range(t): d.rectangle([13 + i * 4, 13, 15 + i * 4, 17], fill=a + (255,), outline=lo + (255,))
    save(f"textures/block/turbo_hopper_{t}.png", im)
WALLS = [([0, 10, 0], [16, 16, 2]), ([0, 10, 14], [16, 16, 16]), ([0, 10, 2], [2, 16, 14]), ([14, 10, 2], [16, 16, 14])]
def all6(): return {k: {"texture": "#t"} for k in ("down", "up", "north", "south", "west", "east")}
for t in (1, 2, 3):
    for side_ in (False, True):
        n = f"speed_hopper_{t}" + ("_side" if side_ else "")
        els = [{"from": f, "to": to, "faces": all6()} for f, to in WALLS]
        els.append({"from": [2, 10, 2], "to": [14, 11, 14], "faces": {k: {"texture": "#t"} for k in ("down", "up")}})
        els.append({"from": [4, 4, 4], "to": [12, 10, 12], "faces": all6()})
        sp = ([6, 4, 10], [10, 8, 16]) if side_ else ([6, 0, 6], [10, 4, 10]); els.append({"from": sp[0], "to": sp[1], "faces": all6()})
        w(f"models/block/{n}.json", {"parent": "minecraft:block/block", "textures": {"particle": f"{NS}:block/turbo_hopper_{t}", "t": f"{NS}:block/turbo_hopper_{t}"}, "elements": els})
        w(f"models/item/{n}.json", {"parent": f"{NS}:block/{n}"}); w(f"items/{n}.json", {"model": {"type": "minecraft:model", "model": f"{NS}:item/{n}"}})

# ---------- Calibrator (handheld tool) ----------
im = Image.new("RGBA", (S, S), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
STEEL = (150, 162, 182, 255); STEEL_HI = (210, 222, 240, 255); STEEL_LO = (84, 96, 118, 255); OUTL = (10, 13, 20, 255)
for i in range(7, 24):
    x, y = i, S - 1 - i
    for dx in (-1, 0, 1): d.point((x + dx, y), fill=STEEL); d.point((x, y + dx), fill=STEEL)
    d.point((x - 1, y - 1), fill=STEEL_HI); d.point((x + 1, y + 1), fill=STEEL_LO)
for i in range(3, 9):
    x, y = i, S - 1 - i
    for dx in (-1, 0, 1): d.point((x + dx, y), fill=(30, 36, 48, 255)); d.point((x, y + dx), fill=(30, 36, 48, 255))
    if i % 2 == 0: d.point((x, y), fill=CYAN + (255,))
d.ellipse([19, 2, 29, 12], fill=STEEL, outline=OUTL); d.ellipse([22, 5, 27, 10], fill=CYAN + (255,)); d.ellipse([23, 6, 26, 9], fill=CYAN_HI + (255,))
src = im.copy(); sp_ = src.load(); op = im.load()
for y in range(S):
    for x in range(S):
        if sp_[x, y][3] == 0:
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                nx, ny = x + dx, y + dy
                if 0 <= nx < S and 0 <= ny < S and sp_[nx, ny][3] and sp_[nx, ny][:3] != OUTL[:3]: op[x, y] = OUTL; break
save("textures/item/calibrator.png", im)
w("models/item/calibrator.json", {"parent": "minecraft:item/handheld", "textures": {"layer0": f"{NS}:item/calibrator"}}); w("items/calibrator.json", {"model": {"type": "minecraft:model", "model": f"{NS}:item/calibrator"}})

# ---------- Stasis Beacon ----------
frame = panel(); save("textures/block/stasis_beacon_frame.png", frame)
cr = Image.new("RGBA", (S, S)); cp = cr.load()
for y in range(S):
    for x in range(S): tt = y / (S - 1); cp[x, y] = (int(30 + 40 * (1 - tt)), int(150 + 70 * (1 - tt)), int(190 + 55 * (1 - tt)), 255)
cd = ImageDraw.Draw(cr); cd.rectangle([0, 0, S - 1, S - 1], outline=CYAN_LO + (255,)); cd.rectangle([1, 1, S - 2, S - 2], outline=CYAN_HI + (255,))
c0 = S // 2
for r in range(1, 9):
    for p in ((c0 - r, c0), (c0 + r, c0), (c0, c0 - r), (c0, c0 + r)): cd.point(p, fill=(235, 255, 255, 255))
cd.rectangle([c0 - 2, c0 - 2, c0 + 2, c0 + 2], fill=(255, 255, 255, 255)); save("textures/block/stasis_beacon_crystal.png", cr)
w("models/block/stasis_beacon.json", {"parent": "minecraft:block/block", "textures": {"particle": f"{NS}:block/stasis_beacon_frame", "frame": f"{NS}:block/stasis_beacon_frame", "crystal": f"{NS}:block/stasis_beacon_crystal"},
    "elements": [{"from": [0, 0, 0], "to": [16, 3, 16], "faces": {k: {"texture": "#frame"} for k in ("down", "up", "north", "south", "west", "east")}},
                 {"from": [0, 13, 0], "to": [16, 16, 16], "faces": {k: {"texture": "#frame"} for k in ("down", "up", "north", "south", "west", "east")}},
                 {"from": [1, 3, 1], "to": [15, 13, 15], "faces": {k: {"texture": "#crystal"} for k in ("down", "up", "north", "south", "west", "east")}}]})
w("models/item/stasis_beacon.json", {"parent": f"{NS}:block/stasis_beacon"}); w("items/stasis_beacon.json", {"model": {"type": "minecraft:model", "model": f"{NS}:item/stasis_beacon"}})

os.makedirs(OUT, exist_ok=True)
open(os.path.join(OUT, "pack.mcmeta"), "w").write(json.dumps({"pack": {"pack_format": 64, "description": "NexusStorage - sci-fi storage blocks"}}, indent=2))
print("pack written to", OUT)
