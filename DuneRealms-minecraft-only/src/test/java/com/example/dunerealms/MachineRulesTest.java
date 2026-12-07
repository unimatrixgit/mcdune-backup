package com.example.dunerealms;

import static org.junit.jupiter.api.Assertions.*;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MachineRulesTest {
    @Test void fremenAreQuietAndHouseIsLoud() {
        assertTrue(MachineRules.harvester(MachineRules.Type.FREMEN, false).vibration() < MachineRules.harvester(MachineRules.Type.HOUSE, false).vibration());
        assertTrue(MachineRules.callChance(1, 1) < MachineRules.callChance(6, 1));
        assertEquals(0, MachineRules.callChance(0, 1));
        assertTrue(MachineRules.callChance(1000, 1) <= 0.5);
    }

    @Test void saluaSpiceLightIsWorthAQuarterSoWorkRunsFourTimesFaster() {
        assertEquals(4.0, MachineRules.lightSpeed(), 1e-9);
        var arrakis = MachineRules.harvester(MachineRules.Type.SARDAUKAR, false);
        var salusa = MachineRules.harvester(MachineRules.Type.SARDAUKAR, true);
        assertEquals(arrakis.intervalTicks() / 4, salusa.intervalTicks());
        assertEquals(arrakis.maxPerHour() * 4, salusa.maxPerHour());
        assertEquals(arrakis.capacity(), salusa.capacity());
    }

    @Test void sardaukarWorkOnlyOnSalusaAndNeverOnArrakis() {
        assertTrue(MachineRules.allowedIn(MachineRules.Type.SARDAUKAR, "salusa_secundus", "arrakis", "salusa_secundus"));
        assertFalse(MachineRules.allowedIn(MachineRules.Type.SARDAUKAR, "arrakis", "arrakis", "salusa_secundus"));
        assertFalse(MachineRules.allowedIn(MachineRules.Type.SARDAUKAR, "arrakis", "arrakis", "arrakis"));
        assertTrue(MachineRules.allowedIn(MachineRules.Type.FREMEN, "arrakis", "arrakis", "salusa_secundus"));
        assertFalse(MachineRules.allowedIn(MachineRules.Type.HOUSE, "world", "arrakis", "salusa_secundus"));
        assertFalse(MachineRules.allowedIn(MachineRules.Type.HOUSE, null, "arrakis", "salusa_secundus"));
    }

    @Test void hourlyCapResetsAfterAnHour() {
        var cap = new MachineRules.HourlyCap();
        assertTrue(cap.tryUse(1_000, 100, 120));
        assertFalse(cap.tryUse(2_000, 30, 120));
        assertTrue(cap.tryUse(1_000 + 3_600_000L, 30, 120));
    }

    @Test void refineryTurnsRawIntoRefinedAndFremenGetWater() {
        var fremen = MachineRules.refinery(MachineRules.Type.FREMEN);
        var house = MachineRules.refinery(MachineRules.Type.HOUSE);
        assertTrue(house.refinedPerBatch() > fremen.refinedPerBatch() && house.batchTicks() < fremen.batchTicks());
        assertEquals(0, house.waterPerBatch());
        var s = new MachineRules.RefineryState(); s.raw = 8;
        assertEquals(2, s.tick(fremen, fremen.batchTicks() * 2));
        assertEquals(2, s.refined); assertEquals(0, s.raw); assertEquals(2, s.water);
        var tiny = new MachineRules.RefineryState(); tiny.raw = 3;
        assertEquals(0, tiny.tick(fremen, 10_000)); assertEquals(0, tiny.refined);
        var many = new MachineRules.RefineryState(); many.raw = 400;
        many.tick(fremen, fremen.batchTicks() * 100);
        assertEquals(fremen.waterCap(), many.water);
    }

    @Test void blueprintStaysInsideFifteenByThirtyAndKeepsTheHomeBlockFree() {
        for (var type : MachineRules.Type.values()) {
            Set<String> seen = new HashSet<>();
            for (var cell : RefineryBlueprint.cells(type)) {
                assertTrue(cell.x() >= 0 && cell.x() < 15 && cell.z() >= 0 && cell.z() < 30, "outside footprint: " + cell);
                assertTrue(cell.y() >= 0 && cell.y() <= RefineryBlueprint.MAX_HEIGHT);
                seen.add(cell.x() + "," + cell.y() + "," + cell.z());
            }
            assertFalse(RefineryBlueprint.cells(type).stream().anyMatch(c -> c.y() == 1 && c.x() == 7 && c.z() == 9), "hall interior at the home block must be free");
            assertTrue(seen.size() > 500);
        }
    }

    @Test void rotationKeepsTheAnchorFixedAndIsReversible() {
        for (int q = 0; q < 4; q++) {
            assertArrayEquals(new int[] {0, 0}, RefineryBlueprint.rotate(7, 9, q));
            int[] a = RefineryBlueprint.rotate(2, 20, q);
            assertEquals(Math.abs(2 - 7) + Math.abs(20 - 9), Math.abs(a[0]) + Math.abs(a[1]));
        }
        assertArrayEquals(RefineryBlueprint.rotate(2, 20, 0), RefineryBlueprint.rotate(2, 20, 4));
    }
}
