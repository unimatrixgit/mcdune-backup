#!/usr/bin/env python3
"""Generate the four ornithopter item models and textures (house designs after the Dune novels and films).

Every house gets a 32x32 atlas: a palette of 4x4-pixel swatches (top rows), a hawk/gryphon/lion/sulphur-flame emblem
and a wing-membrane strip. Models are plain cuboids that map each face to a swatch, so nothing depends on hand UVs.
Nose points to -Z (north). Output: network/resource-pack/ornithopters/overlay/assets/dunerealms/...
"""
import json, pathlib, sys
from PIL import Image, ImageDraw

ROOT = pathlib.Path(__file__).resolve().parents[1] / "network/resource-pack/ornithopters/overlay/assets/dunerealms"
HOUSES = {}

def rgb(h, a=255):
    h = h.lstrip('#'); return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)

# swatch name -> colour. Order fixes the atlas cell (8 per row, 4x4 px each, rows 0-3 -> 32 swatches max).
HOUSES["atreides"] = dict(title="Atreides Ornithopter", palette=[
    ("hull", "#2f5d3a"), ("hull_dark", "#1f4128"), ("trim", "#101614"), ("gold", "#d6a93a"),
    ("glass", "#8fd0c4", 150), ("wing", "#b7d9c2", 120), ("vein", "#3d6b4b"), ("light", "#ffe9a0"),
    ("metal", "#7b8a82"), ("engine", "#3a3f3c"), ("red", "#a3262a"), ("hull_light", "#4a8556")])
HOUSES["harkonnen"] = dict(title="Harkonnen Ornithopter", palette=[
    ("hull", "#23262b"), ("hull_dark", "#15171a"), ("trim", "#0a0b0d"), ("gold", "#8a8f99"),
    ("glass", "#5c6b73", 170), ("wing", "#6d7782", 150), ("vein", "#2d3238"), ("light", "#ff6a1f"),
    ("metal", "#555c66"), ("engine", "#30343a"), ("red", "#b02a1a"), ("hull_light", "#3b4047")])
HOUSES["corrino"] = dict(title="Corrino Ornithopter", palette=[
    ("hull", "#e8e2cf"), ("hull_dark", "#c9c0a3"), ("trim", "#7a1d22"), ("gold", "#e0b43c"),
    ("glass", "#c8e4ee", 140), ("wing", "#f4ecd0", 110), ("vein", "#caa94a"), ("light", "#fff6c9"),
    ("metal", "#b9b29a"), ("engine", "#8a7d57"), ("red", "#a3232a"), ("hull_light", "#f7f3e6")])
HOUSES["ordos"] = dict(title="Ordos Shuttle", palette=[
    ("hull", "#6d7352"), ("hull_dark", "#4d5339"), ("trim", "#23261b"), ("gold", "#e3c53a"),
    ("glass", "#9fc7b0", 150), ("wing", "#8a9068", 200), ("vein", "#3a3e2a"), ("light", "#f4ff8a"),
    ("metal", "#8c9078", 255), ("engine", "#2f3225"), ("red", "#c9a21e"), ("hull_light", "#8b9168")])

def swatch_uv(index):
    col, row = index % 8, index // 8
    return [col * 2 + 0.5, row * 2 + 0.5, col * 2 + 1.5, row * 2 + 1.5]   # inner 2x2 of the 4x4 cell, avoids bleeding

