"""Equipment icons in the soft Dune style: classic silhouettes, machined brass-and-bone detailing.

Orientation follows vanilla item sprites: handheld tools and weapons have the grip bottom-left and the working end
top-right (hoe blade hooks to the upper-left); bow and crossbow face the upper-left.
"""
import math
from dunelib import Cv, SS, mix, rgb
from dunesoft import *

TOOLS = ["sword", "pickaxe", "axe", "shovel", "hoe", "bow", "crossbow", "mace", "trident"]
ARMOUR = ["helmet", "chestplate", "leggings", "boots", "elytra"]
TYPES = TOOLS + ARMOUR
HANDHELD = set(TOOLS)
QUALITY = ["common", "uncommon", "rare", "very_rare", "legendary", "mythic"]


def valid_marks():
    out = []
    for m in range(15):
        out.append((QUALITY[m // 3], m))
    out.append(("mythic", 14))
    return out


class Axis:
    """Local (u along the tool, v across) -> 64px canvas. 'ne' = grip bottom-left, head top-right."""
    def __init__(self, facing="ne", k=0.78, origin=(27, 33), u0=32):
        s = math.sqrt(.5)
        self.k, self.origin, self.u0 = k, origin, u0
        if facing == "ne":
            self.d, self.n = (s, -s), (s, s)
        else:  # 'nw': working end toward the upper-left, v positive toward the upper-right
            self.d, self.n = (-s, -s), (s, -s)

    def T(self, u, v):
        x = self.origin[0] + ((u - self.u0) * self.d[0] + v * self.n[0]) * self.k
        y = self.origin[1] + ((u - self.u0) * self.d[1] + v * self.n[1]) * self.k
        return (x, y)

    def P(self, pts):
        return [self.T(u, v) for u, v in pts]


def metal(cv, mask, tier, dark=False):
    """beaten brass, nudged toward the quality colour; 'dark' is aged bronze for guards and collars"""
    q = QUAL[tier]
    if dark:
        hi, lo = mix(SP["bronze"], q, .12), mix(SP["umber2"], SP["umber"], .4)
    else:
        hi, lo = mix(SP["brass2"], q, .42), mix(mix(SP["brass3"], SP["umber2"], .25), q, .22)
    soft_body(cv, mask, hi, lo, ew=.85, light=.4, dark=.25, d=1.0)


def inlay(cv, pts, tier, width=1.0):
    m = cv.line(pts, width)
    if tier >= 3:
        warm_glow(cv, m, QUAL[tier], 1.3 + (tier - 3) * .5, .28)
    cv.solid(m, mix(QUAL[tier], "#fff6dc", .3))


def pips(cv, tier, count):
    for i in range(count):
        c = cv.circle(7 + i * 5.2, 57, 1.7)
        cv.fill(c, mix(QUAL[tier], "#fff6dc", .45), QUAL[tier])
        cv.edge(c, SP["umber"], .45, .8)


def aura(cv, tier):
    if tier >= 3:
        warm_glow(cv, cv.circle(32, 32, 17 + tier * 1.4), QUAL[tier], 10, .10 + .04 * (tier - 3))
    if tier >= 4:
        dust(cv, [(52, 12), (13, 20), (54, 46)], "#fff0cc", .7, .55)


def wrap_handle(cv, t, u0=0, u1=46, half=3.0):
    """leather-wrapped grip with brass ferrule rings"""
    h = cv.poly(t.P([(u0, -half), (u1, -half), (u1, half), (u0, half)]))
    cv.fill(h, SP["leather2"], SP["umber2"])
    cv.edge(h, SP["umber"], .7, .85)
    for u in range(int(u0) + 5, int(u1) - 2, 5):  # diagonal wrap bands
        cv.solid(cv.clip(cv.line(t.P([(u, -half), (u + 3, half)]), .8), h), SP["umber"], .5)
    ring = cv.poly(t.P([(u1 - 3, -half - .6), (u1, -half - .6), (u1, half + .6), (u1 - 3, half + .6)]))
    cv.fill(ring, SP["brass2"], SP["brass3"])
    cv.edge(ring, SP["umber"], .4, .8)


def socket(cv, t, tier, u, half=4.4, length=4):
    s = cv.poly(t.P([(u, -half), (u + length, -half), (u + length, half), (u, half)]))
    metal(cv, s, tier, True)


def draw_tool(kind, tier, pip_count):
    cv = Cv(64)
    aura(cv, tier)
    t = Axis("nw", k=.66, origin=(34, 34), u0=14) if kind in ("bow", "crossbow") else Axis("ne")
    q = QUAL[tier]
    if kind == "sword":
        wrap_handle(cv, t, 0, 17, 2.8)
        pom = gear(cv, *t.T(0, 0), 3.4, 8, .15, .3)
        cv.fill(pom, SP["brass2"], SP["brass3"]); cv.edge(pom, SP["umber"], .4, .8)
        guard = cv.poly(t.P([(15, -13), (19, -15), (23, -12), (23, 12), (19, 15), (15, 13), (17, 0)]))
        metal(cv, guard, tier, True)
        blade = cv.poly(t.P([(23, -5.6), (55, -5.6), (67, 0), (55, 5.6), (23, 5.6)]))
        cv.fill(blade, SP["bone"], SP["bone2"])
        cv.bevel(blade, .6, .3, 1.0)
        cv.edge(blade, SP["umber"], .75, .75)
        cv.solid(cv.clip(blade, cv.poly(t.P([(23, 0), (67, 0), (67, 5.6), (23, 5.6)]))), SP["bone2"], .55)
        inlay(cv, t.P([(26, 0), (58, 0)]), tier, .9)
    elif kind == "pickaxe":
        wrap_handle(cv, t, 0, 56, 2.8)
        outer, inner = [], []
        for i in range(-12, 13):
            q2 = i / 12
            outer.append((38 + 22 * (1 - q2 * q2), 31 * q2))
            inner.append((38 + 22 * (1 - q2 * q2) - 11 * (1 - q2 * q2) ** .8, 31 * q2))
        head = cv.poly(t.P(outer + list(reversed(inner))))
        metal(cv, head, tier)
        inlay(cv, t.P([(u - 5.5 * (1 - (v / 31) ** 2), v * .78) for u, v in outer[4:-4]]), tier, .9)
        socket(cv, t, tier, 48, 4.2, 4.5)
    elif kind == "axe":
        wrap_handle(cv, t, 0, 52, 2.8)
        head = cv.poly(t.P([(41, -4), (55, -4), (62, 3), (69, 14), (67, 30), (57, 38), (46, 33), (41, 20)]))
        metal(cv, head, tier)
        cv.solid(cv.line(t.P([(66, 15), (65, 30), (58, 36)]), .9), "#fff1cf", .55)  # honed edge
        inlay(cv, t.P([(48, 10), (56, 14), (58, 26)]), tier, .9)
        socket(cv, t, tier, 40, 4.2, 4.5)
    elif kind == "shovel":
        wrap_handle(cv, t, 0, 40, 2.6)
        grip = cv.poly(t.P([(0, -5.5), (4, -5.5), (4, 5.5), (0, 5.5)]))
        cv.fill(grip, SP["brass2"], SP["brass3"]); cv.edge(grip, SP["umber"], .5, .8)
        blade = cv.poly(t.P([(38, -3), (46, -11), (60, -11), (69, 0), (60, 11), (46, 11), (38, 3)]))
        metal(cv, blade, tier)
        inlay(cv, t.P([(46, 0), (62, 0)]), tier, .9)
        for v in (-6, 6):
            cv.solid(cv.line(t.P([(48, v), (60, v * .8)]), .6), SP["umber"], .45)
    elif kind == "hoe":
        wrap_handle(cv, t, 0, 58, 2.8)
        head = cv.poly(t.P([(44, 3.2), (62, 3.2), (67, -4), (66, -27), (56, -31), (56, -12), (44, -12)]))
        metal(cv, head, tier)
        inlay(cv, t.P([(62, -6), (61.5, -24)]), tier, .9)
        socket(cv, t, tier, 40, 4.2, 4.5)
    elif kind == "bow":
        pts = [(24 - 29 * (i / 12) ** 2, 29 * i / 12) for i in range(-12, 13)]
        # composite limb: bone core under leather, brass cam wheels at the tips
        limb = cv.line(t.P(pts), 4.2)
        cv.fill(limb, SP["bone2"], SP["dune2"])
        cv.edge(limb, SP["umber"], .8, .85)
        grip = cv.line(t.P([(24, -5), (24, 5)]), 5.2)
        cv.fill(grip, SP["leather2"], SP["umber2"]); cv.edge(grip, SP["umber"], .5, .8)
        for p in (pts[0], pts[-1]):
            cx, cy = t.T(*p)
            cam = gear(cv, cx, cy, 2.9, 8, .16, .35)
            cv.fill(cam, SP["brass2"], SP["brass3"]); cv.edge(cam, SP["umber"], .4, .85)
        cv.solid(cv.line(t.P([pts[0], pts[-1]]), .65), SP["umber"], .8)
        arrow = cv.line(t.P([(-1, 0), (42, 0)]), .9)
        cv.solid(arrow, SP["bone"])
        cv.solid(cv.poly(t.P([(42, -2.2), (49, 0), (42, 2.2)])), mix(q, SP["brass2"], .4))
        cv.solid(cv.line(t.P([(-3, -1.6), (3, 0), (-3, 1.6)]), .8), q, .9)
    elif kind == "crossbow":
        # stock runs bottom-right -> upper-left
        stock = cv.poly(t.P([(-14, -3), (30, -3.6), (44, -2.2), (44, 2.2), (30, 3.6), (-14, 3)]))
        cv.fill(stock, SP["leather2"], SP["umber2"]); cv.edge(stock, SP["umber"], .8, .85)
        cv.solid(cv.clip(stock, cv.poly(t.P([(-14, 0), (44, 0), (44, 3), (-14, 3)]))), SP["umber"], .22)
        pts = [(40 - 9 * (1 - (i / 12) ** 2), 27 * i / 12) for i in range(-12, 13)]
        limb = cv.line(t.P(pts), 4.4)
        metal(cv, limb, tier)
        cv.solid(cv.line(t.P([pts[0], (28, 0), pts[-1]]), .65), SP["umber"], .85)
        crank = gear(cv, *t.T(12, 0), 4.2, 9, .16, .4)
        cv.fill(crank, SP["brass2"], SP["brass3"]); cv.edge(crank, SP["umber"], .45, .85)
        inlay(cv, t.P([(30, 0), (52, 0)]), tier, .8)
        cv.solid(cv.poly(t.P([(52, -2.2), (60, 0), (52, 2.2)])), mix(q, SP["brass2"], .4))
    elif kind == "mace":
        wrap_handle(cv, t, 0, 46, 2.8)
        cx, cy = t.T(56, 0)
        for i in range(8):
            a = math.radians(i * 45 + 22.5)
            sp = cv.poly([(cx + 9 * math.cos(a - .34), cy + 9 * math.sin(a - .34)), (cx + 16.5 * math.cos(a), cy + 16.5 * math.sin(a)), (cx + 9 * math.cos(a + .34), cy + 9 * math.sin(a + .34))])
            metal(cv, sp, tier, True)
        ball = cv.circle(cx, cy, 10.5)
        metal(cv, ball, tier)
        cv.solid(cv.circle(cx - 3, cy - 3, 3.2), "#fff3d0", .35)
        gem = cv.circle(cx, cy, 3.4)
        warm_glow(cv, gem, q, 2, .35)
        cv.fill(gem, mix(q, "#ffffff", .5), q); cv.edge(gem, SP["umber"], .4, .8)
    elif kind == "trident":
        wrap_handle(cv, t, 0, 52, 2.6)
        for v in (-11, 11):
            prong = cv.line(t.P([(46, 0), (50, v), (61, v), (67, v * .9)]), 2.2)
            metal(cv, prong, tier)
            cv.solid(cv.poly(t.P([(66, v * .9 - 2), (73, v * .9), (66, v * .9 + 2)])), SP["bone"])
        mid = cv.poly(t.P([(49, -1.8), (66, -1.8), (74, 0), (66, 1.8), (49, 1.8)]))
        cv.fill(mid, SP["bone"], SP["bone2"]); cv.edge(mid, SP["umber"], .6, .8)
        bar = cv.poly(t.P([(44, -11.5), (47.5, -11.5), (47.5, 11.5), (44, 11.5)]))
        metal(cv, bar, tier, True)
        rivet(cv, *t.T(45.7, 0), 1.5)
    pips(cv, tier, pip_count)
    return finish(cv, seed=ord(kind[0]) + tier)


def sym(pts_left):
    return pts_left + [(64 - x, y) for x, y in reversed(pts_left)]


def cloth(cv, mask, tier, dark=False):
    """sun-bleached stillsuit fabric"""
    hi, lo = (SP["dune"], SP["dune2"]) if not dark else (SP["dune2"], SP["umber2"])
    soft_body(cv, mask, mix(mix(hi, "#fff4d8", .12), QUAL[tier], .2 if tier else 0), mix(lo, QUAL[tier], .2 if tier else 0), ew=.85, light=.3, dark=.22)


def trim_band(cv, pts, tier, w=1.0):
    m = cv.line(pts, w)
    cv.solid(m, mix(QUAL[tier], SP["brass2"], .25))


def tubes(cv, pts, w=.9):
    """catchtube: dark hose with a water-blue glint"""
    cv.solid(cv.line(pts, w + .8), SP["umber"], .8)
    cv.solid(cv.line(pts, w * .5), SP["water2"], .9)


def draw_armour(kind, tier, pip_count):
    cv = Cv(64)
    aura(cv, tier)
    q = QUAL[tier]
    if kind == "helmet":
        left = [(32, 5), (22, 7), (13, 15), (9, 27), (9, 44), (13, 52), (21, 52), (21, 42), (26, 40)]
        hood = cv.poly(left + [(64 - x, y) for x, y in reversed(left)])
        cloth(cv, hood, tier)
        mask = cv.poly([(15, 29), (49, 29), (47, 40), (41, 44), (23, 44), (17, 40)])  # face veil
        cv.fill(mask, SP["sand2"], SP["dune"]); cv.edge(mask, SP["umber"], .7, .8)
        visor = cv.poly([(16, 31), (48, 31), (46, 36), (18, 36)])
        cv.fill(visor, SP["night"], "#14121a"); cv.edge(visor, SP["umber"], .5, .8)
        cv.solid(cv.line([(19, 33.5), (45, 33.5)], 1.0), mix(SP["fremen2"], "#ffffff", .15), .95)  # eye slit
        trim_band(cv, [(32, 8), (32, 27)], tier, 1.3)
        tubes(cv, [(21, 41), (18, 50)]); tubes(cv, [(43, 41), (46, 50)])
        n = cv.poly([(28, 6), (32, 2), (36, 6)]); metal(cv, n, tier)
    elif kind == "chestplate":
        left = [(32, 12), (26, 10), (20, 7), (9, 12), (4, 24), (10, 32), (15, 30), (15, 57), (32, 57)]
        body = cv.poly(left + [(64 - x, y) for x, y in reversed(left)])
        cloth(cv, body, tier)
        yoke = cv.poly([(20, 8), (32, 14), (44, 8), (44, 17), (32, 22), (20, 17)])
        cv.fill(yoke, SP["leather2"], SP["umber2"]); cv.edge(yoke, SP["umber"], .6, .8)
        tubes(cv, [(20, 20), (19, 36), (24, 50)]); tubes(cv, [(44, 20), (45, 36), (40, 50)])
        buckle = gear(cv, 32, 33, 7.2, 10, .13, .42)
        cv.fill(buckle, SP["brass2"], SP["brass3"]); cv.edge(buckle, SP["umber"], .5, .85)
        cv.solid(cv.circle(32, 33, 2.4), mix(q, "#fff4d8", .35))
        trim_band(cv, [(9, 14), (16, 21)], tier, 1.1); trim_band(cv, [(55, 14), (48, 21)], tier, 1.1)
        trim_band(cv, [(16, 54), (48, 54)], tier, 1.2)
    elif kind == "leggings":
        body = cv.poly([(13, 6), (51, 6), (53, 56), (37, 56), (32, 22), (27, 56), (11, 56)])
        cloth(cv, body, tier)
        belt = cv.rrect(13, 6, 51, 14, 2)
        cv.fill(belt, SP["leather2"], SP["umber2"]); cv.edge(belt, SP["umber"], .6, .85)
        bk = gear(cv, 32, 10, 3.4, 8, .15, .3)
        cv.fill(bk, SP["brass2"], SP["brass3"]); cv.edge(bk, SP["umber"], .4, .85)
        tubes(cv, [(20, 16), (19, 50)]); tubes(cv, [(44, 16), (45, 50)])
        trim_band(cv, [(12, 52), (28, 52)], tier, 1.1); trim_band(cv, [(36, 52), (52, 52)], tier, 1.1)
    elif kind == "boots":
        for ox, mirror in ((0, 1), (32, -1)):
            def X(x):
                return ox + (x if mirror == 1 else 32 - x)
            b = cv.poly([(X(7), 10), (X(24), 10), (X(24), 38), (X(31), 44), (X(31), 54), (X(4), 54), (X(6), 38)])
            soft_body(cv, b, SP["leather2"], SP["umber2"], ew=.85)
            cuff = cv.rrect(min(X(7), X(24)), 10, max(X(7), X(24)), 15, 1.5)
            cv.fill(cuff, SP["dune"], SP["dune2"]); cv.edge(cuff, SP["umber"], .5, .8)
            trim_band(cv, [(X(8), 47), (X(28), 47)], tier, 1.1)
            for yy in (22, 30):
                cv.solid(cv.line([(X(9), yy), (X(22), yy)], .7), SP["brass2"], .9)
    elif kind == "elytra":
        left = [(31, 8), (19, 9), (7, 16), (3, 32), (8, 48), (20, 57), (30, 50), (31, 30)]
        for side in (0, 1):
            pts = left if side == 0 else [(64 - x, y) for x, y in left]
            w = cv.poly(pts)
            cv.fill(w, mix(SP["sand2"], "#ffffff", .1), SP["dune2"])
            cv.bevel(w, .35, .25, 1)
            cv.edge(w, SP["umber"], .85, .85)
            for k in range(1, 5):  # brass ribs like an ornithopter wing
                f = k / 5
                a = (31, 14 + f * 6)
                b2 = (6 + f * 2, 18 + f * 32)
                if side:
                    a, b2 = (64 - a[0], a[1]), (64 - b2[0], b2[1])
                cv.solid(cv.line([a, b2], .8), SP["brass3"], .9)
            trim_band(cv, [pts[1], pts[2], pts[3]], tier, .9)
        hub = gear(cv, 32, 28, 4.2, 8, .16, .4)
        cv.fill(hub, SP["brass2"], SP["brass3"]); cv.edge(hub, SP["umber"], .45, .85)
    pips(cv, tier, pip_count)
    return finish(cv, seed=ord(kind[0]) + tier * 3)


def draw(kind, tier, pip_count):
    return draw_tool(kind, tier, pip_count) if kind in HANDHELD else draw_armour(kind, tier, pip_count)
