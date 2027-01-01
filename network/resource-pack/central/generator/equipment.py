"""Equipment icons: tools, weapons, armour in one futuristic Dune style, tiered by quality and mark."""
import math
from dunelib import *

TOOLS = ["sword", "pickaxe", "axe", "shovel", "hoe", "bow", "crossbow", "mace", "trident"]
ARMOUR = ["helmet", "chestplate", "leggings", "boots", "elytra"]
TYPES = TOOLS + ARMOUR
HANDHELD = set(TOOLS)


def valid_marks():
    """(quality, mark) pairs exactly as EquipmentLoreStyle.valid() allows them."""
    out = []
    for m in range(15):
        out.append((QUALITY[m // 3], m))
    out.append(("mythic", 14))
    return out


class Tool:
    """Local tool coordinates (u along the tool from grip to head, v across) -> diagonal canvas."""
    def __init__(self, cv, k=0.78):
        self.cv, self.k = cv, k
        self.d = (math.sqrt(.5), -math.sqrt(.5))
        self.n = (math.sqrt(.5), math.sqrt(.5))

    def T(self, u, v):
        x = 27 + ((u - 32) * self.d[0] + v * self.n[0]) * self.k
        y = 33 + ((u - 32) * self.d[1] + v * self.n[1]) * self.k
        return (x, y)

    def P(self, pts):
        return [self.T(u, v) for u, v in pts]


def metal(cv, mask, tier, dark=False):
    top, bot = ("#2c5a4b", "#0a1f19") if not dark else ("#183c32", "#050f0c")
    cv.fill(mask, top, bot)
    cv.bevel(mask, .5, .45, 1.0)
    cv.edge(mask, QCOL[tier], .9, .95)


def inlay(cv, mask_or_pts, tier, width=1.2):
    pts = mask_or_pts
    m = cv.line(pts, width)
    cv.glow(m, QCOL[tier], 1.5 + tier * .35, .85 + tier * .03)
    cv.solid(m, mix(QCOL[tier], "#ffffff", .55))


def pips(cv, tier, count):
    for i in range(count):
        c = cv.circle(7 + i * 5.2, 57, 1.9)
        cv.glow(c, QCOL[tier], 1.4, 1)
        cv.solid(c, mix(QCOL[tier], "#ffffff", .5))


def aura(cv, tier):
    """higher tiers get a soft backlight and sparkles"""
    if tier >= 3:
        cv.glow(cv.circle(32, 32, 18 + tier * 1.5), QCOL[tier], 10, .12 + .05 * (tier - 3))
    if tier >= 4:
        sparkle(cv, 52, 12, 3.2, "#ffffff")
    if tier >= 5:
        sparkle(cv, 10, 22, 2.4, "#ffd9b0")
        sparkle(cv, 54, 44, 2.0, "#ffd9b0")


def handle(cv, t, tier, u0=0, u1=46):
    h = cv.poly(t.P([(u0, -3.2), (u1, -3.2), (u1, 3.2), (u0, 3.2)]))
    cv.fill(h, "#14342b", "#07120e")
    cv.edge(h, "gold2", .6, .9)
    for u in range(u0 + 6, u1 - 4, 9):
        cv.solid(cv.line(t.P([(u, -3.2), (u, 3.2)]), .8), "gold", .85)


def draw_tool(kind, tier, pip_count):
    cv = Cv(64)
    aura(cv, tier)
    t = Tool(cv)
    if kind == "sword":
        handle(cv, t, tier, 0, 17)
        pom = cv.circle(*t.T(1, 0), 3)
        cv.fill(pom, "gold3", "gold2")
        guard = cv.poly(t.P([(14, -14), (19, -16), (22, -13), (22, 13), (19, 16), (14, 14)]))
        metal(cv, guard, tier, True)
        blade = cv.poly(t.P([(22, -6.4), (55, -6.4), (66, 0), (55, 6.4), (22, 6.4)]))
        cv.fill(blade, "#dff7f1", "#6fa89c")
        cv.bevel(blade, .7, .4, 1.0)
        cv.edge(blade, QCOL[tier], .8, .9)
        inlay(cv, t.P([(25, 0), (58, 0)]), tier, 1.0)
    elif kind == "pickaxe":
        handle(cv, t, tier, 0, 56)
        outer, inner = [], []
        for i in range(-12, 13):
            q = i / 12
            outer.append((36 + 24 * (1 - q * q), 31 * q))
            inner.append((36 + 24 * (1 - q * q) - 13 * (1 - q * q) ** .8, 31 * q))
        head = cv.poly(t.P(outer + list(reversed(inner))))
        metal(cv, head, tier)
        inlay(cv, t.P([(u - 6 * (1 - (v / 31) ** 2), v * .8) for u, v in outer[3:-3]]), tier, 1.0)
        cv.solid(cv.circle(*t.T(50, 0), 3.6), "gold")
    elif kind == "axe":
        handle(cv, t, tier, 0, 58)
        head = cv.poly(t.P([(42, 3), (54, 3), (62, 6), (68, 15), (66, 29), (57, 37), (46, 33), (42, 20)]))
        metal(cv, head, tier)
        inlay(cv, t.P([(62, 10), (64, 20), (60, 30)]), tier, 1.1)
        cv.solid(cv.circle(*t.T(44, 0), 2.6), "gold")
    elif kind == "shovel":
        handle(cv, t, tier, 0, 40)
        grip = cv.poly(t.P([(0, -5.5), (4, -5.5), (4, 5.5), (0, 5.5)]))
        cv.fill(grip, "gold3", "gold2")
        blade = cv.poly(t.P([(36, -3), (44, -12), (60, -11), (69, 0), (60, 11), (44, 12), (36, 3)]))
        metal(cv, blade, tier)
        inlay(cv, t.P([(44, 0), (62, 0)]), tier, 1.0)
        for v in (-6.5, 6.5):
            cv.solid(cv.line(t.P([(46, v), (60, v * .8)]), .7), QCOL[tier], .7)
    elif kind == "hoe":
        handle(cv, t, tier, 0, 58)
        head = cv.poly(t.P([(44, -3.2), (62, -3.2), (67, 4), (66, 27), (56, 31), (56, 12), (44, 12)]))
        metal(cv, head, tier)
        inlay(cv, t.P([(62, 6), (61.5, 25)]), tier, 1.1)
    elif kind == "bow":
        pts = []
        for i in range(-12, 13):
            s = i / 12
            pts.append((50 - 28 * (1 - s * s), 29 * s))
        limb = cv.line(t.P(pts), 4.6)
        cv.fill(limb, "#2c5a4b", "#0a1f19")
        cv.bevel(limb, .5, .4, .9)
        cv.edge(limb, QCOL[tier], .7, .9)
        cv.solid(cv.line(t.P([pts[0], pts[-1]]), .8), mix(QCOL[tier], "#ffffff", .6))
        cv.solid(cv.circle(*t.T(22, 0), 3), "gold")
        inlay(cv, t.P([(26, -1), (58, 0)]), tier, .9)  # arrow
        cv.solid(cv.poly(t.P([(58, -2.2), (66, 0), (58, 2.2)])), "gold3")
    elif kind == "crossbow":
        handle(cv, t, tier, 0, 50)
        pts = [(44 + 8 * (s / 12) ** 2 * 1.0 + 2, 27 * s / 12) for s in range(-12, 13)]
        limb = cv.line(t.P(pts), 4.8)
        cv.fill(limb, "#2c5a4b", "#0a1f19")
        cv.edge(limb, QCOL[tier], .7, .9)
        cv.solid(cv.line(t.P([(pts[0][0] - 1, pts[0][1]), (30, 0), (pts[-1][0] - 1, pts[-1][1])]), .8), mix(QCOL[tier], "#ffffff", .6))
        inlay(cv, t.P([(30, 0), (60, 0)]), tier, .9)
        cv.solid(cv.poly(t.P([(60, -2.4), (67, 0), (60, 2.4)])), "gold3")
    elif kind == "mace":
        handle(cv, t, tier, 0, 46)
        cx, cy = t.T(55, 0)
        for i in range(8):
            a = math.radians(i * 45 + 22.5)
            sp = cv.poly([(cx + 9 * math.cos(a - .32), cy + 9 * math.sin(a - .32)), (cx + 17 * math.cos(a), cy + 17 * math.sin(a)), (cx + 9 * math.cos(a + .32), cy + 9 * math.sin(a + .32))])
            metal(cv, sp, tier)
        ball = cv.circle(cx, cy, 10.5)
        metal(cv, ball, tier)
        cv.glow(cv.circle(cx, cy, 4), QCOL[tier], 3, 1)
        cv.solid(cv.circle(cx, cy, 3.4), mix(QCOL[tier], "#ffffff", .6))
    elif kind == "trident":
        handle(cv, t, tier, 0, 52)
        for v in (-11, 11):
            pts = [(46, v * .35), (50, v), (60, v), (67, v * .9)]
            prong = cv.line(t.P([(46, 0)] + pts[1:]), 2.6)
            metal(cv, prong, tier)
            cv.solid(cv.poly(t.P([(66, v * .9 - 2), (72, v * .9), (66, v * .9 + 2)])), "gold3")
        mid = cv.poly(t.P([(50, -1.8), (66, -1.8), (73, 0), (66, 1.8), (50, 1.8)]))
        metal(cv, mid, tier)
        cv.solid(cv.line(t.P([(46, -11), (46, 11)]), 2.6), "gold")
    pips(cv, tier, pip_count)
    return cv.out()


def sym(cv, pts_left):
    """mirror a left-half outline to the right half on a 64 wide canvas"""
    return pts_left + [(64 - x, y) for x, y in reversed(pts_left)]


def draw_armour(kind, tier, pip_count):
    cv = Cv(64)
    aura(cv, tier)
    q = QCOL[tier]
    if kind == "helmet":
        left = [(32, 5), (22, 7), (13, 15), (9, 27), (9, 44), (13, 52), (21, 52), (21, 42), (26, 40)]
        body = cv.poly(sym(left)[:-1] if False else left + [(64 - x, y) for x, y in reversed(left)])
        metal(cv, body, tier)
        visor = cv.poly([(15, 28), (49, 28), (46, 35), (18, 35)])
        cv.fill(visor, "#02100b", "#02100b")
        cv.glow(visor, q, 2, .9)
        cv.solid(cv.line([(17, 31.5), (47, 31.5)], 1.6), mix(q, "#ffffff", .5))
        inlay(cv, [(32, 8), (32, 25)], tier, 1.2)
        cv.solid(cv.poly([(28, 6), (32, 2), (36, 6)]), "gold")
    elif kind == "chestplate":
        left = [(32, 12), (26, 10), (20, 7), (9, 12), (4, 24), (10, 32), (15, 30), (15, 57), (32, 57)]
        body = cv.poly(left + [(64 - x, y) for x, y in reversed(left)])
        metal(cv, body, tier)
        core = cv.poly(hexagon(32, 31, 8, 0))
        cv.fill(core, "#02100b", "#02100b")
        cv.glow(core, q, 3, .9)
        cv.edge(core, mix(q, "#ffffff", .5), .9, 1)
        cv.solid(cv.circle(32, 31, 2.6), mix(q, "#ffffff", .7))
        inlay(cv, [(20, 38), (20, 52)], tier, 1)
        inlay(cv, [(44, 38), (44, 52)], tier, 1)
        inlay(cv, [(9, 14), (16, 20)], tier, 1)
        inlay(cv, [(55, 14), (48, 20)], tier, 1)
    elif kind == "leggings":
        body = cv.poly([(13, 6), (51, 6), (53, 56), (37, 56), (32, 22), (27, 56), (11, 56)])
        metal(cv, body, tier)
        belt = cv.rrect(13, 6, 51, 14, 2)
        cv.fill(belt, "#14342b", "#07120e")
        cv.edge(belt, "gold", .7, .9)
        cv.glow(cv.circle(32, 10, 2), q, 2, 1)
        cv.solid(cv.circle(32, 10, 1.7), mix(q, "#ffffff", .6))
        inlay(cv, [(20, 22), (19, 52)], tier, 1)
        inlay(cv, [(44, 22), (45, 52)], tier, 1)
    elif kind == "boots":
        for ox, mirror in ((0, 1), (32, -1)):
            def X(x):
                return ox + (x if mirror == 1 else 32 - x)
            b = cv.poly([(X(7), 10), (X(24), 10), (X(24), 38), (X(31), 44), (X(31), 54), (X(4), 54), (X(6), 38)])
            metal(cv, b, tier)
            cv.solid(cv.rrect(X(7) if mirror == 1 else X(24), 10, X(24) if mirror == 1 else X(7), 15, 1.5), "gold2")
            inlay(cv, [(X(8), 47), (X(28), 47)], tier, 1.1)
    elif kind == "elytra":
        left = [(31, 8), (19, 9), (7, 16), (3, 32), (8, 48), (20, 57), (30, 50), (31, 30)]
        for side in (0, 1):
            pts = left if side == 0 else [(64 - x, y) for x, y in left]
            w = cv.poly(pts)
            cv.fill(w, "#1d4a3d", "#071814")
            cv.bevel(w, .45, .4, 1)
            cv.edge(w, q, .9, .95)
            for k in range(1, 5):
                f = k / 5
                a = (31, 14 + f * 6)
                bpt = (6 + f * 2, 18 + f * 32)
                if side:
                    a, bpt = (64 - a[0], a[1]), (64 - bpt[0], bpt[1])
                cv.solid(cv.line([a, bpt], .8), q, .7)
        cv.glow(cv.circle(32, 28, 3), q, 3, 1)
        cv.solid(cv.circle(32, 28, 2.4), mix(q, "#ffffff", .6))
    pips(cv, tier, pip_count)
    return cv.out()


def draw(kind, tier, pip_count):
    return draw_tool(kind, tier, pip_count) if kind in HANDHELD else draw_armour(kind, tier, pip_count)