class Builder:
    def __init__(self, palette, tex):
        self.names = [p[0] for p in palette]; self.tex = tex; self.elements = []
    def box(self, name, frm, to, sw, rot=None):
        uv = swatch_uv(self.names.index(sw))
        e = {"name": name, "from": list(map(float, frm)), "to": list(map(float, to)),
             "faces": {f: {"uv": uv, "texture": "#0"} for f in ("north", "east", "south", "west", "up", "down")}}
        if rot: e["rotation"] = rot
        self.elements.append(e); return e
    def decal(self, name, frm, to, face, uv):
        e = {"name": name, "from": list(map(float, frm)), "to": list(map(float, to)), "faces": {face: {"uv": uv, "texture": "#0"}}}
        self.elements.append(e)
    def mirror_x(self, name, frm, to, sw, rot=None):
        self.box(name + "_r", frm, to, sw, rot)
        m = [16 - to[0], frm[1], frm[2]], [16 - frm[0], to[1], to[2]]
        r = None
        if rot:
            r = dict(rot); r["angle"] = -rot["angle"] if rot["axis"] in ("y", "z") else rot["angle"]
            r["origin"] = [16 - rot["origin"][0], rot["origin"][1], rot["origin"][2]]
        self.box(name + "_l", m[0], m[1], sw, r)

def wing(b, tag, z0, z1, span, y, sw="wing", tilt=0, root=13):
    """A membrane wing with a spar and cross veins, one per side."""
    rot = {"angle": tilt, "axis": "z", "origin": [root, y, (z0 + z1) / 2]} if tilt else None
    b.mirror_x(tag + "_membrane", [root, y, z0], [root + span, y + 0.4, z1], sw, rot)
    b.mirror_x(tag + "_spar", [root, y + 0.4, z0], [root + span, y + 0.9, z0 + 0.8], "vein", rot)
    for i in range(1, 5):
        zz = z0 + (z1 - z0) * i / 5
        b.mirror_x(f"{tag}_rib{i}", [root, y + 0.4, zz], [root + span * (0.55 + 0.1 * i), y + 0.7, zz + 0.4], "vein", rot)

def atreides(b):
    # slender dragonfly: bubble cockpit, long tail boom, two pairs of long wings
    b.box("hull", [6.5, 5, 3], [9.5, 8, 12], "hull")
    b.box("belly", [6.8, 4.2, 3.5], [9.2, 5, 11.5], "hull_dark")
    b.box("nose", [7, 5.2, 1.5], [9, 7.6, 3], "hull_light")
    b.box("cockpit", [6.9, 8, 3.2], [9.1, 9.6, 7.8], "glass")
    b.box("cockpit_frame", [6.8, 7.9, 3.0], [9.2, 8.2, 8.0], "trim")
    b.box("tail_boom", [7.4, 5.8, 12], [8.6, 7.0, 22], "hull_dark")
    b.box("tail_fin", [7.75, 7.0, 19.5], [8.25, 9.4, 22], "hull")
    b.box("tail_lamp", [7.6, 5.6, 22], [8.4, 6.4, 22.6], "light")
    b.box("engine_l", [5.4, 5.2, 8], [6.5, 7.2, 11.5], "engine"); b.box("engine_r", [9.5, 5.2, 8], [10.6, 7.2, 11.5], "engine")
    for z, tag in ((5.0, "fw"), (9.0, "rw")):
        wing(b, tag, z, z + 3.2, 11.5 if z < 6 else 10, 7.6 if z < 6 else 7.0, "wing", -2 if z < 6 else -1, root=9.5)
    for z in (4.5, 6.5, 8.5): b.box(f"stripe{z}", [6.4, 7.0, z], [9.6, 7.3, z + 0.5], "gold")
    b.box("landing_l", [6.0, 2.8, 4], [6.6, 4.6, 4.6], "metal"); b.box("landing_r", [9.4, 2.8, 4], [10.0, 4.6, 4.6], "metal")
    b.box("landing_rear", [7.7, 3.4, 11], [8.3, 4.8, 11.6], "metal")
    b.box("skid_l", [5.6, 2.4, 3], [7.0, 2.9, 7], "trim"); b.box("skid_r", [9.0, 2.4, 3], [10.4, 2.9, 7], "trim")
