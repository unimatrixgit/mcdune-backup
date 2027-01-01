package com.example.duneterrain;

/**
 * Extra Arrakis rock features that sit between the large highlands: steep buttes, clusters of thin monoliths and rock arches.
 * Positions come from their own grid, so the existing highland grid and every already generated chunk are left alone.
 * Everything here is pure geometry derived from the seed, so neighbouring chunks always agree.
 */
final class RockOutcrops {
    /** Farthest a feature reaches from its centre; the centre is kept this far inside its cell. */
    static final int EXTENT = 30;
    enum Kind { BUTTE, MONOLITHS, ARCH }
    record Outcrop(Kind kind, long seed, long centerX, long centerZ, int size, int height, double cos, double sin) {}
    /** Solid rock runs from the natural ground up to top, except for an opening from holeBottom to holeTop (empty when holeTop < holeBottom). */
    record Column(int top, int holeBottom, int holeTop) {
        boolean hasHole() { return holeTop >= holeBottom; }
    }

    private RockOutcrops() {}

    /** The feature belonging to one grid cell, or null when the cell is empty. */
    static Outcrop cell(long cellX, long cellZ, int spacing, double chance, int[] weights) {
        long seed = RockPlateaus.noiseSeed(cellX * 0x9E3779B97F4A7C15L ^ cellZ * 0xC2B2AE3D27D4EB4FL ^ 0x4F5554435250L);
        if (unit(seed) >= chance) return null;
        int room = Math.max(1, spacing - EXTENT * 2);
        long cx = cellX * spacing + EXTENT + Math.floorMod(RockPlateaus.noiseSeed(seed ^ 0x165667B19E3779F9L), room);
        long cz = cellZ * spacing + EXTENT + Math.floorMod(RockPlateaus.noiseSeed(seed ^ 0x85EBCA77C2B2AE63L), room);
        long pick = Math.floorMod(RockPlateaus.noiseSeed(seed ^ 0x2545F4914F6CDD1DL), Math.max(1, weights[0] + weights[1] + weights[2]));
        Kind kind = pick < weights[0] ? Kind.BUTTE : pick < weights[0] + weights[1] ? Kind.MONOLITHS : Kind.ARCH;
        long h = RockPlateaus.noiseSeed(seed ^ 0x9E3779B97F4A7C15L);
        double angle = unit(h) * Math.PI;
        return switch (kind) {
            case BUTTE -> new Outcrop(kind, seed, cx, cz, 10 + (int)Math.floorMod(h >>> 8, 9L), 18 + (int)Math.floorMod(h >>> 16, 21L), Math.cos(angle), Math.sin(angle));
            case MONOLITHS -> new Outcrop(kind, seed, cx, cz, 8 + (int)Math.floorMod(h >>> 8, 7L), 14 + (int)Math.floorMod(h >>> 16, 31L), Math.cos(angle), Math.sin(angle));
            case ARCH -> new Outcrop(kind, seed, cx, cz, 14 + (int)Math.floorMod(h >>> 8, 9L), 16 + (int)Math.floorMod(h >>> 16, 11L), Math.cos(angle), Math.sin(angle));
        };
    }

    /** The rock in one world column; ground is the natural surface height at the feature's centre. Null when the column holds none. */
    static Column column(Outcrop o, long x, long z, int ground, int baseY) {
        double dx = x - o.centerX(), dz = z - o.centerZ();
        if (dx * dx + dz * dz > (double)EXTENT * EXTENT) return null;
        return switch (o.kind()) {
            case BUTTE -> butte(o, dx, dz, ground, baseY, x, z);
            case MONOLITHS -> monoliths(o, dx, dz, ground, baseY);
            case ARCH -> arch(o, dx, dz, ground, baseY);
        };
    }

    private static Column butte(Outcrop o, double dx, double dz, int ground, int baseY, long x, long z) {
        double u = dx * o.cos() + dz * o.sin(), v = -dx * o.sin() + dz * o.cos();
        double warp = 0.16 * RockPlateaus.noise(x / 9.0, z / 9.0, o.seed());
        double dist = Math.sqrt(u * u + v * v / 0.55) / o.size() + warp;
        double depth = 1.0 - dist;
        if (depth <= 0) return null;
        // A steep wall that reaches full height quickly, then a nearly flat cap with a one-block lip.
        double wall = Math.min(1.0, depth / 0.14);
        int top = ground + (int)Math.floor(o.height() * Math.sqrt(wall)) + (RockPlateaus.noise(x / 5.0, z / 5.0, ~o.seed()) > 0.35 && wall >= 1 ? 1 : 0);
        return top > baseY ? new Column(top, 1, 0) : null;
    }

    private static Column monoliths(Outcrop o, double dx, double dz, int ground, int baseY) {
        int count = 3 + (int)Math.floorMod(o.seed() >>> 4, 4L);
        int best = 0;
        for (int i = 0; i < count; i++) {
            long h = RockPlateaus.noiseSeed(o.seed() + i * 0x9E3779B97F4A7C15L);
            double angle = unit(h) * Math.PI * 2, reach = 2 + unit(h >>> 7) * (o.size());
            double sx = Math.cos(angle) * reach, sz = Math.sin(angle) * reach;
            double radius = 2.0 + unit(h >>> 13) * 2.0;
            double height = o.height() * (0.45 + 0.55 * unit(h >>> 21));
            double dist = Math.hypot(dx - sx, dz - sz);
            if (dist >= radius) continue;
            best = Math.max(best, (int)Math.floor(height * Math.pow(1.0 - dist / radius, 0.7)));
        }
        return best > 0 && ground + best > baseY ? new Column(ground + best, 1, 0) : null;
    }

    private static Column arch(Outcrop o, double dx, double dz, int ground, int baseY) {
        double u = dx * o.cos() + dz * o.sin(), v = -dx * o.sin() + dz * o.cos();
        double thick = 4.5, opening = o.size() / 2.0, half = opening + thick, width = 3.5;
        if (Math.abs(v) > width || Math.abs(u) >= half) return null;
        int outer = ground + (int)Math.round(o.height() * Math.sqrt(1 - (u / half) * (u / half)));
        if (outer <= baseY) return null;
        int holeTop = 0, holeBottom = 1;
        if (Math.abs(u) < opening) {
            holeTop = ground + (int)Math.round((o.height() - thick) * Math.sqrt(1 - (u / opening) * (u / opening)));
            holeBottom = baseY + 1;
        }
        return new Column(outer, holeBottom, holeTop);
    }

    private static double unit(long h) { return (h >>> 11) * 0x1.0p-53; }
}
