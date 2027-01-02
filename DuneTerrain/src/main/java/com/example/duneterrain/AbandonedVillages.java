package com.example.duneterrain;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.block.data.*;
import org.bukkit.block.data.type.*;
import org.bukkit.generator.*;
import org.bukkit.persistence.PersistentDataType;

/**
 * Abandoned Fremen settlement that always stands next to a Harkonnen outpost (see {@link StructureGrid}): a dry
 * cistern, a broken windtrap, six sand-drifted adobe houses in sandstone, terracotta and faded Fremen blue, and
 * dry qanat channels. No villagers and no farmland. Caches are rolled on first open by {@link StructureCaches}.
 */
final class AbandonedVillages extends BlockPopulator {
    private final DuneTerrain plugin;
    private final ArrakisTrailRuins trailRuins;
    AbandonedVillages(DuneTerrain plugin) {
        this.plugin = plugin;
        trailRuins = plugin.getConfig().getBoolean("abandoned-villages.trail-ruins-enabled", true)
            ? new ArrakisTrailRuins() : null;
        if (trailRuins != null && !trailRuins.available()) {
            plugin.getLogger().warning("Arrakis Trail Ruins templates or archaeology tables could not be loaded.");
        }
    }

    @Override public void populate(WorldInfo world, Random random, int cx, int cz, LimitedRegion region) {
        var c = plugin.getConfig();
        if (!world.getName().equalsIgnoreCase("arrakis") || !c.getBoolean("harkonnen-fortress.enabled", true) || !c.getBoolean("abandoned-villages.enabled", true)) return;
        var anchor = StructureGrid.village(world.getSeed(), HarkonnenFortress.spacing(c), HarkonnenFortress.separation(c), HarkonnenFortress.frequency(c), cx, cz);
        if (anchor == null) return;
        new Site(region, anchor, world.getMinHeight(), world.getMaxHeight()).run();
    }

    private static final Material SAND = Material.SAND, WALLM = Material.SANDSTONE, TRIM = Material.CUT_SANDSTONE, DRY = Material.BROWN_TERRACOTTA;

    private final class Site {
        final LimitedRegion r; final int ax, az, minY, maxY; final long id; final Random rng; int P;
        Site(LimitedRegion r, SietchLayout.Anchor a, int minY, int maxY) { this.r = r; this.ax = a.x(); this.az = a.z(); this.id = a.id(); this.minY = minY; this.maxY = maxY; this.rng = new Random(a.id()); }

        void put(int dx, int y, int dz, Material m) { int x = ax + dx, z = az + dz; if (r.isInRegion(x, y, z)) r.setType(x, y, z, m); }
        void data(int dx, int y, int dz, BlockData d) { int x = ax + dx, z = az + dz; if (r.isInRegion(x, y, z)) r.setBlockData(x, y, z, d); }
        int hy(int dx, int dz) { return r.getHighestBlockYAt(ax + dx, az + dz); }
        void box(int x1, int y1, int z1, int x2, int y2, int z2, Material m) {
            for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) put(x, y, z, m);
        }
        BlockData facing(Material m, BlockFace f) { BlockData d = m.createBlockData(); if (d instanceof Directional dir) dir.setFacing(f); return d; }
        BlockFace face(int[] v) { return v[0] > 0 ? BlockFace.EAST : v[0] < 0 ? BlockFace.WEST : v[1] > 0 ? BlockFace.SOUTH : BlockFace.NORTH; }

        void run() {
            P = hy(0, 0);
            Material top = r.getType(ax, P, az);
            if (top == Material.WATER || top == Material.LAVA || top == Material.ICE || top == Material.PACKED_ICE) return;
            if (P - 6 <= minY || P + 16 >= maxY) return;
            plaza(); channels(); windtrap();
            for (int i = 0; i < RuinsPlan.HOUSES.size(); i++) house(i, RuinsPlan.HOUSES.get(i));
            banners(); debris();
            if (trailRuins != null) trailRuins.place(r, ax, P, az, minY, id);
        }

