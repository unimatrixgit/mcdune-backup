package com.example.duneterrain;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RockOutcropsTest {
    private static final int[] WEIGHTS = {4, 4, 2};

    @Test void cellsAreDeterministicAndStayInsideTheirCell() {
        int found = 0;
        for (long cx = -20; cx <= 20; cx++) for (long cz = -20; cz <= 20; cz++) {
            var a = RockOutcrops.cell(cx, cz, 150, 0.6, WEIGHTS);
            assertEquals(a, RockOutcrops.cell(cx, cz, 150, 0.6, WEIGHTS));
            if (a == null) continue;
            found++;
            assertTrue(a.centerX() - RockOutcrops.EXTENT >= cx * 150 && a.centerX() + RockOutcrops.EXTENT <= cx * 150 + 150);
            assertTrue(a.centerZ() - RockOutcrops.EXTENT >= cz * 150 && a.centerZ() + RockOutcrops.EXTENT <= cz * 150 + 150);
        }
        assertTrue(found > 600 && found < 1000, "about 60% of 1681 cells, got " + found);
    }

    @Test void allThreeKindsAppearAndWeightsCanSwitchOne() {
        var kinds = new java.util.EnumSet[]{java.util.EnumSet.noneOf(RockOutcrops.Kind.class)};
        for (long cx = -30; cx <= 30; cx++) for (long cz = -30; cz <= 30; cz++) {
            var o = RockOutcrops.cell(cx, cz, 150, 1.0, WEIGHTS);
            kinds[0].add(o.kind());
        }
        assertEquals(3, kinds[0].size());
        for (long cx = -10; cx <= 10; cx++) for (long cz = -10; cz <= 10; cz++)
            assertEquals(RockOutcrops.Kind.ARCH, RockOutcrops.cell(cx, cz, 150, 1.0, new int[]{0, 0, 1}).kind());
    }

    @Test void columnsStayWithinSaneBoundsAndSolidTopsAreAboveTheGround() {
        for (long cx = -6; cx <= 6; cx++) for (long cz = -6; cz <= 6; cz++) {
            var o = RockOutcrops.cell(cx, cz, 150, 1.0, WEIGHTS);
            int rock = 0;
            for (long x = o.centerX() - 32; x <= o.centerX() + 32; x++) for (long z = o.centerZ() - 32; z <= o.centerZ() + 32; z++) {
                var c = RockOutcrops.column(o, x, z, 70, 66);
                if (c == null) continue;
                rock++;
                assertTrue(c.top() > 66 && c.top() <= 70 + 50, o.kind() + " top " + c.top());
                if (c.hasHole()) assertTrue(c.holeBottom() > 66 && c.holeTop() < c.top());
            }
            assertTrue(rock > 20, o.kind() + " has rock");
        }
    }

    @Test void archesLeaveAWalkableOpeningAndButtesHaveNone() {
        boolean sawHole = false;
        for (long cx = -8; cx <= 8; cx++) for (long cz = -8; cz <= 8; cz++) {
            var o = RockOutcrops.cell(cx, cz, 150, 1.0, WEIGHTS);
            for (long x = o.centerX() - 30; x <= o.centerX() + 30; x++) for (long z = o.centerZ() - 30; z <= o.centerZ() + 30; z++) {
                var c = RockOutcrops.column(o, x, z, 70, 66);
                if (c == null || !c.hasHole()) continue;
                assertEquals(RockOutcrops.Kind.ARCH, o.kind());
                assertEquals(67, c.holeBottom());
                sawHole = true;
            }
        }
        assertTrue(sawHole);
    }
}
