#!/usr/bin/env python3
"""Tin textures derived from the pack's own iron art, so they keep its brushwork: a pale, slightly cool, sand-dusted silver."""
import pathlib
from PIL import Image
ROOT = pathlib.Path(__file__).resolve().parents[1] / "network/resource-pack"
OUT = ROOT / "tin/overlay/assets"

def ramp(l):
    """Luminance 0..1 -> tin colour: dark pewter, cool silver, warm sand highlight."""
    stops = [(0.0, (34, 38, 46)), (0.35, (92, 104, 118)), (0.65, (158, 172, 184)), (0.85, (206, 214, 214)), (1.0, (240, 234, 214))]
    for (a, ca), (b, cb) in zip(stops, stops[1:]):
        if l <= b:
            t = (l - a) / (b - a); return tuple(round(ca[i] + (cb[i] - ca[i]) * t) for i in range(3))
    return stops[-1][1]

def recolour(src, dst, only=None):
    im = Image.open(src).convert("RGBA"); px = im.load()
    for y in range(im.height):
        for x in range(im.width):
            r, g, b, a = px[x, y]
            if a == 0: continue
            if only and not only(x, y, (r, g, b)): continue
            l = (0.299 * r + 0.587 * g + 0.114 * b) / 255
            px[x, y] = (*ramp(min(1, l * 1.05)), a)
    dst.parent.mkdir(parents=True, exist_ok=True); im.save(dst)

def ore(src_ore, src_host, dst):
    """Recolour only the ore flecks (light tan and their dark outlines); the host deepslate stays as the pack draws it."""
    im = Image.open(src_ore).convert("RGBA"); px = im.load()
    host = Image.open(src_host).convert("RGBA").resize(im.size, Image.NEAREST); ph = host.load()
    for y in range(im.height):
        for x in range(im.width):
            o, h = px[x, y], ph[x, y]
            if sum(abs(o[i] - h[i]) for i in range(3)) < 24: continue          # identical to the host rock
            l = (0.299 * o[0] + 0.587 * o[1] + 0.114 * o[2]) / 255
            if (l > 0.5 and o[0] - o[2] > 14) or l < 0.2:
                px[x, y] = (*ramp(min(1, l * 1.1 + 0.1)), 255)
    dst.parent.mkdir(parents=True, exist_ok=True); im.save(dst)

def power_cell(dst):
    """A salt-water cell: tin casing, copper cap and terminal, glowing blue-green electrolyte window."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0)); px = img.load()
    pal = {"o": (28, 31, 38), "t": (158, 172, 184), "T": (92, 104, 118), "h": (222, 226, 222), "c": (184, 106, 62), "C": (122, 66, 40),
           "e": (88, 224, 214), "E": (38, 142, 150), "s": (240, 234, 214)}
    rows = ["................", "......oooo......", ".....occCCo.....", ".....occCCo.....", "....oottTTTo....", "...ootthhTTTo...",
            "...otteeEEETo...", "...otteseEETo...", "...otteeEEETo...", "...otteeEEETo...", "...ottteEETTo...", "...ottttTTTTo...",
            "...oTtttTTTTo...", "....oTTTTTTo....", ".....oooooo.....", "................"]
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch in pal: px[x, y] = (*pal[ch], 255)
    dst.parent.mkdir(parents=True, exist_ok=True); img.save(dst)

def tin_block():
    """Cast pewter with a brushed face, rolled edge and stamped lozenge."""
    image = Image.new("RGB", (32, 32))
    for y in range(32):
        for x in range(32):
            u, v = min(x, 31-x), min(y, 31-y)
            edge = min(u, v)
            bright = x+y < 31
            tone = .65 + .025*((x+y)//5 % 4) + .015*((x*3+y*17)%5)
            if 15 <= x+y <= 19 or 39 <= x+y <= 41:
                tone += .1
            if edge < 4:
                tone = ([.42, .97, .81, .53] if bright else [.29, .45, .55, .91])[edge]
            elif u+v in (9,10):
                tone = .45 if u+v == 9 else .92
            elif u+v in (23,24,25):
                tone = [.9,.45,.6][u+v-23] if y < 16 else [.48,.93,.8][u+v-23]
            image.putpixel((x,y), ramp(tone))
    dst = OUT / "dunerealms/textures/block/tin_block.png"
    dst.parent.mkdir(parents=True, exist_ok=True)
    image.save(dst)

if __name__ == "__main__":
    tin_block()
    items = OUT / "dunerealms/textures/item/tin"
    recolour(ROOT / "vanilla-art/overlay/assets/minecraft/textures/item/iron_ingot.png", items / "tin_ingot.png")
    recolour(ROOT / "vanilla-art/overlay/assets/minecraft/textures/item/raw_iron.png", items / "raw_tin.png")
    recolour(ROOT / "coffee/overlay/assets/dunerealms/textures/item/cooking/iron_dust.png", items / "tin_dust.png")
    b = ROOT / "soft-dune-vanilla/assets/minecraft/textures/block"
    ore(b / "deepslate_iron_ore.png", b / "deepslate.png", OUT / "minecraft/textures/block/gilded_blackstone.png")
    power_cell(items / "power_cell.png")
    for name in ("tin_ingot", "raw_tin", "tin_dust", "power_cell"):
        (OUT / "dunerealms/items/tin").mkdir(parents=True, exist_ok=True); (OUT / "dunerealms/models/item/tin").mkdir(parents=True, exist_ok=True)
        (OUT / f"dunerealms/items/tin/{name}.json").write_text('{"model":{"type":"minecraft:model","model":"dunerealms:item/tin/%s"}}\n' % name)
        (OUT / f"dunerealms/models/item/tin/{name}.json").write_text('{"parent":"minecraft:item/generated","textures":{"layer0":"dunerealms:item/tin/%s"}}\n' % name)
    print("tin art written")
