package com.example.duneterrain;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.block.data.*;
import org.bukkit.block.data.type.*;
import org.bukkit.event.*;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.generator.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/**
 * House Harkonnen garrison fortress (pillager-outpost mechanic): walled, black polished stone, four searchlight towers,
 * a three-storey keep with barracks, armoury and command room, a landing pad, a cell block and a vault under the keep.
 * Garrison pillagers are spawned and topped up by {@link FortressGarrison}; vault loot is rolled on first open by {@link StructureCaches}.
 */
final class HarkonnenFortress extends BlockPopulator implements Listener {
    /** Key of the previous temple-style fortress; chests it already generated keep their loot rules. */
    static final NamespacedKey LOOT = new NamespacedKey("dunerealms", "chests/old-harkonnen-fortress");
    static final int SPACING_DEFAULT = 32, SEPARATION_DEFAULT = 8;
    static final double FREQUENCY_DEFAULT = 0.2;

    private final DuneTerrain plugin;
    HarkonnenFortress(DuneTerrain plugin) { this.plugin = plugin; }

    static int spacing(org.bukkit.configuration.file.FileConfiguration c) { return Math.max(4, c.getInt("harkonnen-fortress.spacing-chunks", SPACING_DEFAULT)); }
    static int separation(org.bukkit.configuration.file.FileConfiguration c) { return Math.max(0, Math.min(spacing(c) - 1, c.getInt("harkonnen-fortress.separation-chunks", SEPARATION_DEFAULT))); }
    static double frequency(org.bukkit.configuration.file.FileConfiguration c) { return Math.max(0, Math.min(1, c.getDouble("harkonnen-fortress.frequency", FREQUENCY_DEFAULT))); }
    static SietchLayout.Anchor outpostAt(org.bukkit.configuration.file.FileConfiguration c, long seed, int cx, int cz) {
        return StructureGrid.outpost(seed, spacing(c), separation(c), frequency(c), cx, cz);
    }

    @Override public void populate(WorldInfo world, Random random, int cx, int cz, LimitedRegion region) {
        if (!world.getName().equalsIgnoreCase("arrakis") || !plugin.getConfig().getBoolean("harkonnen-fortress.enabled", true)) return;
        var anchor = outpostAt(plugin.getConfig(), world.getSeed(), cx, cz);
        if (anchor == null) return;
        new Site(region, anchor, world.getMinHeight(), world.getMaxHeight()).run();
    }

    /** Pre-existing chests from the old temple keep working: add the faction kit to their generated loot. */
    @EventHandler(ignoreCancelled = true) public void loot(LootGenerateEvent e) {
        if (!e.getLootTable().getKey().equals(LOOT)) return;
        List<ItemStack> items = new ArrayList<>(e.getLoot());
        items.addAll(StructureCaches.coreKit("Harkonnen"));
        e.setLoot(items);
    }

    private static final Material BR = Material.POLISHED_BLACKSTONE_BRICKS, PLINTH = Material.BLACKSTONE, ACC = Material.CHISELED_POLISHED_BLACKSTONE,
        F1 = Material.POLISHED_BLACKSTONE, F2 = Material.DEEPSLATE_TILES, AIR = Material.AIR;

    private final class Site {
        final LimitedRegion r; final int ax, az, minY, maxY; final long id; int P;
        Site(LimitedRegion r, SietchLayout.Anchor a, int minY, int maxY) { this.r = r; this.ax = a.x(); this.az = a.z(); this.id = a.id(); this.minY = minY; this.maxY = maxY; }

