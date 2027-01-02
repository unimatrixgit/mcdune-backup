package com.example.duneterrain;

import java.util.Random;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.type.Bed;
import org.bukkit.block.data.type.Farmland;
import org.bukkit.block.data.type.Ladder;
import org.bukkit.block.data.type.Lantern;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.block.data.type.TrapDoor;
import org.bukkit.generator.LimitedRegion;

/**
 * Builds the three Arrakis sietch tiers inside a populate window. Geometry comes from {@link SietchLayout}.
 * Small: a hidden cell with no water. Medium: three rooms plus an organic pool. Large: a cistern hall with a big
 * pool, a bridge, six rooms and a three-plot farm. All entrances are windtrap towers (Medium, Large) or a hatch (Small).
 * Untested in game; the placement is written against Paper 1.21.8 LimitedRegion.
 */
final class SietchBuilder {
    interface Cache { void place(LimitedRegion region, int x, int y, int z, long a, long b); }

    private final Cache cache;
    SietchBuilder(Cache cache) { this.cache = cache; }

    /** Returns false when the terrain is unsuitable (too steep, wet or too shallow) and nothing was built. */
    boolean build(LimitedRegion region, SietchLayout.Tier tier, SietchLayout.Anchor anchor, int minHeight, int maxHeight) {
        return new Site(region, tier, anchor, minHeight, maxHeight).run();
    }

    private static final Material WALL = Material.CUT_SANDSTONE, FLOOR = Material.SMOOTH_SANDSTONE, CEIL = Material.SMOOTH_SANDSTONE;

    private final class Site {
        final LimitedRegion r; final SietchLayout.Tier tier; final int ax, az, minHeight, maxHeight; final long id; final Random rng;
        int L;                        // y of the hall/room floor row; floor top is L+1
        int hallH;                    // air height of the hall

        Site(LimitedRegion r, SietchLayout.Tier tier, SietchLayout.Anchor a, int minHeight, int maxHeight) {
            this.r = r; this.tier = tier; this.ax = a.x(); this.az = a.z(); this.id = a.id(); this.minHeight = minHeight; this.maxHeight = maxHeight;
            this.rng = new Random(a.id());
        }

        // ---------- low-level helpers (dx/dz relative to the anchor, y absolute) ----------
        void put(int dx, int y, int dz, Material m) { int x = ax + dx, z = az + dz; if (r.isInRegion(x, y, z)) r.setType(x, y, z, m); }
        void data(int dx, int y, int dz, BlockData d) { int x = ax + dx, z = az + dz; if (r.isInRegion(x, y, z)) r.setBlockData(x, y, z, d); }
        int surface(int dx, int dz) { return r.getHighestBlockYAt(ax + dx, az + dz); }
        void box(int x1, int y1, int z1, int x2, int y2, int z2, Material m) {
            for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) put(x, y, z, m);
        }
        BlockData stairs(Material m, BlockFace face) { Stairs s = (Stairs) m.createBlockData(); s.setFacing(face); s.setHalf(Bisected.Half.BOTTOM); return s; }
        void lantern(int dx, int y, int dz) { Lantern l = (Lantern) Material.LANTERN.createBlockData(); l.setHanging(true); data(dx, y, dz, l); }
        void bed(int footX, int y, int footZ, BlockFace headToward, Material color) {
            Bed foot = (Bed) color.createBlockData(); foot.setFacing(headToward); foot.setPart(Bed.Part.FOOT);
            Bed head = (Bed) color.createBlockData(); head.setFacing(headToward); head.setPart(Bed.Part.HEAD);
            data(footX, y, footZ, foot); data(footX + headToward.getModX(), y, footZ + headToward.getModZ(), head);
        }