        // ---------- plaza and dry cistern ----------
        void plaza() {
            for (int dx = -RuinsPlan.PLAZA_RADIUS; dx <= RuinsPlan.PLAZA_RADIUS; dx++) for (int dz = -RuinsPlan.PLAZA_RADIUS; dz <= RuinsPlan.PLAZA_RADIUS; dz++) {
                if (dx * dx + dz * dz > RuinsPlan.PLAZA_RADIUS * RuinsPlan.PLAZA_RADIUS) continue;
                int g = hy(dx, dz);
                for (int y = P + 1; y <= g + 1; y++) put(dx, y, dz, Material.AIR);
                for (int y = g; y < P; y++) put(dx, y, dz, SAND);
                boolean paved = SietchLayout.mix(id ^ dx * 31L ^ dz * 17L) % 5 < 3;
                put(dx, P, dz, paved ? TRIM : SAND);
                int depth = RuinsPlan.basinDepth(dx, dz);
                if (depth > 0) {
                    box(dx, P - depth, dz, dx, P, dz, Material.AIR);
                    put(dx, P - depth - 1, dz, depth == 3 ? Material.RED_TERRACOTTA : DRY);
                    if (RuinsPlan.drift(id, dx, dz) > 0) put(dx, P - depth, dz, SAND);
                }
            }
            for (int s : new int[]{-1, 1}) { put(s * 6, P + 1, 0, Material.SANDSTONE_WALL); put(0, P + 1, s * 6, Material.SANDSTONE_WALL); }
        }
        void channels() {
            for (int[] ch : RuinsPlan.CHANNELS) for (int i = 0; i < ch[4]; i++) {
                int x = ch[0] + ch[2] * i, z = ch[1] + ch[3] * i;
                put(x, P - 1, z, Material.SMOOTH_SANDSTONE); put(x, P, z, Material.AIR);
                if (rng.nextInt(10) < 4) put(x, P, z, SAND);
                for (int s : new int[]{-1, 1}) put(x + ch[3] * s, P, z + ch[2] * s, Material.SMOOTH_SANDSTONE_SLAB);
            }
        }

