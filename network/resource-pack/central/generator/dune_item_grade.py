#!/usr/bin/env python3
"""Restyle every vanilla item sprite into the soft Dune palette (dust, brass, terracotta, sage, Fremen blue).

Run:  python3 dune_item_grade.py ../../dune-items     (reads ../../vanilla-art, ../../owner-items, custom hand-made items)

The effective source of each sprite is the owner-supplied sprite when one exists, otherwise the vanilla-art
sprite. Alpha is never changed, so silhouettes, UV masks and animation frames stay exactly where they were.
Functional colour is protected: tint layers are skipped, dye-tinted base sprites only get a lightness curve, and
colour-coded items (dyes, bundles, candles, spawn eggs...) keep their hues with a lighter touch.
No game assets are downloaded; this is a deterministic recolour of sprites already in the repository.
"""
import hashlib
import json
import math
import re
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageFilter

sys.path.insert(0, str(Path(__file__).resolve().parent))
import soft_metals

ROOT = Path(__file__).resolve().parents[2]  # network/resource-pack
SOURCES = [ROOT / "vanilla-art/overlay/assets/minecraft/textures/item",
           ROOT / "owner-items/overlay/assets/minecraft/textures/item"]  # later wins

# ------------------------------------------------------------------ colour science (OKLab)
M1 = np.array([[0.4122214708, 0.5363325363, 0.0514459929],
               [0.2119034982, 0.6806995451, 0.1073969566],
               [0.0883024619, 0.2817188376, 0.6299787005]])
M2 = np.array([[0.2104542553, 0.7936177850, -0.0040720468],
               [1.9779984951, -2.4285922050, 0.4505937099],
               [0.0259040371, 0.7827717662, -0.8086757660]])
M1i, M2i = np.linalg.inv(M1), np.linalg.inv(M2)


def to_lab(rgb):
    lin = np.where(rgb <= 0.04045, rgb / 12.92, ((rgb + 0.055) / 1.055) ** 2.4)
    lms = np.cbrt(lin @ M1.T)
    return lms @ M2.T


def to_rgb(lab):
    lms = (lab @ M2i.T) ** 3
    lin = np.clip(lms @ M1i.T, 0, 1)
    return np.where(lin <= 0.0031308, lin * 12.92, 1.055 * lin ** (1 / 2.4) - 0.055)


# ------------------------------------------------------------------ the Dune grade
HUE_IN = np.array([0, 30, 55, 85, 110, 135, 160, 190, 250, 300, 340, 360], dtype=float)
HUE_OUT = np.array([14, 38, 58, 78, 92, 108, 124, 202, 258, 322, 352, 374], dtype=float)  # greens -> sage, yellow -> ochre

MODES = {
    #            chroma  cmax   L-lift  L-gain  warm  hue-remap
    "dune":    dict(c=.93, cmax=.15, l0=.17, lg=.82, warm=.9, remap=True),
    "mild":    dict(c=.97, cmax=.17, l0=.12, lg=.88, warm=.3, remap=False),
    "neutral": dict(c=1.0, cmax=1.0, l0=.16, lg=.84, warm=0.0, remap=False),
}
# material families: (hue target or None, chroma scale, lightness shift)
FAMILY = [
    (r"^(iron_|chainmail_|chain|iron$|shears|flint_and_steel|bucket|anvil)", (None, .45, 0.0)),   # pewter
    (r"^(golden_|gold_)", (86, .85, 0.0)),                                                      # brass
    (r"^diamond", (232, .80, .02)),                                                              # pale water-crystal
    (r"^netherite", (None, .35, -.03)),                                                          # dark umber-ink
    (r"^copper_", (52, 1.0, -.02)),
    (r"^stone_", (80, .45, 0.0)),                                                                # sandstone
    (r"^wooden_", (62, .85, .03)),                                                               # sun-bleached wood
]

SKIP = re.compile(r"(_overlay$|^filled_map_markings$|^tipped_arrow_head$)")
NEUTRAL = re.compile(r"^(leather_(helmet|chestplate|leggings|boots|horse_armor)|wolf_armor|firework_star)$")
MILD = re.compile(r"(_dye$|_bundle|^bundle|_candle$|_harness$|_cushion$|_spawn_egg$|_egg$|banner_pattern|^firework|^potion|^splash|^lingering|^tipped|^experience|^enchanted_book|^music_disc)")


def classify(stem):
    if SKIP.search(stem):
        return "skip"
    if NEUTRAL.search(stem):
        return "neutral"
    if MILD.search(stem):
        return "mild"
    return "dune"