        void put(int dx, int y, int dz, Material m) { int x = ax + dx, z = az + dz; if (r.isInRegion(x, y, z)) r.setType(x, y, z, m); }
        void data(int dx, int y, int dz, BlockData d) { int x = ax + dx, z = az + dz; if (r.isInRegion(x, y, z)) r.setBlockData(x, y, z, d); }
        int hy(int dx, int dz) { return r.getHighestBlockYAt(ax + dx, az + dz); }
        void box(int x1, int y1, int z1, int x2, int y2, int z2, Material m) {
            for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) put(x, y, z, m);
        }
        /** Hollow stone box: shell material on all faces, air inside. Rows y1..y2 are the interior. */
        void room(int x1, int z1, int x2, int z2, int y1, int y2, Material shell, Material floor, Material ceil) {
            box(x1 - 1, y1 - 1, z1 - 1, x2 + 1, y2 + 1, z2 + 1, shell);
            box(x1 - 1, y1 - 1, z1 - 1, x2 + 1, y1 - 1, z2 + 1, floor);
            box(x1 - 1, y2 + 1, z1 - 1, x2 + 1, y2 + 1, z2 + 1, ceil);
            box(x1, y1, z1, x2, y2, z2, AIR);
        }
        BlockData facing(Material m, BlockFace f) { BlockData d = m.createBlockData(); if (d instanceof Directional dir) dir.setFacing(f); return d; }
        BlockData stairs(Material m, BlockFace f) { Stairs s = (Stairs) m.createBlockData(); s.setFacing(f); return s; }
        void lantern(int dx, int y, int dz, boolean hanging, Material m) { Lantern l = (Lantern) m.createBlockData(); l.setHanging(hanging); data(dx, y, dz, l); }
        void lamp(int dx, int y, int dz) { Lightable l = (Lightable) Material.REDSTONE_LAMP.createBlockData(); l.setLit(true); data(dx, y, dz, l); }
        void bed(int fx, int y, int fz) {
            Bed foot = (Bed) Material.BLACK_BED.createBlockData(); foot.setFacing(BlockFace.NORTH); foot.setPart(Bed.Part.FOOT);
            Bed head = (Bed) Material.BLACK_BED.createBlockData(); head.setFacing(BlockFace.NORTH); head.setPart(Bed.Part.HEAD);
            data(fx, y, fz, foot); data(fx, y, fz - 1, head);
        }
        void banner(int dx, int y, int dz, BlockFace f) { data(dx, y, dz, facing(Material.RED_WALL_BANNER, f)); }

        void run() {
            int sum = 0, n = 0;
            for (int dx = -18; dx <= 18; dx += 6) for (int dz = -18; dz <= 18; dz += 6) { sum += hy(dx, dz); n++; }
            Material top = r.getType(ax, hy(0, 0), az);
            if (top == Material.WATER || top == Material.LAVA || top == Material.ICE || top == Material.PACKED_ICE) return;
            P = Math.round(sum / (float) n);
            if (P - 12 <= minY || P + 18 >= maxY) return;
            terrain(); courtyard(); wall(); gate(); for (int[] t : FortressPlan.TOWERS) tower(t[0], t[1]);
            keep(); vault(); pad(); cells(); depot();
        }

        // ---------- ground ----------
        void terrain() {
            for (int dx = -20; dx <= 20; dx++) for (int dz = -20; dz <= 20; dz++) {
                int g = hy(dx, dz);
                boolean skirt = Math.max(Math.abs(dx), Math.abs(dz)) > 17;
                for (int y = g + 1; y <= Math.max(g, P + 14); y++) if (y > P || !skirt) put(dx, y, dz, AIR);
                for (int y = g; y < P; y++) put(dx, y, dz, skirt ? Material.SANDSTONE : PLINTH);
                if (g != P && !skirt || g < P) put(dx, P, dz, skirt ? Material.SAND : F1);
            }
        }
        void courtyard() {
            for (int dx = -14; dx <= 14; dx++) for (int dz = -14; dz <= 14; dz++)
                put(dx, P, dz, (Math.floorDiv(dx, 2) + Math.floorDiv(dz, 2)) % 2 == 0 ? F1 : F2);
            for (int dz = 0; dz <= 16; dz++) for (int dx = -1; dx <= 1; dx++) put(dx, P, dz, Material.POLISHED_BASALT);
        }

