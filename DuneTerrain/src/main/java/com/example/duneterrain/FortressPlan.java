package com.example.duneterrain;

import java.util.List;

/** Pure geometry of the Harkonnen garrison fortress, relative to its anchor (x east, z south, gate on the south wall). */
final class FortressPlan {
    private FortressPlan() {}

    record Box(String name, int x1, int z1, int x2, int z2) {
        boolean overlaps(Box o) { return x1 <= o.x2 && x2 >= o.x1 && z1 <= o.z2 && z2 >= o.z1; }
        boolean contains(int x, int z) { return x >= x1 && x <= x2 && z >= z1 && z <= z2; }
    }
    /** Guard post: level 0 = courtyard ground, 1 = tower top, 2 = keep upper floor, 3 = keep ground floor. */
    record Post(int x, int z, int level) {}

    static final int WALL = 16, TOWER_HEIGHT = 11;
    static final int[][] TOWERS = {{-WALL, -WALL}, {WALL, -WALL}, {-WALL, WALL}, {WALL, WALL}};

    /** Outer boxes of the courtyard buildings; none may overlap. The vault sits under the keep. */
    static final Box KEEP = new Box("keep", -7, -13, 7, -1), PAD = new Box("pad", -13, 3, -5, 11),
        CELLS = new Box("cells", 5, 2, 13, 9), DEPOT = new Box("depot", 5, 11, 13, 14), GATE = new Box("gate", -2, 15, 2, 16);
    static final List<Box> BUILDINGS = List.of(KEEP, PAD, CELLS, DEPOT);

    /** Vault interior (relative x/z) and chest position, below the keep. */
    static final int VAULT_X1 = -6, VAULT_X2 = 6, VAULT_Z1 = -12, VAULT_Z2 = -4, CHEST_X = 0, CHEST_Z = -11;

    static final List<Post> GUARDS = List.of(
        new Post(-3, 6, 0), new Post(3, 6, 0), new Post(0, -0, 0), new Post(10, 0, 0), new Post(-10, 0, 0),
        new Post(-16, -16, 1), new Post(16, -16, 1), new Post(-16, 16, 1), new Post(16, 16, 1),
        new Post(-3, -6, 3), new Post(3, -6, 3));
    static final Post COMMANDER = new Post(0, -8, 2);

    static boolean insideCourtyard(int x, int z) { return Math.abs(x) <= WALL - 2 && Math.abs(z) <= WALL - 2; }
}
