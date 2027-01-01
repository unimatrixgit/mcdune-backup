package com.example.dunerealms;

import java.util.Map;

/**
 * Pure life-cycle maths for Shai-Hulud, following the Dune films: a dying worm leaves a spice bloom, the bloom
 * releases sandtrout ("tiny makers"), the sandtrout become Little Makers, and a surviving Little Maker grows into
 * a worm that ends its own life with another bloom. No Bukkit types, so every number here is unit tested.
 */
final class WormLifeCycle {
    /** Little Makers released by every spice bloom. */
    static final int MAKERS_PER_BLOOM = 10;
    /** 1.0 is a mature worm; a young worm starts at a quarter of that and an ancient one grows to 1.6 times it. */
    static final double MIN_SIZE = 0.25, ADULT_SIZE = 1.0, MAX_SIZE = 1.6, SIZE_STEP = 0.05;
    private static final long HOUR = 3_600_000L, DAY = 24 * HOUR;

    enum Stage { SANDTROUT, LITTLE_MAKER, JUVENILE, ADULT, ANCIENT, EXPIRED }

    /** Durations in milliseconds. A worm's whole lifespan is {@code lifespan}; it is ancient for its last fifth. */
    record Timing(long trout, long maker, long growth, long lifespan) {
        Timing {
            if (trout <= 0 || maker <= 0 || growth <= 0 || lifespan <= 0
                || trout >= lifespan || maker >= lifespan - trout || growth >= lifespan - trout - maker)
                throw new IllegalArgumentException("Lifespan must exceed sandtrout + maker + growth time");
        }
        static Timing defaults() { return new Timing(HOUR, 6 * HOUR, 14 * DAY, 60 * DAY); }
        static Timing ofHours(double trout, double maker, double growthDays, double lifespanDays) {
            if (!Double.isFinite(trout) || !Double.isFinite(maker) || !Double.isFinite(growthDays) || !Double.isFinite(lifespanDays))
                throw new IllegalArgumentException("Life durations must be finite");
            return new Timing((long) (trout * HOUR), (long) (maker * HOUR), (long) (growthDays * DAY), (long) (lifespanDays * DAY));
        }
        long wormStart() { return trout + maker; }
    }

    private WormLifeCycle() {}

    static Stage stage(Timing t, long age) {
        if (age < 0) age = 0;
        if (age < t.trout()) return Stage.SANDTROUT;
        if (age < t.wormStart()) return Stage.LITTLE_MAKER;
        if (age >= t.lifespan()) return Stage.EXPIRED;
        if (age >= t.lifespan() - t.lifespan() / 5) return Stage.ANCIENT;
        return age < t.wormStart() + t.growth() ? Stage.JUVENILE : Stage.ADULT;
    }

    /** Fraction of full size (0 before it is a worm), eased so growth is fast early and settles near maturity. */
    static double growth(Timing t, long age) {
        if (age < t.wormStart()) return 0;
        double x = Math.min(1.0, (double) (age - t.wormStart()) / t.growth());
        double eased = x * x * (3 - 2 * x);
        if (age < t.wormStart() + t.growth()) return MIN_SIZE + (ADULT_SIZE - MIN_SIZE) * eased;
        // Worms never stop growing: "specimens over 400 metres" are the old ones, so size keeps rising to the end of life.
        double y = Math.min(1.0, (double) (age - t.wormStart() - t.growth()) / (t.lifespan() - t.wormStart() - t.growth()));
        return ADULT_SIZE + (MAX_SIZE - ADULT_SIZE) * y * y * (3 - 2 * y);
    }

    /** Growth snapped to {@link #SIZE_STEP} so the block-display model is only rebuilt when the step changes. */
    static double size(Timing t, long age) {
        double g = growth(t, age);
        if (g <= 0) return 0;
        double snapped = Math.round(g / SIZE_STEP) * SIZE_STEP;
        return Math.max(MIN_SIZE, Math.min(MAX_SIZE, snapped));
    }

    /** Age to give a worm that has no recorded birth: a newly mature adult. */
    static long adultAge(Timing t) { return t.wormStart() + t.growth(); }

    // ---- what size means: older worms are tougher, hit harder and leave more spice -----------------------------

    /** Multiplier on configured health: a young worm is fragile, an ancient one is far harder to kill. */
    static double healthFactor(double size) { return Math.pow(size, 1.4); }
    /** Multiplier on configured attack damage. */
    static double damageFactor(double size) { return Math.pow(size, 1.1); }
    /** Multiplier on the spice a dying worm leaves in its bloom (square of size: volume of spice grows with the worm). */
    static double spiceFactor(double size) { return size * size; }

    /** Text health bar such as {@code ||||||....}, always {@code width} characters. */
    static String healthBar(double health, double max, int width) {
        double ratio = max <= 0 ? 0 : Math.max(0, Math.min(1, health / max));
        int full = (int) Math.ceil(ratio * width - 1e-9);
        if (max > 0 && health > 0 && full == 0) full = 1;
        return "|".repeat(full) + ".".repeat(width - full);
    }

    // ---- warden-style vibration ------------------------------------------------------------------------------

    /** Vibration weights by game-event key. Sneaking and quiet movement emit no game event, so they add nothing. */
    static final Map<String, Integer> VIBRATION = Map.ofEntries(
        Map.entry("step", 1), Map.entry("hit_ground", 3), Map.entry("block_place", 4), Map.entry("block_destroy", 4),
        Map.entry("projectile_land", 2), Map.entry("entity_damage", 5), Map.entry("note_block_play", 40),
        Map.entry("explode", 20), Map.entry("elytra_glide", 1), Map.entry("swim", 1));

    /** Fremen walk out of rhythm: only this share of their vibrations reaches a worm. Everyone else is always heard. */
    static boolean heard(boolean fremen, double fremenChance, double roll) { return roll < (fremen ? fremenChance : 1.0) * 0.5; }

    static int weight(String eventKey) { return VIBRATION.getOrDefault(eventKey, 0); }

    /** Rhythm score that builds with vibration and bleeds away over time, like the Warden's anger. */
    static final class VibrationMeter {
        private double score;
        private long last;
        double add(long now, double amount, double decayPerSecond) {
            if (last != 0 && now > last) score = Math.max(0, score - (now - last) / 1000.0 * decayPerSecond);
            last = now;
            score += Math.max(0, amount);
            return score;
        }
        void reset() { score = 0; }
        double score() { return score; }
    }
}
