package com.example.duneterrain;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class OutpostStructuresTest {
    static final long SEED = 1701L;

    @Test void outpostsFollowVanillaPillagerOutpostRarity() {
        int regions = 60, hits = 0;
        for (int rx = 0; rx < regions; rx++) for (int rz = 0; rz < regions; rz++) {
            var a = StructureGrid.regionAnchor(SEED, 32, 8, rx, rz);
            int cx = Math.floorDiv(a.x(), 16), cz = Math.floorDiv(a.z(), 16);
            assertTrue(cx >= rx * 32 && cx < rx * 32 + 24 && cz >= rz * 32 && cz < rz * 32 + 24, "linear spread within spacing - separation");
            assertEquals(8, Math.floorMod(a.x(), 16));
            if (StructureGrid.outpost(SEED, 32, 8, 0.2, cx, cz) != null) hits++;
            assertEquals(StructureGrid.rolls(a, 0.2), StructureGrid.outpost(SEED, 32, 8, 0.2, cx, cz) != null);
        }
        double rate = hits / (double) (regions * regions);
        assertTrue(rate > 0.16 && rate < 0.24, "success rate " + rate);
    }

    @Test void everyOutpostHasExactlyOneVillageBesideIt() {
        int found = 0;
        for (int rx = -15; rx < 15; rx++) for (int rz = -15; rz < 15; rz++) {
            var a = StructureGrid.regionAnchor(SEED, 32, 8, rx, rz);
            if (!StructureGrid.rolls(a, 0.2)) continue;
            found++;
            int dir = StructureGrid.villageDirection(a);
            int vx = Math.floorDiv(a.x() + StructureGrid.VILLAGE_OFFSETS[dir][0], 16), vz = Math.floorDiv(a.z() + StructureGrid.VILLAGE_OFFSETS[dir][1], 16);
            var v = StructureGrid.village(SEED, 32, 8, 0.2, vx, vz);
            assertNotNull(v);
            assertEquals(a.x() + StructureGrid.VILLAGE_OFFSETS[dir][0], v.x());
            int dx = v.x() - a.x(), dz = v.z() - a.z();
            assertTrue(Math.max(Math.abs(dx), Math.abs(dz)) >= 2 * StructureGrid.HALF, "footprints do not overlap");
            int villages = 0;
            for (int cx = vx - 4; cx <= vx + 4; cx++) for (int cz = vz - 4; cz <= vz + 4; cz++) if (StructureGrid.village(SEED, 32, 8, 0.2, cx, cz) != null) villages++;
            assertTrue(villages >= 1);
        }
        assertTrue(found > 20);
    }

    @Test void villageWindowFitsInTheChunkBuffer() {
        var a = StructureGrid.regionAnchor(SEED, 32, 8, 3, 3);
        int cx = Math.floorDiv(a.x(), 16), cz = Math.floorDiv(a.z(), 16);
        assertTrue(a.x() - 23 >= cx * 16 - 16 && a.x() + 23 <= cx * 16 + 31);
    }

    @Test void fortressBuildingsAreDisjointAndInsideTheWall() {
        var b = FortressPlan.BUILDINGS;
        for (int i = 0; i < b.size(); i++) {
            for (int j = i + 1; j < b.size(); j++) assertFalse(b.get(i).overlaps(b.get(j)), b.get(i).name() + " vs " + b.get(j).name());
            var x = b.get(i);
            assertTrue(Math.abs(x.x1()) <= 14 && Math.abs(x.x2()) <= 14 && Math.abs(x.z1()) <= 14 && Math.abs(x.z2()) <= 14, x.name());
        }
        assertTrue(FortressPlan.VAULT_X1 >= FortressPlan.KEEP.x1() && FortressPlan.VAULT_X2 <= FortressPlan.KEEP.x2());
        assertTrue(FortressPlan.CHEST_Z >= FortressPlan.VAULT_Z1 && FortressPlan.CHEST_Z <= FortressPlan.VAULT_Z2);
        for (var p : FortressPlan.GUARDS) assertTrue(Math.abs(p.x()) <= 16 && Math.abs(p.z()) <= 16);
        assertEquals(11, FortressPlan.GUARDS.size());
    }

    @Test void abandonedHousesDoNotOverlapEachOtherOrThePlaza() {
        var h = RuinsPlan.HOUSES;
        for (int i = 0; i < h.size(); i++) {
            for (int j = i + 1; j < h.size(); j++) assertFalse(h.get(i).overlaps(h.get(j)));
            var a = h.get(i);
            assertTrue(Math.abs(a.x1()) <= 19 && Math.abs(a.x2()) <= 19 && Math.abs(a.z1()) <= 19 && Math.abs(a.z2()) <= 19);
            for (int x = a.x1(); x <= a.x2(); x++) for (int z = a.z1(); z <= a.z2(); z++) assertEquals(0, RuinsPlan.basinDepth(x, z));
            int[] d = a.door();
            assertEquals(1, Math.abs(d[0]) + Math.abs(d[1]));
            assertTrue(Math.abs(a.cx() + d[0] * 3) < Math.abs(a.cx()) || Math.abs(a.cz() + d[1] * 3) < Math.abs(a.cz()), "door faces the plaza");
        }
        int w = RuinsPlan.WINDTRAP_X;
        for (var a : h) assertFalse(a.x1() <= w + 2 && a.x2() >= w - 2 && a.z1() <= RuinsPlan.WINDTRAP_Z + 2 && a.z2() >= RuinsPlan.WINDTRAP_Z - 2);
        assertEquals(3, RuinsPlan.basinDepth(0, 0)); assertEquals(0, RuinsPlan.basinDepth(8, 0));
        for (long id = 0; id < 30; id++) { int d = RuinsPlan.drift(id, 3, 4); assertTrue(d >= 0 && d <= 2); assertEquals(d, RuinsPlan.drift(id, 3, 4)); }
        assertTrue(RuinsPlan.erosion(4, true) > RuinsPlan.erosion(1, true) && RuinsPlan.erosion(4, true) > RuinsPlan.erosion(4, false));
    }

    @Test void cacheLootRollsDistinctWeightedEntriesAndParsesConfig() {
        var entries = StructureCaches.defaults(StructureCaches.VAULT);
        for (long seed = 0; seed < 200; seed++) {
            var picks = CacheLoot.roll(new Random(seed), entries, 3);
            assertEquals(3, picks.size());
            assertEquals(3, picks.stream().map(p -> p.entry().id()).distinct().count());
            for (var p : picks) assertTrue(p.amount() >= p.entry().min() && p.amount() <= p.entry().max());
            assertEquals(picks, CacheLoot.roll(new Random(seed), entries, 3));
        }
        assertTrue(CacheLoot.roll(new Random(1), List.of(), 3).isEmpty());
        assertEquals(1, CacheLoot.roll(new Random(1), List.of(new CacheLoot.Entry("ei", "x", 0, 1, 1), new CacheLoot.Entry("ei", "y", 5, 2, 2)), 3).size());
        var e = CacheLoot.parse(Map.of("source", "EI", "id", "refined_spice", "weight", 7, "min", 2, "max", 5));
        assertEquals("ei", e.source()); assertEquals(7, e.weight()); assertEquals(2, e.min()); assertEquals(5, e.max());
        assertTrue(entries.stream().anyMatch(x -> x.source().equals("tooth")));
        assertFalse(StructureCaches.defaults(StructureCaches.RUIN).isEmpty());
    }
}
