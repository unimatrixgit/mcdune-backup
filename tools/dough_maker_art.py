"""Dough Maker art: the Flour Mill's frame and furnace door with a copper kneading drum, dough hopper and water spout.

Derived by recolouring the reviewed Flour Mill sprites so the new workshop matches the existing set.
Needs Pillow (artwork build step only; the committed PNGs are the product).
"""
import colorsys
import io
from pathlib import Path

from PIL import Image

NAMES = {
    "assets/dunerealms/textures/block/workshops/flour_mill_top.png": "assets/dunerealms/textures/block/workshops/dough_maker_top.png",
    "assets/dunerealms/textures/block/workshops/flour_mill_front.png": "assets/dunerealms/textures/block/workshops/dough_maker_front.png",
    "assets/dunerealms/textures/block/workshops/flour_mill_side.png": "assets/dunerealms/textures/block/workshops/dough_maker_side.png",
    "assets/dunerealms/textures/item/cooking/flour_mill.png": "assets/dunerealms/textures/item/cooking/dough_maker.png",
}


DISC = {"front": (32, 23, 19), "item": (16, 12, 10)}
CHUTE = (31, 22, 48, 38)      # side: spill chute box
SPILL = (36, 38, 58, 60)      # side: powder pile box


def copper(h, s, v):
    return 0.055 + .02 * v, min(1, .5 + .3 * (1 - v)), min(1, v * 1.08 + .1)


def recolour(image, kind):
    out = image.convert("RGBA")
    px = out.load()
    for y in range(out.height):
        for x in range(out.width):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            h, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
            warm_stone = s < .36 and .03 < h < .13 and .18 < v < .95
            if kind in DISC:
                cx, cy, rad = DISC[kind]
                if (x - cx) ** 2 + (y - cy) ** 2 <= rad * rad and warm_stone:
                    h, s, v = copper(h, s, v)
                else:
                    continue
            elif kind == "top":
                if .08 < h < .17 and s > .45:
                    h, s, v = .105, .22 + .1 * (1 - v), min(1, .62 + v * .42)
                else:
                    continue
            elif kind == "side":
                x0, y0, x1, y1 = CHUTE
                px0, py0, px1, py1 = SPILL
                if v > .8 and s < .3 and px0 <= x <= px1 and py0 <= y <= py1:
                    h, s, v = .56, .38, min(1, v)
                elif x0 <= x <= x1 and y0 <= y <= y1 and warm_stone:
                    h, s, v = copper(h, s, v)
                else:
                    continue
            else:
                continue
            nr, ng, nb = colorsys.hsv_to_rgb(h, s, v)
            px[x, y] = (round(nr * 255), round(ng * 255), round(nb * 255), a)
    return out


def build(overlay_root):
    root = Path(overlay_root)
    result = {}
    for source, target in NAMES.items():
        kind = "item" if "/item/" in source else source.rsplit("_", 1)[1][:-4]
        image = Image.open(root / source)
        data = io.BytesIO()
        recolour(image, kind).save(data, "PNG", optimize=False)
        result[target] = data.getvalue()
    return result


if __name__ == "__main__":
    import sys
    overlay = Path(sys.argv[1])
    for name, data in build(overlay).items():
        target = Path(sys.argv[2]) / name
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(data)
        print(name)
