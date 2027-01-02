package com.example.duneterrain;

final class OrdosSulfurRange {
    static final int MUSHROOM_FIELDS_RADIUS = 145;

    private OrdosSulfurRange() {}

    static boolean near(double islandDistance) {
        return islandDistance < MUSHROOM_FIELDS_RADIUS;
    }
}
