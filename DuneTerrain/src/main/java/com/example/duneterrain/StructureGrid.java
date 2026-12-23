package com.example.duneterrain;

/**
 * Vanilla-style {@code random_spread} placement for the Harkonnen outpost: one attempt per spacing x spacing chunk region
 * (default 32, with 8 chunks of separation, linear spread) that succeeds with probability {@code frequency} (default 0.2).
 * Those are the values of the vanilla pillager_outposts structure set. The abandoned Fremen village is bound to its outpost
 * by a fixed offset chosen from the outpost's id, so every outpost always has one beside it.
 */
final class StructureGrid {
    private StructureGrid() {}

    static final long SALT = 0x4841524b46525453L;
    /** Offsets of the companion village from the outpost, all multiples of 16 so both anchors sit on chunk centres. */
    static final int[][] VILLAGE_OFFSETS = {{64, 0}, {-64, 0}, {0, 64}, {0, -64}, {48, 48}, {-48, 48}, {48, -48}, {-48, -48}};
    static final int HALF = 22;

    /** The outpost anchor of one spread region; independent of whether the frequency roll succeeds. */
    static SietchLayout.Anchor regionAnchor(long seed, int spacing, int separation, long regionX, long regionZ) {
        long h1 = SietchLayout.mix(regionX * 0x9E3779B97F4A7C15L ^ regionZ * 0xC2B2AE3D27D4EB4FL ^ SALT ^ seed);
        long h2 = SietchLayout.mix(regionZ * 0x165667B19E3779F9L ^ regionX * 0x85EBCA77C2B2AE63L ^ ~SALT ^ seed);
        int range = Math.max(1, spacing - separation);
        long chunkX = regionX * spacing + Math.floorMod(h1, range), chunkZ = regionZ * spacing + Math.floorMod(h2, range);
        return new SietchLayout.Anchor((int) chunkX * 16 + 8, (int) chunkZ * 16 + 8, SietchLayout.mix(h1 ^ h2 * 31));
    }

    /** True when the frequency roll for this anchor succeeds. */
    static boolean rolls(SietchLayout.Anchor a, double frequency) {
        return (SietchLayout.mix(a.id() ^ 0x4652455155454e43L) >>> 11) / (double) (1L << 53) < frequency;
    }

    /** The outpost anchored in exactly this chunk, or null. */
    static SietchLayout.Anchor outpost(long seed, int spacing, int separation, double frequency, int chunkX, int chunkZ) {
        var a = regionAnchor(seed, spacing, separation, Math.floorDiv(chunkX, spacing), Math.floorDiv(chunkZ, spacing));
        return Math.floorDiv(a.x(), 16) == chunkX && Math.floorDiv(a.z(), 16) == chunkZ && rolls(a, frequency) ? a : null;
    }

    static int villageDirection(SietchLayout.Anchor outpost) { return (int) Math.floorMod(SietchLayout.mix(outpost.id() ^ 0x56494c4c41474531L), (long) VILLAGE_OFFSETS.length); }

    /** The village anchored in exactly this chunk (the one that belongs to some outpost), or null. */
    static SietchLayout.Anchor village(long seed, int spacing, int separation, double frequency, int chunkX, int chunkZ) {
        for (int i = 0; i < VILLAGE_OFFSETS.length; i++) {
            var o = outpost(seed, spacing, separation, frequency, chunkX - VILLAGE_OFFSETS[i][0] / 16, chunkZ - VILLAGE_OFFSETS[i][1] / 16);
            if (o != null && villageDirection(o) == i) return new SietchLayout.Anchor(chunkX * 16 + 8, chunkZ * 16 + 8, SietchLayout.mix(o.id() ^ 0x56494c4c41474532L));
        }
        return null;
    }
}