def harkonnen(b):
    # armoured brute: slab hull, angular wings, gun pod, orange running lights
    b.box("hull", [5.5, 4, 3], [10.5, 8.5, 13], "hull")
    b.box("armour_top", [5.8, 8.5, 4], [10.2, 9.2, 12.5], "hull_dark")
    b.box("belly", [6, 3.2, 3.5], [10, 4, 12.5], "trim")
    b.box("prow", [6.3, 4.6, 1.2], [9.7, 7.8, 3], "hull_light")
    b.box("visor", [6.6, 6.6, 1.0], [9.4, 7.4, 1.4], "light")
    b.box("canopy", [6.8, 8.5, 5.0], [9.2, 9.8, 8.4], "glass")
    b.box("tail", [7.0, 5.0, 13], [9.0, 7.6, 17.5], "hull_dark"); b.box("tail_fin", [7.7, 7.6, 14], [8.3, 10.4, 17.5], "hull")
    b.box("gun_pod", [7.2, 2.4, 2.0], [8.8, 3.4, 6.5], "metal"); b.box("gun_barrel", [7.6, 2.6, 0.2], [8.4, 3.2, 2.0], "engine")
    for z, tag, sp in ((5.0, "fw", 9), (9.2, "rw", 8)):
        wing(b, tag, z, z + 3.4, sp, 7.8, "wing", -3, root=10.5)
        b.mirror_x(tag + "_edge", [10.5, 7.4, z], [10.5 + sp, 8.4, z + 0.5], "hull_dark")
    for z in (4.0, 6.5, 9.0, 11.5): b.box(f"rib{z}", [5.4, 6.0, z], [10.6, 6.5, z + 0.4], "trim")
    b.box("engine_l", [4.2, 4.6, 8], [5.5, 7.8, 12.5], "engine"); b.box("engine_r", [10.5, 4.6, 8], [11.8, 7.8, 12.5], "engine")
    b.box("exhaust_l", [4.4, 5.2, 12.5], [5.3, 7.0, 13.2], "light"); b.box("exhaust_r", [10.7, 5.2, 12.5], [11.6, 7.0, 13.2], "light")
    for x in (5.0, 10.0): b.box(f"skid{x}", [x, 2.2, 3.5], [x + 1, 3.2, 11], "trim")
    b.box("run_l", [5.4, 6.0, 2.9], [5.9, 6.6, 3.2], "red"); b.box("run_r", [10.1, 6.0, 2.9], [10.6, 6.6, 3.2], "red")
def corrino(b):
    # imperial gilded craft: white and gold, long swept wings, lion standard on the tail
    b.box("hull", [6.2, 5, 3], [9.8, 8.4, 12.5], "hull")
    b.box("gold_band", [6.1, 6.2, 3], [9.9, 6.8, 12.5], "gold")
    b.box("nose", [6.8, 5.4, 1.2], [9.2, 7.8, 3], "hull_light"); b.box("nose_tip", [7.4, 5.8, 0.6], [8.6, 7.2, 1.2], "gold")
    b.box("cockpit", [6.6, 8.4, 3.4], [9.4, 10.0, 8.2], "glass"); b.box("cockpit_arch", [6.5, 8.3, 5.6], [9.5, 8.7, 6.0], "gold")
    b.box("tail_boom", [7.3, 5.8, 12.5], [8.7, 7.2, 21.5], "hull_dark"); b.box("fin", [7.7, 7.2, 18.5], [8.3, 10.6, 21.5], "trim")
    b.box("fin_crest", [7.6, 10.6, 19.0], [8.4, 11.4, 20.5], "gold")
    for z, tag, sp in ((4.8, "fw", 12), (8.6, "rw", 11)):
        wing(b, tag, z, z + 3.0, sp, 7.9, "wing", -2, root=9.8)
        b.mirror_x(tag + "_gold", [9.8, 8.3, z], [9.8 + sp, 8.6, z + 0.5], "gold")
    for z in (3.5, 7.5, 11.5): b.box(f"trim{z}", [6.1, 5, z], [9.9, 5.5, z + 0.5], "trim")
    b.box("engine_l", [5.3, 5.2, 8.5], [6.3, 7.4, 12], "engine"); b.box("engine_r", [9.7, 5.2, 8.5], [10.7, 7.4, 12], "engine")
    b.box("lamp_l", [6.0, 6.3, 2.9], [6.5, 6.9, 3.2], "light"); b.box("lamp_r", [9.5, 6.3, 2.9], [10.0, 6.9, 3.2], "light")
    b.box("skid_l", [6.2, 2.8, 3.5], [7.0, 3.4, 9], "gold"); b.box("skid_r", [9.0, 2.8, 3.5], [9.8, 3.4, 9], "gold")
    b.box("strut_l", [6.4, 3.4, 4.0], [6.8, 5.0, 4.4], "metal"); b.box("strut_r", [9.2, 3.4, 4.0], [9.6, 5.0, 4.4], "metal")
