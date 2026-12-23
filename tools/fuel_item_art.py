"""Deterministic 16x16 item art for infused charcoal and alchemical coal (stdlib only)."""

import struct
import zlib

SIZE = 16

COAL = [(18, 16, 20), (34, 31, 36), (54, 50, 56), (82, 77, 84)]
REDSTONE = [(120, 14, 10), (196, 28, 20), (255, 72, 48)]
GOLD = [(176, 120, 28), (236, 184, 60), (255, 230, 140)]
VIOLET = [(86, 44, 140), (144, 92, 214)]

LUMPS = {
    "infused_charcoal": [(5.2, 9.6, 4.6), (10.2, 8.4, 4.2), (8.0, 5.6, 3.4)],
    "alchemical_coal": [(5.0, 9.8, 4.8), (10.4, 8.6, 4.6), (7.8, 5.2, 3.6)],
}


def inside(x, y, lumps):
    best = None
    for cx, cy, r in lumps:
        d = ((x + .5 - cx) ** 2 + (y + .5 - cy) ** 2) ** .5
        if d <= r and (best is None or d / r < best[0]):
            best = (d / r, cx, cy, r)
    return best


def shade(x, y, hit):
    _, cx, cy, r = hit
    nx, ny = (x + .5 - cx) / r, (y + .5 - cy) / r
    light = -(nx * .6 + ny * .8)  # light from the upper left
    level = 1 + (1 if light > -.15 else 0) + (1 if light > .35 else 0)
    if nx * nx + ny * ny > .72:
        level = 0 if light < .1 else 1
    return COAL[min(level, 3)]


def vein(x, y, kind):
    h = (x * 37 + y * 91 + x * y * 13) % 29
    if kind == "infused_charcoal":
        if (x + 2 * y) % 5 == 0 and h < 14: return REDSTONE[1]
        if h == 3: return REDSTONE[2]
        if h == 7: return REDSTONE[0]
    else:
        if (2 * x + y) % 6 == 0 and h < 15: return GOLD[1]
        if (x - y) % 7 == 0 and h < 9: return VIOLET[1]
        if h == 2: return GOLD[2]
        if h == 11: return VIOLET[0]
    return None


def image(kind):
    lumps = LUMPS[kind]
    img = [[(0, 0, 0, 0)] * SIZE for _ in range(SIZE)]
    for y in range(SIZE):
        for x in range(SIZE):
            hit = inside(x, y, lumps)
            if hit is None: continue
            colour = shade(x, y, hit)
            glow = vein(x, y, kind)
            if glow is not None and hit[0] < .86: colour = glow
            img[y][x] = (*colour, 255)
    if kind == "alchemical_coal":
        for x, y in ((2, 3), (13, 4), (14, 12)):
            img[y][x] = (*GOLD[2], 255)
    return img


def png(img):
    raw = b"".join(b"\x00" + b"".join(bytes(pixel) for pixel in row) for row in img)
    def chunk(tag, data):
        body = tag + data
        return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", SIZE, SIZE, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def files():
    """Relative overlay path -> bytes for both items: model, item definition and texture."""
    result = {}
    for kind in LUMPS:
        result[f"assets/dunerealms/textures/item/cooking/{kind}.png"] = png(image(kind))
        result[f"assets/dunerealms/models/item/cooking/{kind}.json"] = (
            '{\n  "parent": "minecraft:item/generated",\n  "textures": {\n    "layer0": "dunerealms:item/cooking/' + kind + '"\n  }\n}\n').encode()
        result[f"assets/dunerealms/items/cooking/{kind}.json"] = (
            '{\n  "model": {\n    "type": "minecraft:model",\n    "model": "dunerealms:item/cooking/' + kind + '"\n  }\n}\n').encode()
    return result


if __name__ == "__main__":
    import sys
    from pathlib import Path
    out = Path(sys.argv[1])
    for name, data in sorted(files().items()):
        target = out / name
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(data)
        print(name)
