package com.example.dunerealms;

import java.util.Random;

/** Outpost-scale random spread: one candidate per 32 chunks, with a one-in-five reduction. */
final class WormBloomPlacement {
    static final int SPACING = 32, SEPARATION = 8;
    private static final long SALT = 165745296L;
    private WormBloomPlacement() {}

    static boolean candidate(long seed, int chunkX, int chunkZ) {
        int regionX = Math.floorDiv(chunkX, SPACING), regionZ = Math.floorDiv(chunkZ, SPACING);
        Random spread = new Random(seed + regionX * 341873128712L + regionZ * 132897987541L + SALT);
        int x = regionX * SPACING + spread.nextInt(SPACING - SEPARATION);
        int z = regionZ * SPACING + spread.nextInt(SPACING - SEPARATION);
        if (x != chunkX || z != chunkZ) return false;
        // Independent reduction avoids bias from the candidate's two offset draws.
        return new Random(seed ^ ((long) chunkX * 341873128712L) ^ ((long) chunkZ * 132897987541L) ^ SALT).nextInt(5) == 0;
    }
}
