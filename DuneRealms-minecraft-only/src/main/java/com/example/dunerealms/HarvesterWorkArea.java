package com.example.dunerealms;

/** Inclusive horizontal bounds for a harvester's loaded-column scan. */
record HarvesterWorkArea(int minX, int minZ, int maxX, int maxZ) {
    static final int FARM_VERTICAL_REACH = 4;
    static final int FARM_SCAN_LEVELS = FARM_VERTICAL_REACH * 2 + 1;

    static int farmYOffset(int level) {
        int distance = (level + 1) / 2;
        return level % 2 == 0 ? distance : -distance;
    }

    enum Profile {
        FARM(32), MELANGE(64), LIGHT_SPICE(128);

        private final int maximumSide;

        Profile(int maximumSide) {
            this.maximumSide = maximumSide;
        }
    }

    static HarvesterWorkArea between(Profile profile, int firstX, int firstZ, int secondX, int secondZ) {
        var area = new HarvesterWorkArea(Math.min(firstX, secondX), Math.min(firstZ, secondZ),
            Math.max(firstX, secondX), Math.max(firstZ, secondZ));
        if ((long) area.maxX - area.minX + 1 > profile.maximumSide
            || (long) area.maxZ - area.minZ + 1 > profile.maximumSide) {
            throw new IllegalArgumentException("Work area exceeds " + profile.maximumSide + " × "
                + profile.maximumSide + " blocks");
        }
        return area;
    }

    int depth() {
        return maxZ - minZ + 1;
    }

    int width() {
        return maxX - minX + 1;
    }

    static Profile spiceProfile(String world) {
        return world.equals("salusa_secundus") ? Profile.LIGHT_SPICE : Profile.MELANGE;
    }

    int columns() {
        return width() * depth();
    }

    int xAt(int index) {
        return minX + index / depth();
    }

    int zAt(int index) {
        return minZ + index % depth();
    }
}