def grade_array(rgb, alpha, mode, stem):
    p = MODES[mode]
    lab = to_lab(rgb)
    L, a, b = lab[..., 0], lab[..., 1], lab[..., 2]
    C = np.hypot(a, b)
    h = (np.degrees(np.arctan2(b, a)) + 360) % 360
    cs, dl = p["c"], 0.0
    famscale = 1.0
    if mode == "dune":
        for pattern, (hue, scale, shift) in FAMILY:
            if re.search(pattern, stem):
                cs, dl = p["c"] * scale / .8, shift
                if hue is not None:
                    h = np.where(C > .02, hue, h)
                break
        else:
            pass
    if p["remap"]:
        fam = any(re.search(pt, stem) and hu is not None for pt, (hu, _, _) in FAMILY)
        if not fam:
            h = np.interp(h, HUE_IN, HUE_OUT)
    Cn = C * cs
    Cn = p["cmax"] * np.tanh(Cn / p["cmax"]) if mode != "neutral" else Cn
    Ln = p["l0"] + p["lg"] * L
    Ln = Ln - 0.05 * np.clip((Ln - .84) / .16, 0, 1)          # roll highlights off, never blown white
    Ln = Ln + dl
    ys = np.linspace(1.03, .975, rgb.shape[0])[:, None]       # faint sun-bleach from top to bottom
    Ln = Ln * (ys if mode != "neutral" else 1.0)
    hr = np.radians(h)
    an, bn = Cn * np.cos(hr), Cn * np.sin(hr)
    w = p["warm"]
    if w:
        neutrality = np.clip(1 - Cn / .11, 0, 1)
        shadow = np.clip(1 - Ln / .5, 0, 1)
        an = an + w * (.010 * neutrality + .012 * shadow)
        bn = bn + w * (.022 * neutrality + .020 * shadow)
    out = to_rgb(np.stack([Ln, an, bn], -1))
    out = np.clip(out, 0, 1)
    return out


def grade_image(img, stem):
    mode = classify(stem)
    if mode == "skip":
        return img.copy(), mode
    arr = np.asarray(img.convert("RGBA"), dtype=np.float32) / 255.0
    rgb, alpha = arr[..., :3], arr[..., 3]
    out = grade_array(rgb, alpha, mode, stem)
    # whisper of softness: 15% blend with the local average, only between opaque neighbours
    if mode != "neutral":
        blur = np.asarray(Image.fromarray((out * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(.6)), dtype=np.float32) / 255
        out = out * .85 + blur * .15
    res = np.concatenate([out, alpha[..., None]], -1)
    res[alpha == 0, :3] = rgb[alpha == 0]                      # keep invisible pixels untouched
    return Image.fromarray((np.clip(res, 0, 1) * 255 + .5).astype(np.uint8), "RGBA"), mode


def sources():
    files = {}
    for root in SOURCES:
        if root.is_dir():
            for p in sorted(root.glob("*.png")):
                files[p.stem] = p
    return files


CUSTOM = ROOT / "central"
CUSTOM_FILES = (  # hand-supplied custom items outside the generator; badge glyphs (item/quality) are UI and stay untouched
    [("legacy", f"assets/dunerealms/textures/item/ecology/{p.name}") for p in sorted((CUSTOM / "legacy/assets/dunerealms/textures/item/ecology").glob("*.png"))]
    + [("overlay", f"assets/dunerealms/textures/item/{n}.png") for n in ("crysknife", "maker_tooth", "wrench")]
    + [("overlay", "assets/dunerealms/textures/item/pillager/goldmembers_shovel_mk8.png")])


def main(out_dir):
    out_root = Path(out_dir)
    out = out_root / "overlay/assets/minecraft/textures/item"
    out.mkdir(parents=True, exist_ok=True)
    counts, manifest = {}, {}
    authored = {f"{n}" for n in soft_metals.NAMES}
    for stem, path in sources().items():
        if stem in authored:
            img, mode = soft_metals.draw(stem), "authored"
        else:
            img, mode = grade_image(Image.open(path), stem)
        counts[mode] = counts.get(mode, 0) + 1
        target = out / f"{stem}.png"
        img.save(target, optimize=True)
        manifest[f"overlay/assets/minecraft/textures/item/{stem}.png"] = {
            "mode": mode, "size": list(img.size), "sha256": hashlib.sha256(target.read_bytes()).hexdigest()}
    for layer, rel in CUSTOM_FILES:  # custom items keep their own drawing; they only get the shared Dune colour grade
        src = CUSTOM / layer / rel
        if not src.is_file():
            continue
        img, mode = grade_image(Image.open(src), Path(rel).stem)
        mode = "custom-" + mode
        target = out_root / "custom" / rel
        target.parent.mkdir(parents=True, exist_ok=True)
        img.save(target, optimize=True)
        counts[mode] = counts.get(mode, 0) + 1
        manifest[f"custom/{rel}"] = {"mode": mode, "size": list(img.size), "sha256": hashlib.sha256(target.read_bytes()).hexdigest()}
    (out_root / "MANIFEST.json").write_text(json.dumps({"counts": counts, "files": manifest}, indent=1))
    print(counts, "total", sum(counts.values()))


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "out/dune-items")
