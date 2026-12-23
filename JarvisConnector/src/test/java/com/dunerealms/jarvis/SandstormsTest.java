package com.dunerealms.jarvis;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class SandstormsTest {
    @Test void schedulePhasesRunInOrderAndAreDeterministic() {
        long seed = 12345;
        int storms = 0;
        for (long slot = 0; slot < 200; slot++) {
            long start = Sandstorms.start(seed, slot);
            assertEquals(start, Sandstorms.start(seed, slot));
            if (start < 0) continue;
            storms++;
            assertTrue(start >= slot * Sandstorms.PERIOD + Sandstorms.WARNING);
            assertTrue(start + Sandstorms.DURATION <= (slot + 1) * Sandstorms.PERIOD);
            assertEquals(Sandstorms.Phase.WARNING, Sandstorms.phase(seed, start - 1));
            assertEquals(Sandstorms.Phase.PEAK, Sandstorms.phase(seed, start + 100));
            assertEquals(Sandstorms.Phase.FADING, Sandstorms.phase(seed, start + Sandstorms.DURATION - 1));
            assertNotEquals(Sandstorms.Phase.PEAK, Sandstorms.phase(seed, start + Sandstorms.DURATION + 1));
        }
        assertTrue(storms > 110 && storms < 170, "about 70% of slots, got " + storms);
    }

    @Test void stormsDoNotOverlapAndMostOfTheTimeIsClear() {
        long clear = 0, total = 200 * Sandstorms.PERIOD / 60;
        for (long t = 0; t < 200 * Sandstorms.PERIOD; t += 60) if (Sandstorms.phase(7, t) == Sandstorms.Phase.CLEAR) clear++;
        assertTrue(clear > total * 0.7, "clear share " + (double) clear / total);
    }
}
