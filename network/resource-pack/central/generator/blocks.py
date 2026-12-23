"""Spice blocks (also used to retexture the dried-kelp carrier) and suspicious sand stages."""
import numpy as np
from PIL import Image, ImageFilter

def _noise(n, seed, scale):
    rng = np.random.default_rng(seed)
    base = rng.random((n // scale + 2, n // scale + 2))
    im = Image.fromarray((base * 255).astype(np.uint8)).resize((n, n), Image.BICUBIC)
    return np.asarray(im, dtype=np.float32) / 255.0

def _grain(n, seed):
    rng = np.random.default_rng(seed)
    return rng.random((n, n)).astype(np.float32)

def _tile(arr):
    return arr  # procedural noise is made from bicubic upsample; edges are blended below

def _seamless(f, n, seed, **kw):
    """make tileable by blending the field with its own wrap-shifted copy"""
    a = f(n, seed, **kw)
    b = np.roll(np.roll(a, n // 2, 0), n // 2, 1)
    yy, xx = np.mgrid[0:n, 0:n]
    wx = np.abs(xx - n / 2) / (n / 2)
    wy = np.abs(yy - n / 2) / (n / 2)
    w = np.clip(np.maximum(wx, wy), 0, 1)
    return a * (1 - w) + b * w

def colorize(v, stops):
    """v in 0..1 -> rgb via list of (t, (r,g,b))"""
    out = np.zeros(v.shape + (3,), dtype=np.float32)
    ts = [t for t, _ in stops]
    for ch in range(3):
        out[..., ch] = np.interp(v, ts, [c[ch] for _, c in stops])
    return out

def hexs(h):
    h = h.lstrip('#'); return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))

def spice_face(kind, face, n=32, seed=7):
    # kind: spice | smuggled | contaminated ; face: side | top | bottom
    pal = {
        "spice": [(0, hexs('#8a3f12')), (.45, hexs('#d9741f')), (.8, hexs('#ffab3d')), (1, hexs('#ffe0a0'))],
        "smuggled": [(0, hexs('#3b1c0c')), (.45, hexs('#a35417')), (.8, hexs('#e8913a')), (1, hexs('#ffd08a'))],
        "contaminated": [(0, hexs('#2a1840')), (.45, hexs('#5b3b2a')), (.8, hexs('#8c5a2b')), (1, hexs('#9be36d'))],
    }[kind]
    v = 0.55 * _seamless(_noise, n, seed, scale=4) + 0.45 * _seamless(_noise, n, seed + 1, scale=2)
    v = (v - v.min()) / (v.max() - v.min())
    g = _seamless(_grain, n, seed + 2)
    v = np.clip(v * .85 + g * .15, 0, 1)
    rgb = colorize(v, pal)
    img = Image.fromarray(rgb.astype(np.uint8), "RGB").convert("RGBA")
    px = img.load()
    # crystal veins: bright thin diagonal seams
    rng = np.random.default_rng(seed + 9)
    veins = [(int(rng.integers(0, n)), int(rng.integers(0, n))) for _ in range(4)]
    accent = {"spice": (255, 232, 170), "smuggled": (88, 168, 255), "contaminated": (155, 227, 109)}[kind]
    for (x0, y0) in veins:
        L = int(rng.integers(5, 11))
        for i in range(L):
            x, y = (x0 + i) % n, (y0 + i) % n
            r, g_, b, a = px[x, y]
            px[x, y] = tuple(int(r * .35 + accent[0] * .65) if j == 0 else int(g_ * .35 + accent[1] * .65) if j == 1 else int(b * .35 + accent[2] * .65) for j in range(3)) + (255,)
    if face == "top":
        # inset plate with hex-ish frame
        for i in range(2, n - 2):
            for (x, y) in ((i, 2), (i, n - 3), (2, i), (n - 3, i)):
                r, g_, b, a = px[x, y]
                px[x, y] = (int(r * .6), int(g_ * .6), int(b * .6), 255)
    if face == "bottom":
        img = Image.eval(img, lambda x: int(x * .78)) if False else img
        arr = np.asarray(img, dtype=np.float32); arr[..., :3] *= .72; img = Image.fromarray(arr.astype(np.uint8), "RGBA")
    if kind == "smuggled" and face == "side":
        # blue-black strap band (smuggler wrapping)
        for y in (n // 2 - 2, n // 2 - 1, n // 2, n // 2 + 1):
            for x in range(n):
                px[x, y] = (16, 26, 31, 255) if y not in (n // 2 - 2, n // 2 + 1) else (47, 127, 224, 255)
    return img

def suspicious_sand(stage, n=16):
    rng = np.random.default_rng(3)
    v = _seamless(_noise, n, 11, scale=2)
    v = (v - v.min()) / (v.max() - v.min())
    rgb = colorize(v, [(0, hexs('#c9b27a')), (.5, hexs('#dcc68f')), (1, hexs('#ecdcaa'))])
    img = Image.fromarray(rgb.astype(np.uint8), "RGB").convert("RGBA")
    px = img.load()
    count = [0, 5, 11, 20][stage]
    pts = rng.choice(n * n, size=count, replace=False)
    for p in pts:
        x, y = int(p % n), int(p // n)
        px[x, y] = (255, 171, 61, 255) if rng.random() > .35 else (255, 224, 160, 255)
    return img
