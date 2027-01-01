"""Dune machine textures in vanilla Minecraft style: 16x16, speckled block faces, bevelled frames, hand-placed motifs.

Each machine is a vanilla counterpart re-clad in Arrakis materials (sandstone, brass, Ix steel, deepslate, spruce,
spice). The script writes every texture of the machine-redesign overlay; file names never change.
"""
import struct
import sys
import zlib
from pathlib import Path

S = 16  # drawing grid; every grid cell is painted as 2x2 pixels on the 32px tile
N = 32
VANILLA = Path(__file__).resolve().parents[1] / "network/resource-pack/vanilla-art/overlay/assets/minecraft/textures/block"
PAL = {
    "sand": [(168, 150, 104), (190, 172, 122), (212, 194, 142), (226, 210, 160), (238, 226, 184)],
    "brass": [(104, 58, 32), (146, 84, 44), (184, 112, 58), (210, 140, 76), (232, 172, 104)],
    "steel": [(40, 48, 58), (58, 68, 80), (80, 92, 106), (106, 120, 134), (138, 152, 164)],
    "deep": [(24, 24, 30), (36, 36, 44), (48, 48, 58), (62, 62, 74), (78, 78, 92)],
    "spruce": [(62, 44, 24), (84, 60, 34), (108, 78, 44), (130, 96, 56), (150, 114, 68)],
    "spice": [(140, 54, 12), (186, 84, 18), (228, 120, 28), (250, 160, 48), (255, 204, 96)],
    "water": [(26, 62, 104), (40, 92, 142), (62, 126, 178), (104, 170, 210), (170, 214, 238)],
    "red": [(110, 24, 22), (152, 36, 30), (190, 54, 42), (216, 84, 60), (236, 124, 96)],
    "green": [(30, 70, 50), (44, 100, 66), (64, 132, 84), (96, 164, 108), (140, 196, 140)],
    "wine": [(52, 14, 36), (84, 22, 54), (120, 34, 74), (156, 58, 100), (196, 100, 140)],
    "gold": [(150, 112, 40), (190, 148, 56), (222, 184, 84), (240, 212, 124), (252, 238, 176)],
    "ice": [(120, 164, 196), (156, 200, 226), (190, 228, 244), (220, 244, 252), (246, 252, 255)],
}
G = {
    "k": (14, 12, 16), "K": (28, 26, 32), "d": PAL["deep"][1], "D": PAL["deep"][3],
    "s": PAL["steel"][1], "S": PAL["steel"][2], "T": PAL["steel"][3], "t": PAL["steel"][4],
    "m": PAL["brass"][0], "b": PAL["brass"][1], "B": PAL["brass"][2], "c": PAL["brass"][3], "C": PAL["brass"][4],
    "n": PAL["spice"][0], "o": PAL["spice"][1], "O": PAL["spice"][2], "y": PAL["spice"][3], "Y": PAL["spice"][4],
    "U": PAL["water"][0], "u": PAL["water"][1], "w": PAL["water"][2], "W": PAL["water"][3], "v": PAL["water"][4],
    "p": PAL["red"][0], "q": PAL["red"][1], "r": PAL["red"][2], "R": PAL["red"][3],
    "h": PAL["green"][1], "g": PAL["green"][2], "G": PAL["green"][3],
    "j": PAL["sand"][0], "x": PAL["sand"][1], "e": PAL["sand"][2], "X": PAL["sand"][3], "z": PAL["sand"][4],
    "L": PAL["spruce"][0], "l": PAL["spruce"][1], "f": PAL["spruce"][2], "F": PAL["spruce"][3],
    "V": PAL["wine"][0], "M": PAL["wine"][1], "N": PAL["wine"][2], "P": PAL["wine"][3], "Q": PAL["wine"][4],
    "1": PAL["gold"][0], "2": PAL["gold"][1], "3": PAL["gold"][2], "4": PAL["gold"][3], "5": PAL["gold"][4],
    "H": PAL["ice"][1], "i": PAL["ice"][2], "I": PAL["ice"][3], "J": PAL["ice"][4],
}