        // ---------- perimeter ----------
        void wall() {
            for (int dx = -17; dx <= 17; dx++) for (int dz = -17; dz <= 17; dz++) {
                int d = Math.max(Math.abs(dx), Math.abs(dz));
                if (d < 15 || d > 16 || Math.min(Math.abs(dx), Math.abs(dz)) > 15) continue;
                box(dx, P + 1, dz, dx, P + 2, dz, PLINTH); box(dx, P + 3, dz, dx, P + 6, dz, BR);
                if ((dx + dz) % 2 == 0) put(dx, P + 7, dz, BR);
            }
        }
        void gate() {
            box(-2, P + 1, 15, 2, P + 7, 16, AIR);
            box(-3, P + 5, 15, 3, P + 6, 16, BR); box(-1, P + 5, 15, 1, P + 5, 16, ACC);
            for (int s : new int[]{-3, 3}) { box(s, P + 1, 15, s, P + 9, 16, ACC); lantern(s, P + 10, 15, false, Material.SOUL_LANTERN); }
            for (int s : new int[]{-2, 2}) lantern(s, P + 4, 15, true, Material.SOUL_LANTERN);
            banner(-5, P + 5, 14, BlockFace.NORTH); banner(5, P + 5, 14, BlockFace.NORTH);
        }
        void tower(int tx, int tz) {
            int sx = tx < 0 ? -1 : 1;
            box(tx - 2, P + 1, tz - 2, tx + 2, P + 2, tz + 2, PLINTH);
            box(tx - 2, P + 3, tz - 2, tx + 2, P + FortressPlan.TOWER_HEIGHT, tz + 2, BR);
            box(tx - 1, P + 1, tz - 1, tx + 1, P + FortressPlan.TOWER_HEIGHT - 1, tz + 1, AIR);
            box(tx - 2, P + FortressPlan.TOWER_HEIGHT, tz - 2, tx + 2, P + FortressPlan.TOWER_HEIGHT, tz + 2, F2);
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
                if ((Math.abs(dx) == 2 || Math.abs(dz) == 2) && (dx + dz) % 2 == 0) put(tx + dx, P + FortressPlan.TOWER_HEIGHT + 1, tz + dz, BR);
            box(tx - 2, P + FortressPlan.TOWER_HEIGHT + 1, tz - 2, tx - 2, P + FortressPlan.TOWER_HEIGHT + 1, tz - 2, ACC);
            // searchlight: a lit lamp stack on a pedestal
            put(tx, P + FortressPlan.TOWER_HEIGHT + 1, tz, ACC); lamp(tx, P + FortressPlan.TOWER_HEIGHT + 2, tz);
            box(tx - sx * 2, P + 1, tz, tx - sx * 2, P + 2, tz, AIR);                      // door toward the courtyard
            int lx = tx + sx;                                                               // ladder against the outer wall
            Ladder ladder = (Ladder) Material.LADDER.createBlockData(); ladder.setFacing(sx < 0 ? BlockFace.EAST : BlockFace.WEST);
            for (int y = P + 1; y <= P + FortressPlan.TOWER_HEIGHT; y++) data(lx, y, tz, ladder);
            put(lx, P + FortressPlan.TOWER_HEIGHT, tz, AIR); data(lx, P + FortressPlan.TOWER_HEIGHT, tz, ladder);
            lantern(tx - sx, P + FortressPlan.TOWER_HEIGHT - 1, tz, true, Material.SOUL_LANTERN);
            for (int y = P + 4; y <= P + 8; y += 4) put(tx, y, tz + (tz < 0 ? -2 : 2), Material.BLACK_STAINED_GLASS_PANE);   // slit windows
        }

