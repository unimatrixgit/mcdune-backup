"""Item icons for the new kitchen items: a drawn Brussels sprouts sprite, and recolours of the closest reviewed icons.

Derived icons keep the source silhouette and shading so they sit in the existing set. Needs Pillow (art build only).
"""
import colorsys
import io
from pathlib import Path

from PIL import Image

REPO = Path(__file__).resolve().parents[1]
PACKS = REPO / "network/resource-pack"
TEX = "assets/dunerealms/textures/item/cooking"

# new id -> (source pack, source icon, hue shift, saturation x, value x, overlay name or None)
DERIVED = {
    "brussels_sprouts_seeds": ("regional-foods", "cabbage_seeds", .035, 1.1, .92, None),
    "venison_cuts": ("cooking-beta", "hoglin_cuts", -.035, 1.25, .78, None),
    "venison_steak": ("regional-foods", "cherry_charred_steak", -.015, 1.1, .8, None),
    "venison_stew": ("regional-foods", "ham_sauerkraut_pot", -.02, 1.2, .78, None),
    "hutsepot": ("regional-foods", "ham_sauerkraut_pot", .02, 1.0, 1.0, "sprouts"),
    "venison_pie": ("coffee", "spiced_pumpkin_pie", -.04, .9, .72, None),
    "venison_jerky": ("cooking-beta", "pork_jerky", -.03, 1.2, .7, None),
    "sprouts_bacon_potato": ("caladan-witloof", "witloof_ham_cheese", 0, 1.0, 1.0, "sprouts"),
    "sprouts_cheese_gratin": ("caladan-witloof", "witloof_soup", -.03, 1.35, .92, "sprouts"),
    "braised_witloof": ("cooking-beta", "caladan_garden_salad", -.02, 1.1, .95, None),
    "liege_salad": ("cooking-beta", "winter_root_salad", 0, 1.0, 1.0, "bacon"),
    "witloof_apple_salad": ("cooking-beta", "caladan_garden_salad", 0, 1.0, 1.05, "apple"),
}


def sprouts_sprite():
    """Three small round sprouts with a leafy crease and a darker rim (16x16)."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    shades = [(38, 84, 34), (70, 128, 46), (112, 168, 66), (164, 206, 104)]
    for cx, cy, r in ((5.2, 9.8, 4.2), (10.6, 9.0, 4.4), (8.0, 5.0, 3.6)):
        for y in range(16):
            for x in range(16):
                d = ((x + .5 - cx) ** 2 + (y + .5 - cy) ** 2) ** .5
                if d > r:
                    continue
                nx, ny = (x + .5 - cx) / r, (y + .5 - cy) / r
                light = -(nx * .6 + ny * .8)
                level = 1 + (light > -.1) + (light > .4)
                if d > r * .82:
                    level = 0 if light < .2 else 1
                if abs(nx - .15 * ny) < .1 and ny > -.2:
                    level = max(0, level - 1)  # leaf crease
                px[x, y] = (*shades[min(level, 3)], 255)
    return img


def small(name, size):
    if name == "sprouts":
        return sprouts_sprite().resize((size, size), Image.NEAREST)
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    colour = {"bacon": ((176, 70, 62), (222, 124, 110)), "apple": ((148, 24, 20), (214, 54, 40))}[name]
    for y in range(size):
        for x in range(size):
            if (x - size / 2 + .5) ** 2 + (y - size / 2 + .5) ** 2 <= (size / 2 - .3) ** 2:
                px[x, y] = (*colour[0 if (x + y) % 3 == 0 else 1], 255)
    return img


def recolour(source, hue, sat, val):
    out = source.convert("RGBA")
    px = out.load()
    for y in range(out.height):
        for x in range(out.width):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            h, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
            nr, ng, nb = colorsys.hsv_to_rgb((h + hue) % 1, min(1, s * sat), min(1, v * val))
            px[x, y] = (round(nr * 255), round(ng * 255), round(nb * 255), a)
    return out


def derived(name):
    pack, icon, hue, sat, val, overlay = DERIVED[name]
    source = Image.open(PACKS / pack / "overlay" / TEX / f"{icon}.png")
    out = recolour(source, hue, sat, val)
    if overlay:
        size = max(6, out.width // 3 + 1)
        mark = small(overlay, size)
        out.alpha_composite(mark, (out.width - size - 1, 1 if overlay != "apple" else out.height // 2 - 2))
    return out


def png(image):
    data = io.BytesIO()
    image.save(data, "PNG")
    return data.getvalue()


def files():
    result = {f"{TEX}/brussels_sprouts.png": png(sprouts_sprite())}
    for name in DERIVED:
        result[f"{TEX}/{name}.png"] = png(derived(name))
    for name in ["brussels_sprouts", *DERIVED]:
        result[f"assets/dunerealms/models/item/cooking/{name}.json"] = (
            '{\n  "parent": "minecraft:item/generated",\n  "textures": {\n    "layer0": "dunerealms:item/cooking/' + name + '"\n  }\n}\n').encode()
        result[f"assets/dunerealms/items/cooking/{name}.json"] = (
            '{\n  "model": {\n    "type": "minecraft:model",\n    "model": "dunerealms:item/cooking/' + name + '"\n  }\n}\n').encode()
    return result