def noise(x, y, seed):
    v = (x * 374761393 + y * 668265263 + seed * 2246822519) & 0xFFFFFFFF
    v = ((v ^ (v >> 13)) * 1274126177) & 0xFFFFFFFF
    return (v ^ (v >> 16)) & 0xFF


class Tile:
    def __init__(self):
        self.px = [[(0, 0, 0)] * N for _ in range(N)]

    def put(self, x, y, color):
        if 0 <= x < S and 0 <= y < S:
            for j in (0, 1):
                for i in (0, 1):
                    self.px[2 * y + j][2 * x + i] = color

    def get(self, x, y):
        return self.px[2 * y][2 * x]

    def rect(self, x, y, w, h, color):
        for j in range(y, y + h):
            for i in range(x, x + w):
                self.put(i, j, color)

    def art(self, rows, x=None, y=None, mirror=False, dark=None):
        """Draw rows of legend letters ('.' keeps what is underneath); mirror=True treats rows as the left half."""
        if mirror:
            rows = [r + r[::-1] for r in rows]
        width = max(len(r) for r in rows)
        x = (S - width) // 2 if x is None else x
        y = (S - len(rows)) // 2 if y is None else y
        legend = G
        if dark:  # outlines take the body's own darkest shades, like vanilla block details
            legend = dict(G, k=PAL[dark][0], K=PAL[dark][0], d=PAL[dark][1])
        for j, row in enumerate(rows):
            for i, ch in enumerate(row):
                if ch != ".":
                    self.put(x + i, y + j, legend[ch])
        return self

    def png(self):
        raw = b"".join(b"\x00" + b"".join(bytes(c) + b"\xff" for c in row) for row in self.px)

        def chunk(tag, data):
            body = tag + data
            return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)

        return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", N, N, 8, 6, 0, 0, 0))
                + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def mix(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def load(name):
    from PIL import Image
    img = Image.open(VANILLA / f"{name}.png").convert("RGBA").crop((0, 0, N, N))
    t = Tile()
    for y in range(N):
        for x in range(N):
            t.px[y][x] = img.getpixel((x, y))[:3]
    return t


def ramp(p, v):
    v = max(0.0, min(1.0, v)) * 4
    i = min(3, int(v))
    return mix(p[i], p[i + 1], v - i)


def remap(t, mat):
    """Gradient-map a vanilla texture onto a Dune material, keeping its shapes and shading; fire stays fire."""
    p = PAL[mat]
    lums = [(0.3 * r + 0.59 * g + 0.11 * b) for row in t.px for r, g, b in row]
    lo, hi = min(lums), max(lums)
    out = Tile()
    for y in range(N):
        for x in range(N):
            r, g, b = t.px[y][x]
            if r > 190 and b < 110 and r - b > 90:
                out.px[y][x] = (r, g, b)
            else:
                out.px[y][x] = ramp(p, ((0.3 * r + 0.59 * g + 0.11 * b) - lo) / max(1, hi - lo))
    return out


BASE = {"sand": "sandstone", "steel": "iron_block", "deep": "deepslate", "brass": "copper_block",
        "spice": "orange_terracotta", "water": "blue_ice"}


def stone(mat, seed, strata=False):
    return load("spruce_planks") if mat == "spruce" else remap(load(BASE[mat]), mat)


def plate(mat, seed):
    t, p = stone(mat, seed), PAL[mat]
    for i in range(S):
        t.put(i, 0, mix(t.get(i, 0), p[4], .35)); t.put(0, i, mix(t.get(0, i), p[4], .35))
        t.put(i, S - 1, mix(t.get(i, S - 1), p[0], .5)); t.put(S - 1, i, mix(t.get(S - 1, i), p[0], .5))
    return t


def bricks(mat, seed):
    return remap(load("cut_sandstone"), mat)


def planks(seed):
    return load("spruce_planks")


def hoop(t, y):
    p = PAL["brass"]
    for x in range(S):
        t.put(x, y, p[3]); t.put(x, y + 1, p[2]); t.put(x, y + 2, p[0])
    return t


def rivets(t, inset=1):
    c = PAL["brass"][4]
    for x, y in ((inset, inset), (S - 1 - inset, inset), (inset, S - 1 - inset), (S - 1 - inset, S - 1 - inset)):
        t.put(x, y, c)
    return t


def grille(t, y0, rows, x0=3, x1=12, mat="deep"):
    p = PAL[mat]
    for r in range(rows):
        for x in range(x0, x1 + 1):
            t.put(x, y0 + r * 2, p[0]); t.put(x, y0 + r * 2 + 1, p[3])
    return t


# ---- machine families -----------------------------------------------------------------------------------------
# half-width motifs (left half, mirrored), 12 columns wide when drawn
MOTIF = {
    "battery_box": ("steel", ["kkkkkk", "kSSSSS", "kSddd.", "kSdoOO", "kSdOYY", "kSdOYY", "kSdoOO", "kSddd.", "kSSSSS", "kkkkkk"]),
    "power_transformer": ("steel", ["kkkkkk", "kbBcBk", "kBcCcB", "kbBcBk", "kdddkk", "kbBcBk", "kBcCcB", "kbBcBk", "kkkkkk"]),
    "solar_panel": ("steel", ["kkkkkk", "kuwwuk", "kuWWwk", "kuwwuk", "kkkkkk", "kuwwuk", "kuWWwk", "kuwwuk", "kkkkkk"]),
    "fusion_reactor": ("steel", ["..kkkk", ".kSSSS", "kSdddd", "kSdYyy", "kSdyOO", "kSdyOn", "kSdyOO", "kSdYyy", "kSdddd", ".kSSSS", "..kkkk"]),
    "cold_fusion_reactor": ("steel", ["..kkkk", ".kSSSS", "kSdddd", "kSdJII", "kSdIwW", "kSdIwU", "kSdIwW", "kSdJII", "kSdddd", ".kSSSS", "..kkkk"]),
    "quarry": ("brass", ["kkkkkk", "kddddd", "kdSsSs", "kdkkkk", "kdkSSS", "kdkkSS", "kdkkkS", "kdkkkT", "kddddd", "kkkkkk"]),
    "lava_harvester": ("steel", ["kkkkkk", "kddddd", "kdnnoo", "kdonOY", "kdOYyO", "kdnoOO", "kddddd", "kkkkkk"]),
    "fluid_pump": ("steel", ["kkkkkk", "kdddbB", "kddkkB", "kddkWW", "kddkWv", "kddkWv", "kddkWW", "kddkkB", "kdddbB", "kkkkkk"]),
    "ice_maker": ("steel", ["kkkkkk", "kdddII", "kddIiI", "kdIiII", "kdiIJJ", "kdIiII", "kddIiI", "kdddII", "kkkkkk"]),
    "dehumidifier": ("sand", ["kkkkkk", "kddddd", "kdSTST", "kdkkkk", "kdSTST", "kdkkkk", "kdSTST", "kdddww", "kdddWW", "kkkkkk"]),
    "windtrap": ("sand", ["kkkkkk", "kxkxkx", "kjkjkj", "kxkxkx", "kjkjkj", "kxkxkx", "kjkjkj", "kxkxkx", "kkkkkk"]),
    "chopblock": ("spruce", ["kkkkkk", "kffffF", "kfkkkk", "kfkTTT", "kfkTtT", "kfkkkk", "kffffF", "kkkkkk"]),
    "industrial_incinerator": ("deep", ["kkkkkk", "knnnnn", "knKKKK", "knKoOO", "knKOYy", "knKoOY", "knKKoo", "knnnnn", "kkkkkk"]),
    "voidring_ender_chest": ("deep", ["kkkkkk", "kddddd", "kdWWWW", "kdWvkk", "kdWkkw", "kdWvkk", "kdWWWW", "kddddd", "kkkkkk"]),
    "insulated_cable": ("deep", ["kkkk", "kddd", "kdBB", "kdBC", "kdBC", "kdBB", "kddd", "kkkk"]),
}


def power_front(name, seed):
    mat, rows = MOTIF[name]
    t = plate(mat, seed)
    t.art(rows[1:-1], mirror=True, dark=mat)
    return t


def power_side(name, seed):
    return plate(MOTIF[name][0], seed)


def power_back(name, seed):
    mat = MOTIF[name][0]
    t = plate(mat, seed)
    t.art(["kkkk", "kddk", "kddk", "kkkk"], x=6, y=6, dark=mat)
    return t


def power_top(name, seed):
    mat = MOTIF[name][0]
    t, p = stone(mat, seed), PAL[mat]
    for i in range(S):
        for k in (0, 1):
            t.put(i, k, p[3 - k]); t.put(k, i, p[3 - k]); t.put(i, S - 1 - k, p[k]); t.put(S - 1 - k, i, p[k])
    return t


def bottom(seed):
    return plate("deep", seed)


COOKER = {"furnace": ("furnace", "sand"), "blast": ("blast_furnace", "steel"), "smoker": ("smoker", "brass")}


def cooker(kind, seed, lit):
    """The vanilla furnace face itself, re-clad in Dune material with a brass lintel and spice fire."""
    vanilla, mat = COOKER[kind]
    t = remap(load(f"{vanilla}_front_on" if lit else f"{vanilla}_front"), mat)
    for x in range(S):
        t.put(x, 0, PAL["brass"][3]); t.put(x, 1, PAL["brass"][2])
    return t


def cooker_side(kind, seed):
    vanilla, mat = COOKER[kind]
    t = remap(load(f"{vanilla}_side"), mat)
    for x in range(S):
        t.put(x, 0, PAL["brass"][3]); t.put(x, 1, PAL["brass"][2])
    return t


def cooker_top(kind, seed):
    vanilla, mat = COOKER[kind]
    t = remap(load(f"{vanilla}_top"), mat)
    for i in range(S):
        for k in (0, 1):
            t.put(i, k, PAL["brass"][3 - k]); t.put(k, i, PAL["brass"][3 - k])
            t.put(i, S - 1 - k, PAL["brass"][k]); t.put(S - 1 - k, i, PAL["brass"][k])
    return t


def cellar_vat(kind, face):
    """Wine Aging and Champenoise machines: a cellar vault of deepslate brick with a brass-framed glass window onto
    the liquid, not a wooden cask."""
    t = remap(load("deepslate_bricks"), "deep")
    p = PAL["brass"]
    if face == "side":
        for x in range(S):
            t.put(x, 7, p[3]); t.put(x, 8, p[2])
        return t
    if face == "top":
        t.art(["bbbbbbbb", "bccccccb", "bcddddcb", "bcdBBdcb", "bcdBBdcb", "bcddddcb", "bccccccb", "bbbbbbbb"], x=4, y=4)
        return t
    liquid = ["MMMMMM", "MNNNNN", "MNPPPN", "MNPQPN", "MNPPPN", "MNNNNN"] if kind == "wine" else \
             ["333333", "344444", "345454", "344544", "345454", "344444"]
    t.art(["CccccccC", "cbbbbbbc", "cb....bc", "cb....bc", "cb....bc", "cb....bc", "cb....bc", "cbbbbbbc", "CccccccC"], x=4, y=2)
    t.art(liquid, x=5, y=4)
    t.art(["bBb", ".b."], x=6, y=12)  # tap
    return t


def tnt(kind, face, seed):
    mat = {"quarry": "brass", "mining": "sand", "deep_quarry": "deep", "survey": "water", "spice_infused": "spice"}[kind]
    p, t = PAL[mat], stone(mat, seed)
    if face == "top":
        t.rect(5, 5, 6, 6, PAL["deep"][1])
        t.art(["kkkk", "kSSk", "kSSk", "kkkk"], x=6, y=6)
        t.put(8, 7, G["O"]); t.put(8, 8, G["y"])
        return t
    for x in range(S):
        t.put(x, 0, p[0]); t.put(x, S - 1, p[0])
    for y in range(S):
        if y % 5 == 4:
            for x in range(S):
                t.put(x, y, p[0])
    band = PAL["sand"] if kind != "mining" else PAL["deep"]
    t.rect(0, 5, S, 6, band[3])
    for x in range(S):
        t.put(x, 5, band[2]); t.put(x, 10, band[1])
    if face == "front":
        glyph = {
            "quarry": ["kkk.kkk", "k.k.k.k", "kkk.kkk"], "mining": ["k.k.k.k", "k.kkk.k", "k.k.k.k"],
            "deep_quarry": ["kk.kk.kk", "k.k.k..k", "kk.kk.kk"], "survey": [".kkkk.", "..kk..", ".kkkk."],
            "spice_infused": ["..nn..", ".nOOn.", "..nn.."]}[kind]
        t.art(glyph, y=6)
    return t


def wood_machine(name, seed, face):
    """Kitchen workshops: spruce bodies with brass hoops, like vanilla barrels and composters."""
    if face == "top":
        t = planks(seed)
        t.art(["bbbbbbbb", "bkkkkkkb", "bkLLLLkb", "bkLLLLkb", "bkkkkkkb", "bbbbbbbb"], x=4, y=5)
        return t
    t = planks(seed)
    if face == "front":
        motif = {
            "wine_aging_barrel": ["..kkkk..", ".kLLLLk.", "kLfffFLk", "kLfkkfLk", "kLfffFLk", ".kLLLLk."],
            "champenoise_barrel": ["..kkkk..", ".kLLLLk.", "kLfYYFLk", "kLfYYfLk", "kLfffFLk", ".kLLLLk."],
            "cheese_ager": ["..kkkk..", ".kyyyyk.", "kyOOOOyk", "kyOkkOyk", "kyOOOOyk", ".kyyyyk."],
            "fermenter": ["..kkkk..", ".kuwwuk.", "kuWvvWuk", "kuWkkWuk", "kuWvvWuk", ".kuwwuk."],
            "flour_mill": ["kkkkkkkk", "kXXXXXXk", "kXkeekXk", "kXkeekXk", "kXXXXXXk", "kkkkkkkk"],
            "dough_maker": ["kkkkkkkk", "kzzzzzzk", "kzXkkXzk", "kzXkkXzk", "kzzzzzzk", "kkkkkkkk"],
        }[name]
        t.art(motif, y=5, dark="spruce")
    return t


def vt(name, mat=None):
    t = load(name)
    return remap(t, mat) if mat else t


# machine -> face -> (vanilla texture, Dune material or None to keep the vanilla colours).
# Every machine is a real vanilla machine face re-clad in Arrakis materials.
def fam(front, side, top, back=None, bottom=None, mat=None):
    return {"front": (front, mat), "side": (side, mat), "top": (top, mat),
            "back": (back or side, mat), "bottom": (bottom or top, mat)}


MACHINES = {
    "tekkit/battery_box": {**fam("copper_bulb_lit", "cut_copper", "copper_grate"), "back": ("cut_copper", None)},
    "tekkit/power_transformer": fam("observer_front", "observer_side", "observer_top", "observer_back_on", mat="steel"),
    "tekkit/solar_panel": fam("daylight_detector_side", "daylight_detector_side", "daylight_detector_top"),
    "tekkit/fusion_reactor": fam("respawn_anchor_side4", "respawn_anchor_side0", "respawn_anchor_top", bottom="respawn_anchor_bottom"),
    "tekkit/cold_fusion_reactor": fam("respawn_anchor_side4", "respawn_anchor_side0", "respawn_anchor_top", bottom="respawn_anchor_bottom", mat="ice"),
    "tekkit/quarry": fam("dropper_front", "furnace_side", "furnace_top", mat="brass"),
    "tekkit/lava_harvester": fam("dispenser_front", "furnace_side", "furnace_top", mat="spice"),
    "tekkit/fluid_pump": fam("dropper_front", "furnace_side", "furnace_top", mat="water"),
    "tekkit/ice_maker": fam("dispenser_front", "furnace_side", "furnace_top", mat="ice"),
    "tekkit/dehumidifier": fam("observer_front", "observer_side", "observer_top", "observer_back", mat="sand"),
    "tekkit/windtrap": fam("copper_grate", "piston_side", "piston_top", mat="sand"),
    "tekkit/chopblock": fam("fletching_table_front", "fletching_table_side", "fletching_table_top", bottom="spruce_planks"),
    "tekkit/industrial_incinerator": fam("blast_furnace_front_on", "blast_furnace_side", "blast_furnace_top", mat="deep"),
    "tekkit/insulated_cable": fam("exposed_cut_copper", "exposed_cut_copper", "exposed_cut_copper"),
    "tekkit/voidring_ender_chest": fam("crying_obsidian", "obsidian", "obsidian"),
    "tekkit/electric_furnace": fam("furnace_front", "furnace_side", "furnace_top", mat="sand"),
    "tekkit/electric_blast_furnace": fam("blast_furnace_front", "blast_furnace_side", "blast_furnace_top", mat="steel"),
    "tekkit/electric_smoker": fam("smoker_front", "smoker_side", "smoker_top", mat="brass"),
    "workshop/batbox": fam("furnace_front_on", "furnace_side", "furnace_top", mat="brass"),
    "workshops/dough_maker": fam("crafting_table_front", "crafting_table_side", "crafting_table_top", mat="sand"),
    "workshops/fermenter": fam("composter_side", "composter_side", "composter_top", mat="green"),
    "workshops/flour_mill": fam("grindstone_side", "stonecutter_side", "stonecutter_top", mat="sand"),
    "regional/cheese_ager": fam("smoker_front", "smoker_side", "smoker_top", mat="sand"),
    "spice_harvester": fam("dispenser_front", "furnace_side", "piston_top", mat="spice"),
    "ixian_farm_dock": fam("dropper_front", "piston_side", "hopper_top", mat="steel"),
}
LIT = {"tekkit/electric_furnace": "furnace_front_on", "tekkit/electric_blast_furnace": "blast_furnace_front_on",
       "tekkit/electric_smoker": "smoker_front_on"}
TNT = {"quarry": "brass", "mining": "sand", "deep_quarry": "deep", "survey": "water", "spice_infused": "spice"}
SINGLES = {
    "speed_hopper_1": ("hopper_outside", "sand"), "speed_hopper_2": ("hopper_outside", "brass"),
    "speed_hopper_3": ("hopper_outside", "spice"), "dune_beacon_frame": ("cut_copper", None),
    "redstone_timer_front": ("copper_bulb_lit_powered", None), "coffee_brewer_front": ("jukebox_side", "spruce"),
}
FACE_NAMES = {"front", "back", "side", "top", "bottom"}


POWER_BLOCKS = ("tekkit/battery_box", "tekkit/power_transformer", "workshop/batbox")


def shaded(mat, seed, lo=1, hi=3):
    """Speckled body of one material, like a vanilla block face."""
    t = Tile()
    for y in range(S):
        for x in range(S):
            t.put(x, y, PAL[mat][lo + noise(x, y, seed) % (hi - lo + 1)])
    return t


def bevel(t, mat, light=4, dark=0):
    """One-cell bevelled edge: lit top-left, shaded bottom-right, like a vanilla block."""
    p = PAL[mat]
    for i in range(S):
        t.put(i, 0, p[light]); t.put(0, i, p[light]); t.put(i, S - 1, p[dark]); t.put(S - 1, i, p[dark])
    return t


SOCKET = ["kkkkkk", "kBccBk", "kcOOck", "kcOOck", "kBccBk", "kkkkkk"]


def socket(t, y=9):
    """The same brass cable socket on every face: any side takes power in and gives it out."""
    return t.art(SOCKET, x=5, y=y)


def batbox_face(face):
    """Tekkit Classic BatBox: a wooden crate strapped with metal, sockets on the faces, a charge gauge on the front."""
    t = Tile()
    for y in range(S):
        for x in range(S):
            plank = (y // 4) % 2
            t.put(x, y, PAL["spruce"][2 + (noise(x, y, 11 + plank) % 3) - (1 if y % 4 == 3 else 0)])
    for y in range(S):  # seams between planks
        if y % 4 == 3:
            for x in range(S):
                t.put(x, y, PAL["spruce"][0])
    if face == "top":
        t.rect(2, 2, 12, 12, PAL["steel"][2]); t.rect(3, 3, 10, 10, PAL["steel"][1])
        for x in (4, 7, 10):
            t.art(["kkk", "kCk", "kBk"], x=x, y=6)
        bevel(t, "steel")
        return t
    for y in range(S):  # riveted metal corner posts and bands
        for x in (0, 1, 14, 15):
            t.put(x, y, PAL["steel"][2 if x in (0, 14) else 1])
    for x in range(S):
        t.put(x, 0, PAL["steel"][3]); t.put(x, 15, PAL["steel"][0])
    for y in (3, 12):
        t.put(0, y, PAL["steel"][4]); t.put(15, y, PAL["steel"][4])
    if face == "front":
        t.art(["kkkkkkkk", "kdddddsk", "kdYYOOsk", "kdYYOOsk", "kdddddsk", "kkkkkkkk"], x=4, y=2)  # charge gauge
        return socket(t, 9)
    return socket(t, 5)


def storage_face(face):
    """Tekkit Classic MFE-style storage box: a bolted steel case with a window of spice battery cells."""
    t = shaded("steel", 21)
    bevel(t, "steel")
    if face == "top":
        t.rect(2, 2, 12, 12, PAL["steel"][1])
        for x in (3, 6, 9):
            for y in (3, 8):
                t.art(["kkk", "kCk", "kBk", "kkk"], x=x, y=y)
        return t
    for x, y in ((1, 1), (14, 1), (1, 14), (14, 14)):
        t.put(x, y, PAL["brass"][4])
    t.art(["kkkkkkkkkkkk", "kddddddddddk", "kdoOoOoOoOdk", "kdYOYOYOYOdk", "kdoOoOoOoOdk", "kkkkkkkkkkkk"],
          x=2, y=2)
    return socket(t, 9)


def transformer_face(face):
    """Tekkit Classic transformer: a steel case with a copper-wound coil core between two terminals."""
    t = shaded("steel", 31)
    bevel(t, "steel")
    if face == "top":
        for i, c in enumerate(("kkkkkkkk", "kBBBBBBk", "kBkkkkBk", "kBkCCkBk", "kBkCCkBk", "kBkkkkBk", "kBBBBBBk", "kkkkkkkk")):
            t.art([c], x=4, y=4 + i)
        return t
    t.art(["kkkkkkkkkkkk", "kcBcBcBcBcBk", "kbmbmbmbmbmk", "kBcBcBcBcBck", "kbmbmbmbmbmk", "kcBcBcBcBcBk",
           "kkkkkkkkkkkk"], x=2, y=2)  # copper windings
    return socket(t, 10)


def workshop_pair(face, grinder=False, lit=False):
    """Copper kiln door vs. twin steel crushers, with matching lid and side markings."""
    t = bevel(shaded("steel", 81 if grinder else 47, 2, 3), "steel")
    ink, shadow, plate, silver, white = [(19, 23, 31), (42, 48, 57), (91, 103, 112),
                                         (166, 182, 183), (220, 228, 213)]
    dark, accent, light = ((24, 75, 79), (43, 162, 162), (125, 229, 212)) if grinder else (
        (103, 49, 29), (201, 102, 47), (255, 178, 86))
    for x in (1, 14):
        for y in (1, 14):
            t.put(x, y, white)
    t.rect(2, 1, 12, 1, accent)
    t.rect(2, 14, 12, 1, dark)
    if grinder:
        if face in ("top", "front"):
            t.rect(1, 3, 14, 10, shadow)
            t.rect(2, 4, 12, 8, ink)
            for x in range(3, 7):
                for y in range(4, 12):
                    # Opposing stepped teeth on the two drums.
                    c = (silver, white, plate, shadow)[(y + x // 2) % 4]
                    t.put(x, y, c)
                    t.put(15-x, y, c)
                t.put(x, 3, light)
                t.put(15-x, 3, light)
            for y in range(5, 12, 3):
                t.put(7, y, silver)
                t.put(8, y+1, plate)
            if face == "front":
                t.rect(3, 11, 10, 2, dark)
                t.rect(4, 11, 8, 1, ink)
                t.rect(5, 12, 6, 1, accent)
        else:
            for x in (3, 7, 11):
                t.rect(x, 3, 2, 10, shadow)
                t.rect(x, 4, 1, 8, ink)
                t.rect(x+1, 5, 1, 6, accent)
                t.put(x+1, 5, light)
    elif face == "front":
        t.rect(2, 3, 12, 9, dark)
        t.rect(3, 2, 10, 10, accent)
        t.rect(4, 3, 8, 1, light)
        t.rect(3, 5, 10, 6, ink)
        t.rect(4, 4, 8, 6, ink)
        if lit:
            for i, height in enumerate((2, 4, 3, 5, 6, 3, 4, 2)):
                t.rect(4+i, 10-height, 1, height, (221, 62, 16))
                t.rect(4+i, 11-height, 1, height-1, (255, 159, 24))
                t.put(4+i, 9, (255, 241, 134))
        else:
            t.rect(4, 6, 8, 3, shadow)
            t.rect(5, 7, 6, 1, plate)
        t.rect(3, 10, 10, 1, dark)
        for x in range(4, 13, 2):
            t.rect(x, 12, 1, 2, ink)
    elif face == "top":
        t.rect(2, 3, 12, 10, dark)
        t.rect(3, 4, 10, 8, ink)
        for y in (5, 7, 9):
            t.rect(4, y, 8, 1, accent)
            t.rect(5, y, 6, 1, light)
    else:
        for y in (4, 7, 10):
            t.rect(3, y, 10, 2, ink)
            t.rect(3, y, 10, 1, accent)
    return t


def build():
    out, base = {}, "textures/block/"
    for key, faces in MACHINES.items():
        for face, (vanilla, mat) in faces.items():
            if key.startswith("tekkit/") and key.split("/")[1] in ("insulated_cable",) and face in ("back", "bottom"):
                continue
            if key == "workshop/batbox" and face in ("back", "bottom"):
                continue
            if key.startswith(("workshops/", "regional/")) and face in ("back", "bottom"):
                continue
            if key == "spice_harvester" or key == "ixian_farm_dock":
                path = f"{base}{key}_{face}.png"
            else:
                path = f"{base}{key}_{face}.png"
            out[path] = vt(vanilla, mat)
    for key, draw in (("workshop/batbox", batbox_face), ("tekkit/battery_box", storage_face),
                      ("tekkit/power_transformer", transformer_face)):
        for face in ("front", "side", "back", "top"):
            path = f"{base}{key}_{face}.png"
            if path in out:
                out[path] = draw("side" if face == "back" else face)
    for key, lit in LIT.items():
        mat = MACHINES[key]["front"][1]
        out[f"{base}{key}_lit_front.png"] = vt(lit, mat)
    for face in ("front", "side", "top"):
        out[f"{base}workshops/flour_mill_{face}.png"] = workshop_pair(face, grinder=True)
        out[f"{base}tekkit/electric_furnace_{face}.png"] = workshop_pair(face)
    out[base+"tekkit/electric_furnace_back.png"] = workshop_pair("side")
    out[base+"tekkit/electric_furnace_lit_front.png"] = workshop_pair("front", lit=True)
    for kind, mat in TNT.items():
        for face, vanilla in (("front", "tnt_side"), ("side", "tnt_side"), ("top", "tnt_top")):
            out[f"{base}tekkit/{kind}_tnt_{face}.png"] = vt(vanilla, mat)
    for name, (vanilla, mat) in SINGLES.items():
        out[f"{base}{name}.png"] = vt(vanilla, mat)
    for name, kind in (("wine_aging_barrel", "wine"), ("champenoise_barrel", "gold")):
        for face in ("front", "side", "top"):
            out[f"{base}regional/{name}_{face}.png"] = cellar_vat(kind, face)
    return out


def main():
    root = Path(sys.argv[1])
    for rel, tile in build().items():
        target = root / rel
        if not target.exists() and "--new" not in sys.argv:
            continue  # only replace textures the pack already uses
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(tile.png())


if __name__ == "__main__":
    main()