        // ---------- keep ----------
        void keep() {
            var K = FortressPlan.KEEP;
            box(K.x1(), P, K.z1(), K.x2(), P, K.z2(), F2);
            room(K.x1() + 1, K.z1() + 1, K.x2() - 1, K.z2() - 1, P + 1, P + 4, BR, F2, F1);
            room(K.x1() + 1, K.z1() + 1, K.x2() - 1, K.z2() - 1, P + 6, P + 9, BR, F2, F2);
            box(K.x1(), P + 1, K.z1(), K.x2(), P + 2, K.z2(), PLINTH);
            box(K.x1() + 1, P + 1, K.z1() + 1, K.x2() - 1, P + 2, K.z2() - 1, AIR);
            box(K.x1() + 1, P + 1, K.z1() + 1, K.x2() - 1, P + 4, K.z2() - 1, AIR);
            box(K.x1() + 1, P + 5, K.z1() + 1, K.x2() - 1, P + 5, K.z2() - 1, F1);
            box(K.x1() + 1, P + 6, K.z1() + 1, K.x2() - 1, P + 9, K.z2() - 1, AIR);
            for (int x = K.x1(); x <= K.x2(); x++) for (int z = K.z1(); z <= K.z2(); z++)
                if ((x == K.x1() || x == K.x2() || z == K.z1() || z == K.z2()) && (x + z) % 2 == 0) put(x, P + 11, z, BR);
            box(-1, P + 1, -1, 1, P + 3, -1, AIR);                                          // entrance
            box(-2, P + 1, -1, -2, P + 4, -1, ACC); box(2, P + 1, -1, 2, P + 4, -1, ACC); box(-1, P + 4, -1, 1, P + 4, -1, ACC);
            for (int x : new int[]{-5, -2, 2, 5}) for (int y : new int[]{P + 3, P + 8}) { put(x, y, -13, Material.BLACK_STAINED_GLASS_PANE); if (x != -2 && x != 2 || y != P + 3) put(x, y, -1, Material.BLACK_STAINED_GLASS_PANE); }
            for (int z : new int[]{-10, -6}) for (int y : new int[]{P + 3, P + 8}) { put(-7, y, z, Material.BLACK_STAINED_GLASS_PANE); put(7, y, z, Material.BLACK_STAINED_GLASS_PANE); }
            banner(-5, P + 6, 0, BlockFace.SOUTH); banner(5, P + 6, 0, BlockFace.SOUTH);
            groundFloor(); upperFloor(); roof();
        }
        void groundFloor() {
            for (int x : new int[]{-6, -4}) for (int z : new int[]{-3, -6, -9}) bed(x, P + 1, z);
            put(-5, P + 1, -3, Material.BARREL); put(-5, P + 1, -9, Material.BARREL);
            Material[] bench = {Material.SMITHING_TABLE, Material.GRINDSTONE, Material.ANVIL, Material.BLAST_FURNACE, Material.BARREL, Material.BARREL};
            for (int i = 0; i < bench.length; i++) put(1 + i, P + 1, -12, bench[i]);
            for (int z = -11; z <= -9; z++) put(6, P + 1, z, Material.BARREL);
            for (int z = -2; z >= -11; z -= 3) { lantern(-1, P + 4, z, true, Material.SOUL_LANTERN); lantern(1, P + 4, z, true, Material.SOUL_LANTERN); }
            // stairs: up to the command room (x=6) and down to the vault (x=5)
            for (int j = 0; j < 5; j++) {
                box(6, P + 2 + j, -3 - j, 6, P + 4 + j, -3 - j, AIR);
                data(6, P + 1 + j, -3 - j, stairs(Material.POLISHED_BLACKSTONE_BRICK_STAIRS, BlockFace.SOUTH));
            }
            for (int i = 0; i < 5; i++) {
                box(5, P - i + 1, -3 - i, 5, P + 3, -3 - i, AIR);
                data(5, P - i, -3 - i, stairs(Material.POLISHED_BLACKSTONE_BRICK_STAIRS, BlockFace.SOUTH));
            }
        }
        void upperFloor() {
            put(0, P + 6, -12, Material.LECTERN); put(-2, P + 6, -12, Material.CARTOGRAPHY_TABLE); put(2, P + 6, -12, Material.LOOM);
            for (int x = -3; x <= 3; x++) put(x, P + 6, -7, Material.BLACKSTONE_SLAB);
            for (int z = -10; z <= -3; z++) if (z != -7) put(0, P + 6, z, Material.RED_CARPET);
            for (int x : new int[]{-4, 0, 4}) banner(x, P + 8, -12, BlockFace.SOUTH);
            for (int z : new int[]{-3, -8}) { lantern(-3, P + 9, z, true, Material.SOUL_LANTERN); lantern(3, P + 9, z, true, Material.SOUL_LANTERN); }
            put(-5, P + 6, -4, Material.BARREL); put(-5, P + 6, -11, Material.BARREL);
            box(-6, P + 6, -11, -6, P + 6, -9, Material.BOOKSHELF);
            Ladder ladder = (Ladder) Material.LADDER.createBlockData(); ladder.setFacing(BlockFace.SOUTH);
            for (int y = P + 6; y <= P + 10; y++) data(5, y, -12, ladder);
            put(5, P + 10, -12, AIR); data(5, P + 10, -12, ladder);
        }
        void roof() {
            box(-6, P + 10, -12, 6, P + 10, -2, F2); put(5, P + 10, -12, AIR);
            Ladder ladder = (Ladder) Material.LADDER.createBlockData(); ladder.setFacing(BlockFace.SOUTH);
            data(5, P + 10, -12, ladder);
            data(0, P + 11, -7, ((Lightable) Material.SOUL_CAMPFIRE.createBlockData()));
            for (int x : new int[]{-6, 6}) for (int z : new int[]{-12, -2}) { box(x, P + 11, z, x, P + 13, z, ACC); lantern(x, P + 14, z, false, Material.SOUL_LANTERN); }
        }

