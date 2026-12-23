package com.example.duneterrain;

import static org.junit.jupiter.api.Assertions.*;
import com.example.duneterrain.SietchLayout.Tier;
import java.util.*;
import org.junit.jupiter.api.Test;

class SietchLayoutTest {
    static int spacing(Tier t) { return t.spacing; }

    @Test void anchorsAreDeterministicAndChunkCentred() {
        for (Tier t : Tier.values()) for (int c = -3; c <= 3; c++) {
            var a = SietchLayout.cellAnchor(t, t.spacing, c, -c);
            assertEquals(a, SietchLayout.cellAnchor(t, t.spacing, c, -c));
            assertEquals(8, Math.floorMod(a.x(), 16)); assertEquals(8, Math.floorMod(a.z(), 16));
        }
    }

    @Test void everyAnchorIsFoundByExactlyItsOwnChunk() {
        for (Tier t : Tier.values()) for (int cell = -2; cell <= 2; cell++) {
            var a = SietchLayout.cellAnchor(t, t.spacing, cell, 3 - cell);
            int cx = Math.floorDiv(a.x(), 16), cz = Math.floorDiv(a.z(), 16);
            assertEquals(a, SietchLayout.anchor(t, t.spacing, cx, cz));
            assertNull(SietchLayout.anchor(t, t.spacing, cx + 1, cz));
            assertTrue(SietchLayout.fitsWindow(t, a.x(), a.z(), cx, cz));
        }
    }

    @Test void clearRejectsOverlapsAndKeepsLargerTier() {
        int checked = 0, rejected = 0;
        for (long cx = -40; cx < 40; cx++) for (long cz = -40; cz < 40; cz++) {
            var s = SietchLayout.cellAnchor(Tier.SMALL, Tier.SMALL.spacing, cx, cz);
            boolean ok = SietchLayout.clear(Tier.SMALL, s, SietchLayoutTest::spacing);
            checked++; if (!ok) rejected++;
            for (long lx = -2; lx <= 2; lx++) for (long lz = -2; lz <= 2; lz++) {
                var l = SietchLayout.cellAnchor(Tier.LARGE, Tier.LARGE.spacing, lx, lz);
                long dx = l.x() - s.x(), dz = l.z() - s.z(), lim = Tier.SMALL.half + Tier.LARGE.half + 16;
                if (dx * dx + dz * dz < lim * lim) assertFalse(ok);
            }
        }
        assertTrue(checked > rejected);
        var l = SietchLayout.cellAnchor(Tier.LARGE, Tier.LARGE.spacing, 0, 0);
        assertTrue(SietchLayout.clear(Tier.LARGE, l, SietchLayoutTest::spacing));
    }

    @Test void roomsStayInsideTheFootprint() {
        for (Tier t : Tier.values()) for (var r : SietchLayout.rooms(t)) {
            for (int v : new int[]{r.x1() - 1, r.x2() + 1, r.z1() - 1, r.z2() + 1}) assertTrue(Math.abs(v) <= t.half, t + " " + r);
            assertTrue(r.x1() <= r.x2() && r.z1() <= r.z2());
        }
    }

    @Test void smallHasNoPoolMediumAndLargeDo() {
        assertNull(SietchLayout.pool(Tier.SMALL)); assertNotNull(SietchLayout.pool(Tier.MEDIUM)); assertNotNull(SietchLayout.pool(Tier.LARGE));
        assertEquals(3, SietchLayout.rooms(Tier.MEDIUM).size() - 1);
        assertEquals(1L, SietchLayout.rooms(Tier.LARGE).stream().filter(r -> r.kind().equals("farm")).count());
    }

    @Test void poolIsOrganicInsideTheHallAndDeepestInTheMiddle() {
        for (Tier t : new Tier[]{Tier.MEDIUM, Tier.LARGE}) {
            var p = SietchLayout.pool(t); var hall = SietchLayout.rooms(t).get(0);
            for (long seed = 1; seed <= 50; seed++) {
                assertEquals(p.maxDepth(), SietchLayout.poolDepth(seed, p, p.cx(), p.cz()));
                Set<Integer> depths = new TreeSet<>(); int wet = 0;
                for (int x = hall.x1(); x <= hall.x2(); x++) for (int z = hall.z1(); z <= hall.z2(); z++) {
                    int d = SietchLayout.poolDepth(seed, p, x, z);
                    if (d > 0) { wet++; depths.add(d); assertTrue(d <= p.maxDepth()); }
                }
                assertTrue(wet > 20); assertTrue(depths.size() >= 3, "stepped shelf");
                for (int x = p.cx() - SietchLayout.reachX(p) - 2; x <= p.cx() + SietchLayout.reachX(p) + 2; x++)
                    for (int z = p.cz() - SietchLayout.reachZ(p) - 2; z <= p.cz() + SietchLayout.reachZ(p) + 2; z++)
                        if (SietchLayout.poolDepth(seed, p, x, z) > 0) assertTrue(hall.contains(x, z), "pool inside hall with a rim");
            }
            assertNotEquals(poolMask(1, p), poolMask(2, p));
        }
    }

    static String poolMask(long seed, SietchLayout.Pool p) {
        StringBuilder b = new StringBuilder();
        for (int x = -15; x <= 15; x++) for (int z = -12; z <= 12; z++) b.append(SietchLayout.poolDepth(seed, p, x, z) > 0 ? '1' : '0');
        return b.toString();
    }

    @Test void stairwellFitsInsideTheHall() {
        for (Tier t : new Tier[]{Tier.MEDIUM, Tier.LARGE}) {
            var h = SietchLayout.rooms(t).get(0); var s = SietchLayout.stairwell(t);
            assertTrue(h.contains(s[0] + 1, s[1] + 1) && h.contains(s[0] - 1, s[1] - 1));
        }
        assertNull(SietchLayout.stairwell(Tier.SMALL));
    }
}
