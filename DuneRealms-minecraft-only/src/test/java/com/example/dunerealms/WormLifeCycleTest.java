package com.example.dunerealms;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class WormLifeCycleTest {
    private final WormLifeCycle.Timing t = WormLifeCycle.Timing.defaults();

    @Test void everyBloomReleasesTenMakers() { assertEquals(10, WormLifeCycle.MAKERS_PER_BLOOM); }

    @Test void stagesFollowTheFilmCycle() {
        assertEquals(WormLifeCycle.Stage.SANDTROUT, WormLifeCycle.stage(t, 0));
        assertEquals(WormLifeCycle.Stage.LITTLE_MAKER, WormLifeCycle.stage(t, t.trout()));
        assertEquals(WormLifeCycle.Stage.JUVENILE, WormLifeCycle.stage(t, t.wormStart()));
        assertEquals(WormLifeCycle.Stage.ADULT, WormLifeCycle.stage(t, t.wormStart() + t.growth()));
        assertEquals(WormLifeCycle.Stage.ANCIENT, WormLifeCycle.stage(t, t.lifespan() - 1));
        assertEquals(WormLifeCycle.Stage.EXPIRED, WormLifeCycle.stage(t, t.lifespan()));
    }

    @Test void growthIsZeroUntilAWormThenRisesToFull() {
        assertEquals(0, WormLifeCycle.growth(t, t.wormStart() - 1));
        assertEquals(0.25, WormLifeCycle.growth(t, t.wormStart()), 1e-9);
        assertEquals(1.0, WormLifeCycle.growth(t, t.wormStart() + t.growth()), 1e-9);
        assertEquals(1.6, WormLifeCycle.growth(t, t.lifespan()), 1e-9);
        double previous = 0;
        for (long age = t.wormStart(); age <= t.wormStart() + t.growth(); age += t.growth() / 50) {
            double g = WormLifeCycle.growth(t, age);
            assertTrue(g >= previous);
            previous = g;
        }
    }

    @Test void sizeIsSnappedAndBounded() {
        for (long age = t.wormStart(); age < t.lifespan(); age += 3_600_000L) {
            double s = WormLifeCycle.size(t, age);
            assertTrue(s >= 0.25 && s <= 1.6);
            assertEquals(0, (s / 0.05) - Math.rint(s / 0.05), 1e-6);
        }
        assertEquals(0, WormLifeCycle.size(t, 0));
    }

    @Test void unrecordedWormsAreGrownAdults() {
        long age = WormLifeCycle.adultAge(t);
        assertEquals(WormLifeCycle.Stage.ADULT, WormLifeCycle.stage(t, age));
        assertEquals(1.0, WormLifeCycle.size(t, age), 1e-9);
    }

    @Test void ancientWormsAreBiggerThanAdultsWhichAreBiggerThanYoung() {
        double young = WormLifeCycle.size(t, t.wormStart() + t.growth() / 10), adult = WormLifeCycle.size(t, WormLifeCycle.adultAge(t)),
            ancient = WormLifeCycle.size(t, t.lifespan() - 1);
        assertTrue(young < adult && adult < ancient);
        assertEquals(1.6, ancient, 0.051);
    }

    @Test void olderWormsAreTougherHitHarderAndLeaveMoreSpice() {
        assertEquals(1.0, WormLifeCycle.healthFactor(1.0), 1e-9);
        assertEquals(1.0, WormLifeCycle.damageFactor(1.0), 1e-9);
        assertEquals(1.0, WormLifeCycle.spiceFactor(1.0), 1e-9);
        assertTrue(WormLifeCycle.healthFactor(0.25) < 0.2 && WormLifeCycle.healthFactor(1.6) > 1.8);
        assertTrue(WormLifeCycle.damageFactor(0.25) < WormLifeCycle.damageFactor(1.6));
        assertTrue(WormLifeCycle.spiceFactor(0.25) < 0.1 + 1e-9 + 0.0 || WormLifeCycle.spiceFactor(0.25) < WormLifeCycle.spiceFactor(1.6));
        assertTrue(WormLifeCycle.spiceFactor(1.6) > 2.5);
    }

    @Test void healthBarAlwaysHasTheRequestedWidth() {
        assertEquals("||||||||||", WormLifeCycle.healthBar(500, 500, 10));
        assertEquals("|||||.....", WormLifeCycle.healthBar(250, 500, 10));
        assertEquals("|.........", WormLifeCycle.healthBar(1, 500, 10));
        assertEquals("..........", WormLifeCycle.healthBar(0, 500, 10));
        assertEquals("..........", WormLifeCycle.healthBar(5, 0, 10));
    }

    @Test void fremenAreAlmostNeverHeardAndEveryoneElseAlwaysIs() {
        assertTrue(WormLifeCycle.heard(false, 0.0005, 0.99));
        assertTrue(WormLifeCycle.heard(true, 0.0005, 0.0004));
        assertFalse(WormLifeCycle.heard(true, 0.0005, 0.0006));
    }

    @Test void impossibleTimingsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new WormLifeCycle.Timing(1, 1, 10, 5));
        assertThrows(IllegalArgumentException.class, () -> new WormLifeCycle.Timing(0, 1, 1, 100));
    }

    @Test void vibrationBuildsDecaysAndIgnoresQuietEvents() {
        assertEquals(0, WormLifeCycle.weight("sculk_sensor_tendrils_clicking"));
        assertTrue(WormLifeCycle.weight("note_block_play") > WormLifeCycle.weight("step"));
        var meter = new WormLifeCycle.VibrationMeter();
        assertEquals(10, meter.add(1000, 10, 2), 1e-9);
        assertEquals(10 - 4 + 5, meter.add(3000, 5, 2), 1e-9);
        assertEquals(0 + 1, meter.add(1_000_000, 1, 2), 1e-9);
        meter.reset();
        assertEquals(0, meter.score());
    }
}
