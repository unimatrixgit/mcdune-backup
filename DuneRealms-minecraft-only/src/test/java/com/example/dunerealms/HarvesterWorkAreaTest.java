package com.example.dunerealms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class HarvesterWorkAreaTest {
    @Test
    void enforcesInclusiveLimitsInBothDirections() {
        checkLimit(HarvesterWorkArea.Profile.FARM, 32);
        checkLimit(HarvesterWorkArea.Profile.MELANGE, 64);
        checkLimit(HarvesterWorkArea.Profile.LIGHT_SPICE, 128);
    }

    @Test
    void scansReversedCornersWithoutSkippingOrRepeatingColumns() {
        var area = HarvesterWorkArea.between(HarvesterWorkArea.Profile.FARM, 2, 1, -1, -1);
        assertEquals(12, area.columns());
        for (int i = 0; i < area.columns(); i++) {
            assertEquals(-1 + i / 3, area.xAt(i));
            assertEquals(-1 + i % 3, area.zAt(i));
        }
    }

    @Test
    void farmScansDockLevelAndFourLevelsOnBothSides() {
        assertEquals(java.util.List.of(0, -1, 1, -2, 2, -3, 3, -4, 4),
            java.util.stream.IntStream.range(0, HarvesterWorkArea.FARM_SCAN_LEVELS)
                .map(HarvesterWorkArea::farmYOffset).boxed().toList());
    }

    private static void checkLimit(HarvesterWorkArea.Profile profile, int side) {
        assertEquals(side * side, HarvesterWorkArea.between(profile, 0, 0, side - 1, side - 1).columns());
        assertThrows(IllegalArgumentException.class, () -> HarvesterWorkArea.between(profile, 0, 0, side, 0));
        assertThrows(IllegalArgumentException.class, () -> HarvesterWorkArea.between(profile, 0, 0, 0, -side));
        assertThrows(IllegalArgumentException.class,
            () -> HarvesterWorkArea.between(profile, Integer.MIN_VALUE, 0, Integer.MAX_VALUE, 0));
    }
}