        // ---------- driver ----------
        boolean run() {
            int minS = Integer.MAX_VALUE, maxS = Integer.MIN_VALUE, h = tier.half - 2;
            for (int[] p : new int[][]{{0, 0}, {h, h}, {-h, h}, {h, -h}, {-h, -h}, {h, 0}, {-h, 0}, {0, h}, {0, -h}}) {
                int s = surface(p[0], p[1]); minS = Math.min(minS, s); maxS = Math.max(maxS, s);
            }
            if (maxS - minS > 12 || maxS + 16 >= maxHeight) return false;
            var top = r.getType(ax, surface(0, 0), az);
            if (top == Material.WATER || top == Material.LAVA || top == Material.ICE || top == Material.PACKED_ICE) return false;
            switch (tier) {
                case SMALL -> { int fy = minS - 9; if (fy - 3 < minHeight) return false; small(fy, surface(-6, 0)); }
                case MEDIUM -> { hallH = 6; L = minS - 11; if (L - 4 < minHeight) return false; big(); }
                case LARGE -> { hallH = 8; L = minS - 13; if (L - 4 < minHeight) return false; big(); }
            }
            return true;
        }

        // ---------- rooms ----------
        void shell(SietchLayout.Room rm, int y1, int y2) {
            box(rm.x1() - 1, y1 - 1, rm.z1() - 1, rm.x2() + 1, y2 + 1, rm.z2() + 1, WALL);
            box(rm.x1() - 1, y1 - 1, rm.z1() - 1, rm.x2() + 1, y1 - 1, rm.z2() + 1, FLOOR);
            box(rm.x1() - 1, y2 + 1, rm.z1() - 1, rm.x2() + 1, y2 + 1, rm.z2() + 1, CEIL);
        }
        void hollow(SietchLayout.Room rm, int y1, int y2) { box(rm.x1(), y1, rm.z1(), rm.x2(), y2, rm.z2(), Material.AIR); }
        int y1Of(SietchLayout.Room rm) { return rm.kind().equals("farm") ? L : L + 1; }

        // ---------- SMALL: the hidden cell ----------
        void small(int fy, int hatchY) {
            var rooms = SietchLayout.rooms(tier);
            for (var rm : rooms) shell(rm, fy, fy + rm.height() - 1);
            for (var rm : rooms) hollow(rm, fy, fy + rm.height() - 1);
            box(5, fy, -1, 5, fy + 2, 1, Material.AIR);                                   // arch between chamber and alcove
            for (int x = -5; x <= 1; x += 2) bed(x, fy, -2, BlockFace.NORTH, Material.RED_BED);   // four bunks along the north wall
            put(4, fy, 3, Material.BARREL); put(3, fy, 3, Material.BARREL);
            put(-1, fy, 1, Material.ACACIA_FENCE); put(-1, fy + 1, 1, Material.ACACIA_PRESSURE_PLATE);
            lantern(-1, fy + 3, 0); lantern(7, fy + 2, 0);
            cache.place(r, ax + 7, fy, az, id, 0x534d414c4cL);
            put(7, fy, -1, Material.BARREL);
            // ladder shaft above the west wall of the chamber, hatch on the surface
            int ceilingRow = fy + 4;
            for (int y = fy; y < hatchY; y++) { put(-6, y, 0, Material.AIR); }
            for (int y = ceilingRow; y < hatchY; y++) { put(-7, y, 0, WALL); put(-5, y, 0, WALL); put(-6, y, -1, WALL); put(-6, y, 1, WALL); }
            for (int y = fy; y < hatchY; y++) { Ladder l = (Ladder) Material.LADDER.createBlockData(); l.setFacing(BlockFace.EAST); data(-6, y, 0, l); }
            for (int dx = -7; dx <= -5; dx++) for (int dz = -1; dz <= 1; dz++) put(dx, hatchY, dz, Material.SMOOTH_SANDSTONE_SLAB);
            TrapDoor hatch = (TrapDoor) Material.JUNGLE_TRAPDOOR.createBlockData(); hatch.setFacing(BlockFace.NORTH); hatch.setHalf(Bisected.Half.BOTTOM); hatch.setOpen(false);
            data(-6, hatchY, 0, hatch);
        }

