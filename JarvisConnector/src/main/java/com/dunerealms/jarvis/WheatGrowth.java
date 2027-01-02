package com.dunerealms.jarvis;

/** Java wheat has seven advances. Group them into the crop's existing visual stages. */
final class WheatGrowth {
    private WheatGrowth() {}

    static int firstStep(int age, int ripe) {
        return (age * 7 + ripe - 1) / ripe;
    }

    static int stage(int step, int ripe) {
        return Math.min(7, step) * ripe / 7;
    }

    static int divisor(int quarterPoints, boolean crowded) {
        return (crowded ? 200 : 100) / quarterPoints + 1;
    }

    // Geometric skips sample the random selections in a 16^3 section over 20 ticks.
    static long skip(double uniform) {
        return (long) (Math.log1p(-uniform) / Math.log1p(-1.0 / 4096));
    }
}
