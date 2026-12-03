package com.example.dunenpc;

/** Pure helpers that turn an offset into words a player can follow. North is -Z, east is +X. */
final class SmugglerLocator {
    private static final String[] POINTS = {"north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west"};
    private SmugglerLocator() { }

    static String direction(double dx, double dz) {
        double degrees = Math.toDegrees(Math.atan2(dx, -dz));
        if (degrees < 0) degrees += 360;
        return POINTS[(int) Math.round(degrees / 45.0) % 8];
    }
    static int distance(double dx, double dz) { return (int) Math.round(Math.hypot(dx, dz)); }
    static String describe(double dx, double dz) {
        int blocks = distance(dx, dz);
        return blocks < 6 ? "right beside you" : blocks + " blocks " + direction(dx, dz);
    }
    /** Index of the closest point, or -1 when there is none. */
    static int nearest(double[] xs, double[] zs, double x, double z) {
        int best = -1; double bestSquared = Double.MAX_VALUE;
        for (int i = 0; i < xs.length && i < zs.length; i++) {
            double squared = Math.pow(xs[i] - x, 2) + Math.pow(zs[i] - z, 2);
            if (squared < bestSquared) { bestSquared = squared; best = i; }
        }
        return best;
    }
    static boolean within(double[] xs, double[] zs, double x, double z, double radius) {
        int index = nearest(xs, zs, x, z);
        return index >= 0 && Math.pow(xs[index] - x, 2) + Math.pow(zs[index] - z, 2) <= radius * radius;
    }
}
