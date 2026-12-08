"""Deterministic pixel art for the witloof growth stages (stage 3 is the reviewed chicon sprite)."""

import struct
import zlib

SIZE = 32
SOIL = (74, 52, 30, 255)
SOIL_LIGHT = (104, 76, 44, 255)
DARK = (38, 88, 34, 255)
MID = (72, 128, 46, 255)
LIGHT = (126, 172, 70, 255)
PALE = (206, 214, 130, 255)
CREAM = (238, 234, 188, 255)


def canvas():
    return [[(0, 0, 0, 0)] * SIZE for _ in range(SIZE)]


def dot(img, x, y, colour):
    if 0 <= x < SIZE and 0 <= y < SIZE:
        img[y][x] = colour


def line(img, x0, y0, x1, y1, colour):
    steps = max(abs(x1 - x0), abs(y1 - y0), 1)
    for step in range(steps + 1):
        dot(img, round(x0 + (x1 - x0) * step / steps), round(y0 + (y1 - y0) * step / steps), colour)


def leaf(img, base, tip, colours):
    """A leaf as a thick stroke: dark rim, mid body, light vein."""
    (bx, by), (tx, ty) = base, tip
    for offset, colour in ((-1, colours[0]), (1, colours[0]), (0, colours[1])):
        line(img, bx + offset, by, tx + offset, ty, colour)
    line(img, bx, by - 1, tx, ty + 1, colours[2])


def mound(img, radius, height):
    for y in range(SIZE - height, SIZE):
        spread = round(radius * (1 - (SIZE - 1 - y) / (height + 2)))
        for x in range(16 - spread, 17 + spread):
            dot(img, x, y, SOIL if (x + y) % 4 else SOIL_LIGHT)


def stage(index):
    img = canvas()
    if index == 0:  # seedling: two cotyledons from a small mound
        mound(img, 6, 3)
        leaf(img, (15, 28), (11, 22), (DARK, MID, LIGHT))
        leaf(img, (17, 28), (21, 22), (DARK, MID, LIGHT))
        line(img, 16, 28, 16, 24, MID)
    elif index == 1:  # young rosette of toothed leaves
        mound(img, 8, 3)
        for tip in ((6, 17), (10, 12), (16, 10), (22, 12), (26, 17)):
            leaf(img, (16, 28), tip, (DARK, MID, LIGHT))
    else:  # forcing: soil banked high around a full rosette and the first pale heart
        mound(img, 11, 7)
        for tip in ((4, 19), (8, 11), (13, 6), (19, 6), (24, 11), (28, 19)):
            leaf(img, (16, 25), tip, (DARK, MID, LIGHT))
        for tip in ((14, 14), (18, 14)):
            line(img, 16, 25, *tip, PALE)
        line(img, 16, 25, 16, 15, CREAM)
    return img


def png(img):
    raw = b"".join(b"\x00" + b"".join(bytes(pixel) for pixel in row) for row in img)
    def chunk(kind, data):
        body = kind + data
        return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", SIZE, SIZE, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def growth_pngs():
    return {f"assets/dunerealms/textures/block/crops/witloof_{index}.png": png(stage(index)) for index in range(3)}