        // ---------- vault under the keep ----------
        void vault() {
            int x1 = FortressPlan.VAULT_X1, x2 = FortressPlan.VAULT_X2, z1 = FortressPlan.VAULT_Z1, z2 = FortressPlan.VAULT_Z2;
            box(x1 - 1, P - 5, z1 - 1, x2 + 1, P - 1, z2 + 1, BR);
            box(x1 - 1, P - 5, z1 - 1, x2 + 1, P - 5, z2 + 1, F2);
            box(x1, P - 4, z1, x2, P - 1, z2, AIR);
            for (int i = 0; i < 5; i++) {                                                    // re-cut the stair shaft the shell covered
                box(5, P - i + 1, -3 - i, 5, P + 3, -3 - i, AIR);
                data(5, P - i, -3 - i, stairs(Material.POLISHED_BLACKSTONE_BRICK_STAIRS, BlockFace.SOUTH));
            }
            for (int z = -11; z <= -5; z += 2) for (int x : new int[]{-6, 6}) box(x, P - 4, z, x, P - 1, z, ACC);
            for (int z = -11; z <= -6; z++) put(0, P - 4, z, Material.RED_CARPET);
            lantern(-3, P - 1, -11, true, Material.SOUL_LANTERN); lantern(3, P - 1, -11, true, Material.SOUL_LANTERN); lantern(0, P - 1, -7, true, Material.SOUL_LANTERN);
            put(-2, P - 4, -11, Material.RAW_GOLD_BLOCK); put(2, P - 4, -11, Material.RAW_GOLD_BLOCK);
            put(-5, P - 4, -11, Material.BARREL); put(5, P - 4, -11, Material.BARREL); put(5, P - 4, -10, Material.BARREL);
            banner(-3, P - 2, -12 + 0, BlockFace.SOUTH);
            int cx = ax + FortressPlan.CHEST_X, cy = P - 4, cz = az + FortressPlan.CHEST_Z;
            put(FortressPlan.CHEST_X, cy, FortressPlan.CHEST_Z, Material.CHEST);
            data(FortressPlan.CHEST_X, cy, FortressPlan.CHEST_Z, facing(Material.CHEST, BlockFace.SOUTH));
            if (r.isInRegion(cx, cy, cz) && r.getBlockState(cx, cy, cz) instanceof Chest chest) {
                chest.setCustomName("Harkonnen Armoury Vault");
                chest.getPersistentDataContainer().set(StructureCaches.KEY, PersistentDataType.STRING, StructureCaches.VAULT);
                chest.getPersistentDataContainer().set(StructureCaches.SEED, PersistentDataType.LONG, id);
                chest.update(true, false);
            }
        }

