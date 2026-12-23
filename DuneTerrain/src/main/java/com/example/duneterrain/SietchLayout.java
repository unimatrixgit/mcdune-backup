package com.example.duneterrain;

import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Pure geometry for the three sietch tiers: placement grids, room boxes (relative to the anchor) and the organic
 * pool shape. No Bukkit types, so it is unit-tested without a server.
 *
 * Every footprint is centred on the middle of its chunk so it stays inside the populator's 16-block margin.
 */
final class SietchLayout {
    private SietchLayout() {}

    enum Tier {
        SMALL("small", 8, 600, 0x534d414c4c43454cL, 0),
        MEDIUM("medium", 14, 900, 0x4d454449554d5753L, 1),
        LARGE("large", 22, 2000, 0x534945544348L, 2);   // LARGE keeps the legacy hash so existing anchors stay put
        final String key; final int half, spacing, rank; final long salt;
        Tier(String key, int half, int spacing, long salt, int rank) { this.key = key; this.half = half; this.spacing = spacing; this.salt = salt; this.rank = rank; }
        String key() { return key; }
    }

    record Anchor(int x, int z, long id) {}
    /** Interior box relative to the anchor, inclusive; {@code height} is the number of air blocks above the floor row. */
    record Room(String kind, int x1, int z1, int x2, int z2, int height) {
        boolean contains(int x, int z) { return x >= x1 && x <= x2 && z >= z1 && z <= z2; }
    }
    record Pool(int cx, int cz, int rx, int rz, int maxDepth) {}

