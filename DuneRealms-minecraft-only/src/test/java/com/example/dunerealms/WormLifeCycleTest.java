package com.example.dunerealms;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class WormLifeCycleTest {
    private final WormLifeCycle.Timing t = WormLifeCycle.Timing.defaults();

    @Test void sizeScalesCombatAndDrops() {
        assertEquals(Math.pow(.25, 1.4), WormLifeCycle.healthFactor(.25), 1e-10);
        assertEquals(Math.pow(1.6, 1.1), WormLifeCycle.damageFactor(1.6), 1e-10);
        assertEquals(.0625, WormLifeCycle.spiceFactor(.25), 1e-10);
        assertEquals(2.56, WormLifeCycle.spiceFactor(1.6), 1e-10);
        assertEquals("|...", WormLifeCycle.healthBar(.1, 100, 4));
        assertEquals("....", WormLifeCycle.healthBar(0, 100, 4));
        assertTrue(WormLifeCycle.heard(true, .0005, .000249));
        assertFalse(WormLifeCycle.heard(true, .0005, .00025));
        assertFalse(WormLifeCycle.heard(false, .0005, .5));
        assertTrue(WormLifeCycle.heard(false, .0005, .499));
    }

    @Test void adjacentModelRingsOverlapAndTaper() {
        double[] radii = SandwormModel.ringSizes();
        double[] centers = SandwormModel.ringOffsets();
        for (int i = 1; i < radii.length; i++) {
            assertTrue(radii[i] < radii[i - 1]);
            assertTrue(centers[i] > centers[i - 1]);
            assertTrue(centers[i] - centers[i - 1] < (radii[i] + radii[i - 1]) / 2);
        }
    }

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