def ordos(b):
    # cargo shuttle: broad hull, short fixed lifting wings, four ducted fans, rear ramp, sulphur stripes
    b.box("hull", [4.5, 4, 2], [11.5, 9, 14], "hull")
    b.box("roof", [5, 9, 3], [11, 9.6, 13], "hull_dark")
    b.box("nose", [5.5, 4.6, 0.6], [10.5, 8.2, 2], "hull_light"); b.box("windscreen", [5.8, 7.2, 0.4], [10.2, 8.6, 1.0], "glass")
    b.box("side_window_l", [4.4, 6.8, 4], [4.6, 8, 7], "glass"); b.box("side_window_r", [11.4, 6.8, 4], [11.6, 8, 7], "glass")
    b.box("cargo_ramp", [6, 4.2, 14], [10, 4.7, 17.4], "metal"); b.box("ramp_edge", [5.9, 4.7, 17.2], [10.1, 5.0, 17.5], "red")
    for z in (3.5, 6.5, 9.5, 12.5): b.box(f"seam{z}", [4.4, 4.2, z], [11.6, 9.2, z + 0.3], "trim")
    for y, n in ((5.0, "a"), (7.4, "b")): b.box("stripe_" + n, [4.4, y, 2.5], [11.6, y + 0.9, 13.5], "red")
    b.mirror_x("stub_wing", [11.5, 6.0, 5], [16.5, 6.7, 11], "wing")
    b.mirror_x("stub_spar", [11.5, 6.7, 5], [16.5, 7.1, 5.8], "vein")
    for i, (x, z) in enumerate(((13.2, 5.6), (13.2, 9.6))):
        b.box(f"fan_housing{i}_r", [x, 4.6, z - 1.4], [x + 2.6, 6, z + 1.4], "engine"); b.box(f"fan_hub{i}_r", [x + 0.9, 6, z - 0.4], [x + 1.7, 6.5, z + 0.4], "metal")
        b.box(f"fan_housing{i}_l", [16 - x - 2.6, 4.6, z - 1.4], [16 - x, 6, z + 1.4], "engine"); b.box(f"fan_hub{i}_l", [16 - x - 1.7, 6, z - 0.4], [16 - x - 0.9, 6.5, z + 0.4], "metal")
    b.box("rear_thruster_l", [5.2, 5.2, 14], [6.6, 7.6, 15.2], "engine"); b.box("rear_thruster_r", [9.4, 5.2, 14], [10.8, 7.6, 15.2], "engine")
    b.box("beacon", [7.6, 9.6, 7.5], [8.4, 10.4, 8.3], "light")
    b.box("skid_l", [5, 2.4, 3], [6.2, 3.4, 12.5], "trim"); b.box("skid_r", [9.8, 2.4, 3], [11, 3.4, 12.5], "trim")
    b.box("strut_l", [5.4, 3.4, 5], [5.9, 4.0, 5.5], "metal"); b.box("strut_r", [10.1, 3.4, 5], [10.6, 4.0, 5.5], "metal")

