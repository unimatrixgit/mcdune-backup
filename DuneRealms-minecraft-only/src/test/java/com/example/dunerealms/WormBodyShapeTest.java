package com.example.dunerealms;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class WormBodyShapeTest {
    @Test void everyRingOverlapsItsNeighbourSoTheBodyIsOnePiece() {
        double[] size = SandwormModel.ringSizes(), at = SandwormModel.ringOffsets();
        for (int i = 1; i < size.length; i++) {
            double gap = at[i] - at[i - 1];
            assertTrue(gap > 0);
            assertTrue(gap < Math.min(size[i], size[i - 1]) * 0.8, "ring " + i + " is detached");
        }
    }

    @Test void bodyTapersButNeverVanishes() {
        double[] size = SandwormModel.ringSizes();
        for (int i = 1; i < size.length; i++) assertTrue(size[i] < size[i - 1]);
        assertTrue(size[size.length - 1] >= 1.5);
    }
}