    // ---------- placement ----------
    static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L; z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL; return z ^ (z >>> 31);
    }

    /** The anchor of one grid cell, snapped to the centre of the chunk it falls in. */
    static Anchor cellAnchor(Tier tier, int spacing, long cellX, long cellZ) {
        long h1 = mix(cellX * 0x9E3779B97F4A7C15L ^ cellZ * 0xC2B2AE3D27D4EB4FL ^ tier.salt);
        long h2 = mix(cellZ * 0x165667B19E3779F9L ^ cellX * 0x85EBCA77C2B2AE63L ^ ~tier.salt);
        long ax = cellX * spacing + 8 + Math.floorMod(h1, spacing - 16), az = cellZ * spacing + 8 + Math.floorMod(h2, spacing - 16);
        int cx = (int) Math.floorDiv(ax, 16), cz = (int) Math.floorDiv(az, 16);
        return new Anchor(cx * 16 + 8, cz * 16 + 8, mix(h1 ^ h2 * 31));
    }

    /** The anchor for this chunk, or null when the chunk does not host one. */
    static Anchor anchor(Tier tier, int spacing, int chunkX, int chunkZ) {
        int centreX = chunkX * 16 + 8, centreZ = chunkZ * 16 + 8;
        long cellX = Math.floorDiv(centreX, spacing), cellZ = Math.floorDiv(centreZ, spacing);
        // the hosting cell can differ from the chunk's cell when the anchor is near a cell edge
        for (long dx = -1; dx <= 1; dx++) for (long dz = -1; dz <= 1; dz++) {
            Anchor a = cellAnchor(tier, spacing, cellX + dx, cellZ + dz);
            if (a.x() == centreX && a.z() == centreZ) return a;
        }
        return null;
    }

    /** Larger tiers win; equal tiers are broken by anchor id. Distances keep footprints plus a margin apart. */
    static boolean clear(Tier tier, Anchor anchor, ToIntFunction<Tier> spacingOf) {
        for (Tier other : Tier.values()) {
            if (other.rank < tier.rank) continue;
            int spacing = spacingOf.applyAsInt(other);
            long cellX = Math.floorDiv(anchor.x(), spacing), cellZ = Math.floorDiv(anchor.z(), spacing);
            long limit = tier.half + other.half + 16;
            for (long dx = -1; dx <= 1; dx++) for (long dz = -1; dz <= 1; dz++) {
                Anchor o = cellAnchor(other, spacing, cellX + dx, cellZ + dz);
                if (o.x() == anchor.x() && o.z() == anchor.z() && other == tier) continue;
                long ddx = o.x() - anchor.x(), ddz = o.z() - anchor.z();
                if (ddx * ddx + ddz * ddz >= limit * limit) continue;
                if (other != tier) return false;
                if (o.id() < anchor.id()) return false;
            }
        }
        return true;
    }

    /** True when the whole footprint (shell included) lies inside the chunk plus its 16-block populate margin. */
    static boolean fitsWindow(Tier tier, int anchorX, int anchorZ, int chunkX, int chunkZ) {
        int reach = tier.half + 1;
        return anchorX - reach >= chunkX * 16 - 16 && anchorX + reach <= chunkX * 16 + 31
            && anchorZ - reach >= chunkZ * 16 - 16 && anchorZ + reach <= chunkZ * 16 + 31;
    }

    // ---------- rooms (interior boxes relative to the anchor) ----------
    static List<Room> rooms(Tier tier) {
        return switch (tier) {
            case SMALL -> List.of(new Room("chamber", -6, -3, 4, 3, 4), new Room("alcove", 6, -1, 7, 1, 3));
            case MEDIUM -> List.of(
                new Room("hall", -6, -4, 6, 4, 6),
                new Room("sleeping", -11, -10, -5, -6, 4), new Room("bank", -3, -10, 3, -6, 4), new Room("kitchen", 5, -10, 11, -6, 4));
            case LARGE -> List.of(
                new Room("hall", -14, -9, 14, 10, 8),
                new Room("sleeping", -19, -20, -11, -12, 4), new Room("sleeping", -9, -20, -1, -12, 4),
                new Room("kitchen", 1, -20, 9, -12, 4), new Room("workshop", 11, -20, 19, -12, 4),
                new Room("bank", -21, -8, -17, 2, 4), new Room("council", 17, -8, 21, 2, 4),
                new Room("farm", -20, 13, 20, 20, 5));
        };
    }

    static Pool pool(Tier tier) {
        return switch (tier) {
            case SMALL -> null;
            case MEDIUM -> new Pool(0, 0, 4, 3, 3);
            case LARGE -> new Pool(0, 1, 10, 7, 4);
        };
    }

    /** Hall corner where the entrance stairwell descends (centre of its 3x3 ring), or null for the ladder-shaft tier. */
    static int[] stairwell(Tier tier) {
        return switch (tier) { case SMALL -> null; case MEDIUM -> new int[]{5, 3}; case LARGE -> new int[]{13, 9}; };
    }

    // ---------- organic pool ----------
    private static double phase(long seed, int k) { return (mix(seed * 31 + k) >>> 11) / (double) (1L << 53) * Math.PI * 2; }

    /** Water depth in blocks at an anchor-relative column: 0 outside the pool, 1 on the shallow shelf up to maxDepth in the middle. */
    static int poolDepth(long seed, Pool pool, int dx, int dz) {
        double x = (dx - pool.cx()) / (double) pool.rx(), z = (dz - pool.cz()) / (double) pool.rz();
        double d = Math.sqrt(x * x + z * z);
        if (d == 0) return pool.maxDepth();
        double theta = Math.atan2(z, x);
        double r = 1 + 0.12 * Math.sin(3 * theta + phase(seed, 1)) + 0.06 * Math.sin(5 * theta + phase(seed, 2));
        double n = d / r;
        if (n >= 1) return 0;
        return Math.min(pool.maxDepth(), 1 + (int) ((1 - n) * pool.maxDepth()));
    }

    /** Outer reach of the pool along each axis, including the wobble. */
    static int reachX(Pool p) { return (int) Math.ceil(p.rx() * 1.18); }
    static int reachZ(Pool p) { return (int) Math.ceil(p.rz() * 1.18); }
}
