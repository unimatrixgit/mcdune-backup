package com.example.dunerealms;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;

/**
 * The refinery yard: 15 blocks wide and 30 long, nothing outside it. Local x runs 0..14, z runs 0..29 from the landing
 * pad (front) to the silo yard, y 0 is floor level. The home block sits at {@link #ANCHOR_X}, 0, {@link #ANCHOR_Z},
 * inside the hall behind the intake door. Pure data, so it is unit tested for bounds.
 */
final class RefineryBlueprint {
    static final int WIDTH = 15, LENGTH = 30, MAX_HEIGHT = 16, ANCHOR_X = 7, ANCHOR_Z = 9;
    record Cell(int x, int y, int z, Material material) {}

    private RefineryBlueprint() {}

    static List<Cell> cells(MachineRules.Type type) {
        boolean fremen = type == MachineRules.Type.FREMEN, sardaukar = type == MachineRules.Type.SARDAUKAR;
        Material floor = fremen ? Material.SMOOTH_SANDSTONE : sardaukar ? Material.POLISHED_BLACKSTONE : Material.STONE_BRICKS;
        Material wall = fremen ? Material.CUT_SANDSTONE : sardaukar ? Material.BLACKSTONE : Material.POLISHED_ANDESITE;
        Material trim = fremen ? Material.ORANGE_TERRACOTTA : sardaukar ? Material.RED_CONCRETE : Material.YELLOW_CONCRETE;
        Material roof = fremen ? Material.SANDSTONE_SLAB : sardaukar ? Material.POLISHED_BLACKSTONE_SLAB : Material.SMOOTH_STONE_SLAB;
        Material silo = fremen ? Material.SMOOTH_SANDSTONE : sardaukar ? Material.GRAY_CONCRETE : Material.LIGHT_GRAY_CONCRETE;
        List<Cell> out = new ArrayList<>();
        for (int x = 0; x < WIDTH; x++) for (int z = 0; z < LENGTH; z++) {
            boolean stripe = z < 8 && ((x + z) / 2) % 2 == 0;
            out.add(new Cell(x, 0, z, z < 8 && stripe ? trim : floor));
        }
        // landing pad low wall
        for (int z = 0; z < 8; z++) { out.add(new Cell(0, 1, z, wall)); out.add(new Cell(WIDTH - 1, 1, z, wall)); }
        // hall z 8..17, walls 6 high, door in the pad-facing wall
        for (int x = 0; x < WIDTH; x++) for (int z = 8; z <= 17; z++) for (int y = 1; y <= 6; y++) {
            boolean edge = x == 0 || x == WIDTH - 1 || z == 8 || z == 17;
            if (!edge) continue;
            boolean door = z == 8 && x >= 6 && x <= 8 && y <= 3;
            boolean window = y == 4 && ((x % 4 == 2 && (z == 17 || z == 8)) || ((z == 11 || z == 14) && (x == 0 || x == WIDTH - 1)));
            if (door) continue;
            out.add(new Cell(x, y, z, window ? Material.GLASS_PANE : y == 6 ? trim : wall));
        }
        for (int x = 0; x < WIDTH; x++) for (int z = 8; z <= 17; z++) out.add(new Cell(x, 7, z, roof));
        // exhaust stack on the hall roof
        for (int y = 8; y <= 14; y++) out.add(new Cell(12, y, 12, y == 14 ? Material.BLACKSTONE_WALL : wall));
        // pipes to the silo
        for (int z = 18; z <= 20; z++) out.add(new Cell(7, 3, z, Material.IRON_BARS));
        // silo: radius 3 around (7, 24), 14 high, domed
        for (int y = 1; y <= 14; y++) for (int x = 4; x <= 10; x++) for (int z = 21; z <= 27; z++) {
            double dx = x - 7, dz = z - 24, d = Math.sqrt(dx * dx + dz * dz);
            if (d <= 3.2 && d > 2.1) out.add(new Cell(x, y, z, y % 5 == 0 ? trim : silo));
        }
        for (int x = 5; x <= 9; x++) for (int z = 22; z <= 26; z++)
            if (Math.hypot(x - 7, z - 24) <= 2.1) out.add(new Cell(x, 15, z, silo));
        out.add(new Cell(7, 16, 24, Material.LIGHTNING_ROD));
        // output bay in front of the silo
        out.add(new Cell(6, 1, 19, Material.BARREL)); out.add(new Cell(8, 1, 19, Material.BARREL));
        if (fremen) out.add(new Cell(12, 1, 10, Material.WATER_CAULDRON));
        return out;
    }

    /** Maps a local cell to world offsets from the anchor for one of four facings (0..3 quarter turns). */
    static int[] rotate(int lx, int lz, int quarterTurns) {
        int dx = lx - ANCHOR_X, dz = lz - ANCHOR_Z;
        return switch (((quarterTurns % 4) + 4) % 4) {
            case 1 -> new int[] {-dz, dx};
            case 2 -> new int[] {-dx, -dz};
            case 3 -> new int[] {dz, -dx};
            default -> new int[] {dx, dz};
        };
    }
}
