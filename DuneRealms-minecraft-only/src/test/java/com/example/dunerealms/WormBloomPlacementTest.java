package com.example.dunerealms;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class WormBloomPlacementTest {
    @Test void sparseDeterministicCandidatesUseOutpostScaleAcrossNegativeCoordinates() {
        int selected = 0;
        for (int rx = -8; rx < 8; rx++) for (int rz = -8; rz < 8; rz++) {
            int inRegion = 0;
            for (int dx = 0; dx < 32; dx++) for (int dz = 0; dz < 32; dz++) {
                int x = rx * 32 + dx, z = rz * 32 + dz;
                boolean candidate = WormBloomPlacement.candidate(932785L, x, z);
                assertEquals(candidate, WormBloomPlacement.candidate(932785L, x, z));
                if (candidate) { assertTrue(dx < 24 && dz < 24); inRegion++; }
            }
            assertTrue(inRegion <= 1); selected += inRegion;
        }
        assertTrue(selected >= 30 && selected <= 75, "20% of 256 regions, observed " + selected);
    }

    @Test void lifespanRejectsOverflowAndNonFiniteDurations() {
        assertThrows(IllegalArgumentException.class, () -> new WormLifeCycle.Timing(Long.MAX_VALUE, 2, 2, 100));
        assertThrows(IllegalArgumentException.class, () -> WormLifeCycle.Timing.ofHours(Double.NaN, 6, 14, 60));
        assertThrows(IllegalArgumentException.class, () -> WormLifeCycle.Timing.ofHours(1, 6, 14, Double.POSITIVE_INFINITY));
        var timing = WormLifeCycle.Timing.defaults();
        assertEquals(WormLifeCycle.Stage.JUVENILE, WormLifeCycle.stage(timing, timing.wormStart()));
        assertEquals(0.25, WormLifeCycle.size(timing, timing.wormStart()), 1e-9);
    }
}