        // ---------- courtyard buildings ----------
        void pad() {
            var B = FortressPlan.PAD;
            box(B.x1(), P, B.z1(), B.x2(), P, B.z2(), Material.SMOOTH_BASALT);
            for (int x = B.x1(); x <= B.x2(); x++) for (int z : new int[]{B.z1(), B.z2()}) if ((x - B.x1()) % 2 == 0) put(x, P, z, Material.REDSTONE_LAMP);
            for (int z = B.z1(); z <= B.z2(); z++) for (int x : new int[]{B.x1(), B.x2()}) if ((z - B.z1()) % 2 == 0) put(x, P, z, Material.REDSTONE_LAMP);
            for (int x = B.x1(); x <= B.x2(); x++) for (int z : new int[]{B.z1(), B.z2()}) if ((x - B.x1()) % 2 == 0) lampAt(x, z);
            for (int z = B.z1(); z <= B.z2(); z++) for (int x : new int[]{B.x1(), B.x2()}) if ((z - B.z1()) % 2 == 0) lampAt(x, z);
            int cx = (B.x1() + B.x2()) / 2, cz = (B.z1() + B.z2()) / 2;
            box(cx - 1, P, cz - 1, cx + 1, P, cz + 1, ACC);
            put(cx, P, cz, Material.GILDED_BLACKSTONE);
            box(B.x1(), P + 1, B.z1() - 1, B.x1(), P + 2, B.z1() - 1, Material.POLISHED_BLACKSTONE_WALL);
        }
        void lampAt(int x, int z) { lamp(x, P, z); }
        void cells() {
            var B = FortressPlan.CELLS;
            room(B.x1() + 1, B.z1() + 1, B.x2() - 1, B.z2() - 1, P + 1, P + 4, BR, F2, F1);
            box(B.x1(), P + 1, B.z1(), B.x2(), P + 2, B.z2(), PLINTH);
            box(B.x1() + 1, P + 1, B.z1() + 1, B.x2() - 1, P + 4, B.z2() - 1, AIR);
            box(B.x1(), P + 1, B.z1() + 5, B.x1(), P + 3, B.z1() + 6, AIR);                 // west door onto the courtyard side
            for (int x : new int[]{8, 11}) box(x, P + 1, 3, x, P + 4, 5, BR);                // dividing walls
            for (int x : new int[]{6, 7, 9, 10, 12}) {                                       // chain fronts, one open doorway per cell
                if (x == 6 || x == 9 || x == 12) continue;
                for (int y = P + 1; y <= P + 4; y++) put(x, y, 6, Material.CHAIN);
            }
            for (int x : new int[]{6, 9, 12}) { put(x, P + 1, 3, Material.BARREL); lantern(x, P + 4, 4, true, Material.SOUL_LANTERN); }
            put(12, P + 1, 3, Material.BARREL);
        }
        void depot() {
            var B = FortressPlan.DEPOT;
            for (int x = B.x1() + 1; x <= B.x2() - 1; x += 2) for (int z = B.z1(); z <= B.z2(); z += 2) { put(x, P + 1, z, Material.BARREL); if ((x + z) % 4 == 0) put(x, P + 2, z, Material.BARREL); }
            for (int x = B.x1(); x <= B.x2(); x += 8) box(x, P + 1, B.z2(), x, P + 3, B.z2(), PLINTH);
            lantern(B.x1(), P + 4, B.z2(), false, Material.SOUL_LANTERN);
        }
    }
}