        // ---------- broken windtrap ----------
        void windtrap() {
            int tx = RuinsPlan.WINDTRAP_X, tz = RuinsPlan.WINDTRAP_Z, height = 7 + rng.nextInt(5);
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                int g = hy(tx + dx, tz + dz);
                for (int y = g; y < P; y++) put(tx + dx, y, tz + dz, SAND);
                put(tx + dx, P, tz + dz, TRIM);
                for (int y = P + 1; y <= P + height; y++) {
                    boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                    boolean vent = edge && y >= P + 3 && (y - P) % 2 == 1 && (Math.abs(dx) + Math.abs(dz)) % 2 == 1;
                    double broken = y > P + 4 ? (y - P - 4) * 0.13 : 0.04;
                    put(tx + dx, y, tz + dz, !edge || vent || rng.nextDouble() < broken ? Material.AIR : y == P + height && (dx + dz) % 2 == 0 ? TRIM : WALLM);
                }
            }
            box(tx - 2, P + 1, tz, tx - 2, P + 2, tz, Material.AIR);                       // doorway toward the plaza
            put(tx, P + 1, tz, Material.CHEST);
            data(tx, P + 1, tz, facing(Material.CHEST, BlockFace.WEST));
            cache(tx, P + 1, tz);
            put(tx - 1, P + 1, tz, SAND);
        }

        // ---------- houses ----------
        void house(int index, RuinsPlan.House h) {
            boolean collapsed = RuinsPlan.collapsed(id, index);
            int base = Math.max(P - 4, Math.min(P + 4, hy(h.cx(), h.cz())));
            for (int x = h.x1(); x <= h.x2(); x++) for (int z = h.z1(); z <= h.z2(); z++) {
                for (int y = hy(x, z); y < base; y++) put(x, y, z, WALLM);
                for (int y = base + 1; y <= base + 8; y++) put(x, y, z, Material.AIR);
                put(x, base, z, TRIM);
            }
            int[] door = h.door();
            for (int x = h.x1(); x <= h.x2(); x++) for (int z = h.z1(); z <= h.z2(); z++) {
                boolean wall = x == h.x1() || x == h.x2() || z == h.z1() || z == h.z2();
                boolean corner = (x == h.x1() || x == h.x2()) && (z == h.z1() || z == h.z2());
                if (wall) {
                    for (int y = 1; y <= 4; y++) {
                        if (rng.nextDouble() < RuinsPlan.erosion(y, collapsed)) continue;
                        put(x, base + y, z, y == 4 || corner ? TRIM : (y == 1 ? Material.TERRACOTTA : WALLM));
                    }
                } else if (!collapsed && rng.nextInt(10) < 6) put(x, base + 5, z, Material.SMOOTH_SANDSTONE_SLAB);
                if (!wall && !collapsed && rng.nextInt(10) < 3) put(x, base + 5, z, TRIM);
                if (!wall) { int d = RuinsPlan.drift(id, x, z); for (int y = 1; y <= d; y++) put(x, base + y, z, SAND); }
            }
            int dx = h.cx() + door[0] * 3, dz = h.cz() + door[1] * 3;
            box(dx, base + 1, dz, dx, base + 2, dz, Material.AIR);
            put(dx, base + 3, dz, Material.LIGHT_BLUE_TERRACOTTA);
            for (int s : new int[]{-1, 1}) put(dx + door[1] * s, base + 2, dz + door[0] * s, Material.LIGHT_BLUE_TERRACOTTA);
            furnish(index, h, base, collapsed);
        }
        void furnish(int index, RuinsPlan.House h, int base, boolean collapsed) {
            int ix = h.x1() + 1, iz = h.z1() + 1, fx = h.x2() - 1, fz = h.z2() - 1;
            if (RuinsPlan.drift(id, ix, iz) < 2) put(ix, base + 1, iz, Material.BARREL);
            put(fx, base + 1, iz, Material.COMPOSTER);
            if (index % 2 == 0) { for (int x = ix + 1; x <= fx - 1; x++) put(x, base + 1, fz, Material.LIGHT_BLUE_CARPET); }
            put(ix, base + 1, fz, Material.DEAD_BUSH);
            if (rng.nextInt(3) == 0) put(fx - 1, base + 2, iz, Material.COBWEB);
            if (!collapsed && index == 3) {
                put(fx, base + 1, fz, Material.CHEST);
                data(fx, base + 1, fz, facing(Material.CHEST, face(new int[]{-h.door()[0], -h.door()[1]})));
                cache(fx, base + 1, fz);
            }
        }
        void cache(int dx, int y, int dz) {
            int x = ax + dx, z = az + dz;
            if (r.isInRegion(x, y, z) && r.getBlockState(x, y, z) instanceof Chest chest) {
                chest.setCustomName("Abandoned Fremen Cache");
                chest.getPersistentDataContainer().set(StructureCaches.KEY, PersistentDataType.STRING, StructureCaches.RUIN);
                chest.getPersistentDataContainer().set(StructureCaches.SEED, PersistentDataType.LONG, id ^ dx * 31L ^ dz);
                chest.update(true, false);
            }
        }

        void banners() {
            for (int[] p : new int[][]{{4, 4}, {-4, 4}, {-4, -4}, {4, -4}}) {
                if (rng.nextInt(3) == 0) continue;
                put(p[0], P + 1, p[1], Material.SANDSTONE_WALL);
                Rotatable b = (Rotatable) Material.LIGHT_BLUE_BANNER.createBlockData(); b.setRotation(new BlockFace[]{BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST, BlockFace.SOUTH_EAST}[rng.nextInt(4)]);
                data(p[0], P + 2, p[1], b);
            }
        }
        void debris() {
            for (int i = 0; i < 40; i++) {
                int x = rng.nextInt(41) - 20, z = rng.nextInt(41) - 20;
                if (RuinsPlan.HOUSES.stream().anyMatch(h -> h.contains(x, z))) continue;
                int g = hy(x, z);
                int kind = rng.nextInt(4);
                if (kind == 0) put(x, g + 1, z, Material.DEAD_BUSH);
                else if (kind == 1) put(x, g + 1, z, Material.SANDSTONE_SLAB);
                else if (kind == 2) { put(x, g + 1, z, Material.SANDSTONE_WALL); put(x, g + 2, z, Material.SANDSTONE_WALL); }
            }
        }
    }
}