def crest(b, left, right, y, z, size):
    """Emblem plates on both flanks (atlas cell 0,16 .. 8,24)."""
    uv = [0, 8, 4, 12]
    b.decal("crest_r", [right, y, z], [right + 0.02, y + size, z + size], "east", uv)
    b.decal("crest_l", [left - 0.02, y, z], [left, y + size, z + size], "west", uv)

CRESTS = dict(atreides=(6.5, 9.5, 5.2, 4.2, 2.6), harkonnen=(5.5, 10.5, 4.7, 5.0, 3.2),
              corrino=(6.2, 9.8, 5.3, 4.5, 2.8), ordos=(4.5, 11.5, 5.6, 7.6, 3.0))

BUILD = dict(atreides=atreides, harkonnen=harkonnen, corrino=corrino, ordos=ordos)

def emblem(draw, house, ox, oy):
    """An 8x8 crest in the lower-right of the atlas."""
    p = lambda x, y, c: draw.point((ox + x, oy + y), fill=c)
    gold, red, dark, white, yel = rgb("#d6a93a"), rgb("#a3262a"), rgb("#101614"), rgb("#f4ecd0"), rgb("#f4ff8a")
    art = {
      "atreides": (gold, ["..X..X..", ".XXXXXX.", "XXXXXXXX", ".XXXXXX.", "..XXXX..", "..X..X..", ".XX..XX.", "........"]),   # hawk
      "harkonnen": (rgb("#b02a1a"), ["X......X", "XX....XX", "XXXXXXXX", ".XXXXXX.", "..XXXX..", "..XXXX..", ".XX..XX.", "XX....XX"]),  # gryphon
      "corrino": (gold, ["X.XXXX.X", "XXXXXXXX", ".XXXXXX.", "XXXXXXXX", "..XXXX..", ".XXXXXX.", "XX.XX.XX", "X..XX..X"]),      # lion
      "ordos": (yel, ["...XX...", "..XXXX..", ".XXXXXX.", "XXXXXXXX", "XXXXXXXX", ".XXXXXX.", "..XXXX..", "...XX..."]),     # sulphur flame
    }[house]
    for y, row in enumerate(art[1]):
        for x, ch in enumerate(row):
            if ch == "X": p(x, y, art[0])

def texture(house, cfg):
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0)); d = ImageDraw.Draw(img)
    for i, entry in enumerate(cfg["palette"]):
        c = rgb(entry[1], entry[2] if len(entry) > 2 else 255)
        col, row = i % 8, i // 8
        d.rectangle([col * 4, row * 4, col * 4 + 3, row * 4 + 3], fill=c)
    emblem(d, house, 0, 16)
    return img

def build():
    for house, cfg in HOUSES.items():
        b = Builder(cfg["palette"], f"dunerealms:item/ornithopter/{house}")
        BUILD[house](b)
        crest(b, *CRESTS[house])
        model = {"textures": {"0": b.tex, "particle": b.tex}, "elements": b.elements,
                 "display": {"fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
                             "gui": {"rotation": [30, 225, 0], "translation": [0, -1, 0], "scale": [0.62, 0.62, 0.62]},
                             "ground": {"scale": [0.4, 0.4, 0.4]}, "thirdperson_righthand": {"scale": [0.4, 0.4, 0.4]},
                             "firstperson_righthand": {"scale": [0.4, 0.4, 0.4]}}}
        for sub, data in (("models/item/ornithopter", model),
                          ("items/ornithopter", {"model": {"type": "minecraft:model", "model": f"dunerealms:item/ornithopter/{house}"}})):
            path = ROOT / sub / f"{house}.json"; path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(json.dumps(data, indent=1) + "\n")
        tex = ROOT / "textures/item/ornithopter" / f"{house}.png"; tex.parent.mkdir(parents=True, exist_ok=True)
        texture(house, cfg).save(tex)
    print("wrote", ", ".join(HOUSES))

if __name__ == "__main__":
    build()