        // ---------- MEDIUM and LARGE ----------
        void big() {
            var rooms = SietchLayout.rooms(tier);
            var pool = SietchLayout.pool(tier);
            SietchLayout.Room hall = rooms.get(0);
            int hallTop = L + hallH, ceilRow = hallTop + 1;
            int[] sw = SietchLayout.stairwell(tier);
            int gStair = surface(sw[0], sw[1]);
            int topSky = 0;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) topSky = Math.max(topSky, surface(pool.cx() + dx, pool.cz() + dz));
            int g2 = tier == SietchLayout.Tier.LARGE ? surface(-18, 8) : 0;

            for (var rm : rooms) shell(rm, y1Of(rm), y1Of(rm) + rm.height() - 1);
            shell5(sw[0], sw[1], ceilRow, gStair + 7);                           // stairwell shell above the hall ceiling
            shell5(pool.cx(), pool.cz(), ceilRow, topSky);                        // skylight shell
            for (var rm : rooms) hollow(rm, y1Of(rm), y1Of(rm) + rm.height() - 1);
            doors();
            pool(hall, pool);
            pillars(hall, pool);
            if (tier == SietchLayout.Tier.LARGE) bridge(pool);
            spout(hall, pool);
            for (var rm : rooms) furnish(rm);
            hallLanterns(hall);
            stairwell(sw[0], sw[1], gStair, ceilRow);
            skylight(pool, ceilRow, topSky);
            if (tier == SietchLayout.Tier.LARGE) windtrapDecor(-18, 8, g2);
        }

        void shell5(int cx, int cz, int fromY, int toY) {
            for (int y = fromY; y <= toY; y++) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
                if (Math.abs(dx) == 2 || Math.abs(dz) == 2) put(cx + dx, y, cz + dz, WALL);
        }

        void doors() {
            if (tier == SietchLayout.Tier.MEDIUM) {
                for (int x : new int[]{-8, 0, 8}) box(x - 1, L + 1, -5, x + 1, L + 3, -5, Material.AIR);
            } else {
                for (int x : new int[]{-15, -5, 5, 15}) box(x - 1, L + 1, -11, x + 1, L + 3, -10, Material.AIR);
                box(-16, L + 1, -4, -15, L + 3, -2, Material.AIR);
                box(15, L + 1, -4, 16, L + 3, -2, Material.AIR);
                box(-1, L + 1, 11, 1, L + 3, 12, Material.AIR);
                box(-1, L, 11, 1, L, 12, Material.DIRT_PATH);
            }
        }

        // ---------- the organic pool: stepped depth, mosaic floor, curbed rim ----------
        void pool(SietchLayout.Room hall, SietchLayout.Pool p) {
            int rx = SietchLayout.reachX(p) + 1, rz = SietchLayout.reachZ(p) + 1;
            for (int dx = p.cx() - rx; dx <= p.cx() + rx; dx++) for (int dz = p.cz() - rz; dz <= p.cz() + rz; dz++) {
                if (!hall.contains(dx, dz)) continue;
                int depth = SietchLayout.poolDepth(id, p, dx, dz);
                if (depth > 0) {
                    Material mosaic = depth == p.maxDepth() ? Material.YELLOW_TERRACOTTA
                        : ((Math.floorMod(dx, 2) + Math.floorMod(dz, 2)) % 2 == 0 ? Material.BLUE_TERRACOTTA : Material.LIGHT_BLUE_TERRACOTTA);
                    put(dx, L - depth, dz, mosaic);
                    for (int y = L - depth + 1; y <= L; y++) put(dx, y, dz, Material.WATER);
                } else if (neighbourWet(hall, p, dx, dz)) {
                    for (int y = L - p.maxDepth(); y < L; y++) put(dx, y, dz, WALL);
                    put(dx, L, dz, (dx + dz) % 2 == 0 ? Material.CHISELED_SANDSTONE : Material.CUT_SANDSTONE);   // curb
                }
            }
        }
        boolean neighbourWet(SietchLayout.Room hall, SietchLayout.Pool p, int dx, int dz) {
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
                if (hall.contains(dx + d[0], dz + d[1]) && SietchLayout.poolDepth(id, p, dx + d[0], dz + d[1]) > 0) return true;
            return false;
        }

        void pillars(SietchLayout.Room hall, SietchLayout.Pool p) {
            int[][] spots;
            if (tier == SietchLayout.Tier.MEDIUM) spots = new int[][]{{-5, -3}, {5, -3}, {-5, 3}};
            else {
                spots = new int[12][];
                for (int i = 0; i < 12; i++) {
                    double a = i * Math.PI / 6;
                    spots[i] = new int[]{(int) Math.round(p.cx() + (p.rx() + 2) * Math.cos(a)), (int) Math.round(p.cz() + (p.rz() + 2) * Math.sin(a))};
                }
            }
            int[] sw = SietchLayout.stairwell(tier);
            for (int[] s : spots) {
                if (!hall.contains(s[0], s[1]) || SietchLayout.poolDepth(id, p, s[0], s[1]) > 0) continue;
                if (Math.abs(s[0] - sw[0]) <= 3 && Math.abs(s[1] - sw[1]) <= 3) continue;
                box(s[0], L + 1, s[1], s[0], L + hallH, s[1], WALL);
                put(s[0], L + hallH, s[1], Material.CHISELED_SANDSTONE);
                put(s[0], L + 1, s[1], Material.SMOOTH_SANDSTONE);
            }
        }

        void bridge(SietchLayout.Pool p) {
            for (int dx = p.cx() - SietchLayout.reachX(p); dx <= p.cx() + SietchLayout.reachX(p); dx++) for (int dz = p.cz() - 1; dz <= p.cz() + 1; dz++)
                if (SietchLayout.poolDepth(id, p, dx, dz) > 0) put(dx, L, dz, Material.SMOOTH_SANDSTONE);
        }

        /** A copper hood spills a falling stream into the north edge of the pool. Only the top cell is a source. */
        void spout(SietchLayout.Room hall, SietchLayout.Pool p) {
            int x = p.cx(), zEdge = Integer.MIN_VALUE;
            for (int dz = p.cz() - SietchLayout.reachZ(p) - 1; dz <= p.cz(); dz++) if (SietchLayout.poolDepth(id, p, x, dz) > 0) { zEdge = dz; break; }
            if (zEdge == Integer.MIN_VALUE || !hall.contains(x, zEdge - 1)) return;
            int yTop = L + hallH - 1;
            box(x, L + 1, zEdge - 1, x, L + hallH, zEdge - 1, Material.EXPOSED_CUT_COPPER);
            put(x - 1, yTop, zEdge, Material.CUT_COPPER); put(x + 1, yTop, zEdge, Material.CUT_COPPER);
            put(x, yTop, zEdge + 1, Material.CUT_COPPER); put(x, yTop + 1, zEdge, Material.CUT_COPPER);
            put(x, yTop, zEdge, Material.WATER);
            Levelled falling = (Levelled) Material.WATER.createBlockData(); falling.setLevel(8);
            for (int y = yTop - 1; y > L; y--) data(x, y, zEdge, falling);
        }

        void hallLanterns(SietchLayout.Room hall) {
            int step = tier == SietchLayout.Tier.LARGE ? 6 : 4;
            for (int x = hall.x1() + 1; x <= hall.x2() - 1; x += step) { lantern(x, L + hallH, hall.z1()); lantern(x, L + hallH, hall.z2()); }
        }

        // ---------- stairwell: a spiral inside a windtrap tower, opening onto the hall's corner ----------
        static final int[][] RING = {{0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}, {1, 0}, {1, 1}};
        BlockFace face(int dx, int dz) { return dx > 0 ? BlockFace.EAST : dx < 0 ? BlockFace.WEST : dz > 0 ? BlockFace.SOUTH : BlockFace.NORTH; }

        void stairwell(int sx, int sz, int g, int ceilRow) {
            for (int[] c : RING) box(sx + c[0], ceilRow, sz + c[1], sx + c[0], g + 6, sz + c[1], Material.AIR);   // open shaft through the ceiling
            box(sx, L + 1, sz, sx, g + 6, sz, WALL);                                                                   // central pillar
            put(sx, g + 6, sz, Material.CHISELED_SANDSTONE);
            for (int k = 0; k < g - L; k++) {
                int[] cell = RING[k % 8], prev = RING[Math.floorMod(k - 1, 8)];
                int y = g - k, px = sx + cell[0], pz = sz + cell[1];
                box(px, y + 1, pz, px, y + 3, pz, Material.AIR);
                BlockFace f = k == 0 ? BlockFace.SOUTH : face(prev[0] - cell[0], prev[1] - cell[1]);
                data(px, y, pz, stairs(Material.SANDSTONE_STAIRS, f));
            }
            // the tower above ground: 5x5 body with vents, a door on the south side, a tapered spire
            for (int y = g + 1; y <= g + 7; y++) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
                if (Math.abs(dx) == 2 || Math.abs(dz) == 2) put(sx + dx, y, sz + dz, WALL);
            for (int y = g + 3; y <= g + 5; y += 2) { put(sx - 2, y, sz, Material.SANDSTONE_WALL); put(sx + 2, y, sz, Material.SANDSTONE_WALL); put(sx, y, sz - 2, Material.SANDSTONE_WALL); }
            box(sx, g + 1, sz + 2, sx, g + 2, sz + 2, Material.AIR);
            put(sx, g + 3, sz + 2, Material.CHISELED_SANDSTONE);
            box(sx - 2, g + 8, sz - 2, sx + 2, g + 8, sz + 2, Material.SMOOTH_SANDSTONE_SLAB);
            box(sx - 1, g + 8, sz - 1, sx + 1, g + 9, sz + 1, WALL);
            box(sx, g + 10, sz, sx, g + 11, sz, WALL);
            put(sx, g + 12, sz, Material.CUT_COPPER_SLAB);
            lantern(sx, g + 7, sz + 1);
        }

        /** A purely decorative second windtrap (no interior), so the surface reads as a sietch from a distance. */
        void windtrapDecor(int tx, int tz, int g) {
            int base = Integer.MAX_VALUE;
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) base = Math.min(base, surface(tx + dx, tz + dz));
            for (int y = base; y <= g + 7; y++) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
                if (Math.abs(dx) == 2 || Math.abs(dz) == 2) put(tx + dx, y, tz + dz, WALL);
            for (int y = g + 3; y <= g + 5; y += 2) { put(tx - 2, y, tz, Material.SANDSTONE_WALL); put(tx + 2, y, tz, Material.SANDSTONE_WALL); put(tx, y, tz - 2, Material.SANDSTONE_WALL); put(tx, y, tz + 2, Material.SANDSTONE_WALL); }
            box(tx - 2, g + 8, tz - 2, tx + 2, g + 8, tz + 2, Material.SMOOTH_SANDSTONE_SLAB);
            box(tx - 1, g + 8, tz - 1, tx + 1, g + 9, tz + 1, WALL);
            box(tx, g + 10, tz, tx, g + 11, tz, WALL);
            put(tx, g + 12, tz, Material.CUT_COPPER_SLAB);
        }

        void skylight(SietchLayout.Pool p, int ceilRow, int top) {
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                box(p.cx() + dx, ceilRow, p.cz() + dz, p.cx() + dx, top - 1, p.cz() + dz, Material.AIR);
                put(p.cx() + dx, top, p.cz() + dz, Material.GLASS);
            }
        }

        // ---------- furnishing ----------
        void furnish(SietchLayout.Room rm) {
            int y = y1Of(rm), top = y + rm.height() - 1, cx = (rm.x1() + rm.x2()) / 2, cz = (rm.z1() + rm.z2()) / 2;
            switch (rm.kind()) {
                case "sleeping" -> {
                    for (int x = rm.x1() + 1; x <= rm.x2() - 1; x += 2) bed(x, y, rm.z1() + 1, BlockFace.NORTH, Material.RED_BED);
                    put(rm.x2(), y, rm.z2(), Material.BARREL); put(rm.x1(), y, rm.z2(), Material.BARREL);
                    lantern(cx, top, cz);
                }
                case "kitchen" -> {
                    put(rm.x1() + 1, y, rm.z1(), Material.FURNACE); put(rm.x1() + 2, y, rm.z1(), Material.SMOKER);
                    put(rm.x1() + 3, y, rm.z1(), Material.CRAFTING_TABLE); put(rm.x1() + 4, y, rm.z1(), Material.COMPOSTER);
                    for (int x = rm.x1(); x <= rm.x2(); x += 2) put(x, y, rm.z2(), Material.BARREL);
                    lantern(cx, top, cz);
                }
                case "workshop" -> {
                    put(rm.x1() + 1, y, rm.z1(), Material.SMITHING_TABLE); put(rm.x1() + 3, y, rm.z1(), Material.GRINDSTONE);
                    put(rm.x1() + 5, y, rm.z1(), Material.ANVIL); put(rm.x2(), y, rm.z2(), Material.BARREL); put(rm.x1(), y, rm.z2(), Material.BARREL);
                    lantern(cx, top, cz);
                }
                case "council" -> {
                    put(cx, y, rm.z1(), Material.LECTERN);
                    for (int z = rm.z1() + 1; z <= rm.z2(); z++) { put(cx, y, z, Material.RED_CARPET); put(rm.x1(), y, z, Material.BOOKSHELF); put(rm.x2(), y, z, Material.BOOKSHELF); }
                    lantern(cx, top, cz);
                }
                case "bank" -> {
                    for (int z = rm.z1(); z <= rm.z2(); z++) put(rm.x1(), y, z, Material.BOOKSHELF);
                    put(cx, y, rm.z1(), Material.LECTERN); put(cx + 1, y, rm.z1(), Material.COPPER_BLOCK); put(cx - 1, y, rm.z1(), Material.COPPER_BLOCK);
                    cache.place(r, ax + cx, y, az + rm.z2(), id, 0x42414e4bL);
                    lantern(cx, top, cz);
                }
                case "farm" -> farm(rm);
                default -> { }
            }
        }

        // ---------- farm: three plots, each split by an open irrigation channel ----------
        void farm(SietchLayout.Room rm) {
            int y = L;                                                      // farmland row; the floor row is below
            box(rm.x1(), y, rm.z1(), rm.x2(), y, rm.z2(), Material.DIRT_PATH);
            int[][] plots = {{-19, -8}, {-6, 5}, {7, 18}};
            Material[] crops = {Material.BEETROOTS, Material.CARROTS, Material.POTATOES};
            for (int i = 0; i < 3; i++) for (int x = plots[i][0]; x <= plots[i][1]; x++) {
                for (int z = 13; z <= 19; z++) {
                    if (z == 16) { put(x, y, z, Material.WATER); continue; }
                    Farmland f = (Farmland) Material.FARMLAND.createBlockData(); f.setMoisture(7); data(x, y, z, f);
                    Ageable crop = (Ageable) crops[i].createBlockData();
                    crop.setAge(rng.nextInt(crop.getMaximumAge() + 1)); data(x, y + 1, z, crop);
                }
            }
            for (int x = rm.x1() + 2; x <= rm.x2() - 2; x += 5) { lantern(x, y + 4, 14); lantern(x, y + 4, 18); }
        }
    }
}
