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

    @Test void restoredHourlyCapCannotBeResetWithClockDrift() {
        var previous = new MachineRules.HourlyCap(1000, 100);
        assertNull(previous.consume(900, 30, 120));
        assertNull(previous.consume(2000, 30, 120));
        var accepted = previous.consume(3_601_000, 30, 120);
        assertEquals(new MachineRules.HourlyCap(3_601_000, 30), accepted);
        assertNull(accepted.consume(3_602_000, -20, 120));
    }

    @Test void cargoWearAndHourCountersMustAdvanceTogether() {
        var spec = MachineRules.harvester(MachineRules.Type.FREMEN, false);
        var previous = new MachineRules.Cargo(62, 599, new MachineRules.HourlyCap(1000, 100));
        assertNull(previous.load(spec, 3, 1000));
        var next = previous.load(spec, 2, 1000);
        assertEquals(64, next.units());
        assertEquals(600, next.harvested());
        assertEquals(102, next.cap().used());
        var unloaded = next.unload(50);
        assertEquals(14, unloaded.units());
        assertNull(unloaded.load(spec, 1, 9000000));
    }

    @Test void refineryOutputConservesRawAndNeverOverflowsBuffer() {
        var fremen = MachineRules.refinery(MachineRules.Type.FREMEN);
        var house = MachineRules.refinery(MachineRules.Type.HOUSE);
        assertTrue(house.refinedPerBatch() > fremen.refinedPerBatch() && house.batchTicks() < fremen.batchTicks());
        assertEquals(new MachineRules.RefineryStock(0, 2, 2, 0),
            new MachineRules.RefineryStock(8, 0, 0, 0).advance(fremen, fremen.batchTicks() * 2));
        assertEquals(new MachineRules.RefineryStock(3, 0, 0, 0),
            new MachineRules.RefineryStock(3, 0, 0, 0).advance(fremen, Integer.MAX_VALUE));
        var full = new MachineRules.RefineryStock(256, 255, 0, 0);
        assertSame(full, full.advance(house, Integer.MAX_VALUE));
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
    @Test void deliveryOnlyUsesAnOwnedNearbyRefineryOfTheSameSpiceFamily() {
        var world = java.util.UUID.randomUUID();
        var owner = java.util.UUID.randomUUID();
        var minerHome = new MachineLedger.Position(world, 0, 70, 0);
        var receiverHome = new MachineLedger.Position(world, 16, 70, 0);
        var farHome = new MachineLedger.Position(world, 65, 70, 0);
        var cargo = new MachineRules.Cargo(0, 0, new MachineRules.HourlyCap(0, 0));
        var empty = new MachineRules.RefineryStock(0, 0, 0, 0);
        var miner = new MachineLedger.Stock(java.util.UUID.randomUUID(), owner, MachineLedger.Kind.HARVESTER,
            MachineRules.Type.HOUSE, minerHome, 0, cargo, empty);
        var refinery = new MachineLedger.Stock(java.util.UUID.randomUUID(), owner, MachineLedger.Kind.REFINERY,
            MachineRules.Type.FREMEN, receiverHome, 0, cargo, empty);
        assertTrue(MachineRoutes.compatible(miner, refinery));
        assertFalse(MachineRoutes.compatible(miner, new MachineLedger.Stock(refinery.id(), owner, refinery.kind(),
            MachineRules.Type.SARDAUKAR, receiverHome, 0, cargo, empty)));
        assertFalse(MachineRoutes.compatible(miner, new MachineLedger.Stock(refinery.id(), java.util.UUID.randomUUID(),
            refinery.kind(), refinery.type(), receiverHome, 0, cargo, empty)));
        assertFalse(MachineRoutes.compatible(miner, new MachineLedger.Stock(refinery.id(), owner, refinery.kind(),
            refinery.type(), farHome, 0, cargo, empty)));
    }
}
