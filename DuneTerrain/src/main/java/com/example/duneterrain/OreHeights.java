package com.example.duneterrain;

import java.util.Map;
import java.util.Random;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.generator.ChunkGenerator.ChunkData;

/** Ordinary 26.2 placed-feature height densities, with the planet's own vein counts. */
final class OreHeights {
    private static final int BELOW_BOTTOM = -64;
    private static final int TOP = 319;
    private static final int MAX_ANCHOR = 480;

    private record Band(int min, int max, double weight, boolean triangle) {
        double density(int y) {
            if (y < min || y > max) return 0;
            if (!triangle) return weight / (max - min + 1);
            int lowSide = (max - min) / 2;
            int highSide = max - min - lowSide;
            int outcomes = 1 + Math.min(Math.min(y - min, max - y), lowSide);
            return weight * outcomes / ((lowSide + 1) * (highSide + 1));
        }
    }

    private static Band uniform(int min, int max, double weight) { return new Band(min, max, weight, false); }
    private static Band triangle(int min, int max, double weight) { return new Band(min, max, weight, true); }

    private static double[] curve(Band... bands) {
        double[] cumulative = new double[MAX_ANCHOR - BELOW_BOTTOM + 2];
        for (int y = BELOW_BOTTOM; y <= MAX_ANCHOR; y++) {
            int index = y - BELOW_BOTTOM;
            double density = 0;
            for (Band band : bands) density += band.density(y);
            cumulative[index + 1] = cumulative[index] + density;
        }
        return cumulative;
    }

    // Data in Minecraft 26.2 data/minecraft/worldgen/placed_feature/ore_*.json.
    // The base biome weights exclude badlands bonus gold and larger dripstone copper veins.
    private static final Map<Material, double[]> HEIGHTS = Map.of(
        Material.COAL_ORE, curve(triangle(0, 192, 20), uniform(136, TOP, 30)),
        Material.COPPER_ORE, curve(triangle(-16, 112, 16)),
        Material.IRON_ORE, curve(triangle(-24, 56, 10), uniform(-64, 72, 10), triangle(80, 384, 90)),
        Material.GOLD_ORE, curve(triangle(-64, 32, 4), uniform(-64, -48, .5)),
        Material.LAPIS_ORE, curve(triangle(-32, 32, 2), uniform(-64, 64, 4)),
        Material.REDSTONE_ORE, curve(uniform(-64, 15, 4), triangle(-96, -32, 8)),
        Material.DIAMOND_ORE, curve(triangle(-144, 16, 11 + 1.0 / 9), uniform(-64, -4, 2)),
        Material.EMERALD_ORE, curve(triangle(-16, 480, 100)),
        Material.ANCIENT_DEBRIS, curve(triangle(8, 24, 1), uniform(8, 119, 1)),
        // Tin ore: the diamond depth curve, deepslate only. Reserve only the X axis.
        Material.INFESTED_DEEPSLATE, curve(triangle(-144, 16, 11 + 1.0 / 9), uniform(-64, -4, 2))
    );

    private static final Map<Material, Material> DEEPSLATE = Map.of(
        Material.COAL_ORE, Material.DEEPSLATE_COAL_ORE,
        Material.COPPER_ORE, Material.DEEPSLATE_COPPER_ORE,
        Material.IRON_ORE, Material.DEEPSLATE_IRON_ORE,
        Material.GOLD_ORE, Material.DEEPSLATE_GOLD_ORE,
        Material.LAPIS_ORE, Material.DEEPSLATE_LAPIS_ORE,
        Material.REDSTONE_ORE, Material.DEEPSLATE_REDSTONE_ORE,
        Material.DIAMOND_ORE, Material.DEEPSLATE_DIAMOND_ORE,
        Material.EMERALD_ORE, Material.DEEPSLATE_EMERALD_ORE
    );

    private OreHeights() {}

    static int choose(Material ore, int minY, int maxY, double quantile) {
        if (minY > maxY) return Integer.MIN_VALUE;
        double[] curve = HEIGHTS.get(ore);
        if (curve == null) return minY + (int)(quantile * (maxY - minY + 1));
        int low = Math.max(minY, BELOW_BOTTOM) - BELOW_BOTTOM;
        int high = Math.min(maxY, MAX_ANCHOR) - BELOW_BOTTOM;
        if (low > high || curve[low] == curve[high + 1]) return Integer.MIN_VALUE;
        double threshold = curve[low] + quantile * (curve[high + 1] - curve[low]);
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (curve[mid + 1] <= threshold) low = mid + 1;
            else high = mid;
        }
        return low + BELOW_BOTTOM;
    }

    /** Tin generation uses a dedicated horizontal state. */
    static boolean tin(Material ore) { return ore == Material.INFESTED_DEEPSLATE; }

    static Material variant(Material ore, Material host) {
        if (tin(ore)) return ore;
        return host == Material.DEEPSLATE || host == Material.TUFF ? DEEPSLATE.getOrDefault(ore, ore) : ore;
    }

    static void place(ConfigurationSection ores, ChunkData data, Random random, String path,
                      String planet, int minWorldY, int maxWorldY) {
        if (ores == null) return;
        ConfigurationSection config = ores.getRoot();
        int legacyMin = Math.max(minWorldY + 1, ores.getInt("min-y", -48));
        int legacyMax = Math.min(maxWorldY - 4, ores.getInt("max-y", 48));
        if (legacyMax < legacyMin) return;
        int defaultSize = Math.clamp(ores.getInt("vein-size", 5), 1, 16);
        int[] ceilingByColumn = new int[256];
        java.util.Arrays.fill(ceilingByColumn, Integer.MIN_VALUE);
        var keys = new java.util.LinkedHashSet<>(ores.getKeys(false));
        // Preserve the order and weights of pre-split server configs.
        if (keys.contains("TIN_ORE")) keys.remove("GILDED_BLACKSTONE");
        // Existing servers can have an ores section predating this bundled default.
        if ("caladan".equals(planet)) {
            keys.add("DEEPSLATE_GOLD_ORE");
            keys.add("DEEPSLATE_IRON_ORE");
            keys.add("REDSTONE_ORE");
        }
        for (String key : keys) {
            Material ore = key.equals("TIN_ORE") || key.equals("GILDED_BLACKSTONE")
                ? Material.INFESTED_DEEPSLATE : Material.matchMaterial(key);
            boolean debris = ore == Material.ANCIENT_DEBRIS;
            boolean tin = tin(ore);
            if (ore == null || (!key.endsWith("_ORE") && !tin && !(debris && planet.equals("giedi_prime")))) continue;
            if (planet.equals("arrakis") && ore != Material.COAL_ORE && ore != Material.EMERALD_ORE && ore != Material.IRON_ORE && !tin) continue;
            boolean deepGold = "caladan".equals(planet) && ore == Material.DEEPSLATE_GOLD_ORE;
            boolean deepIron = "caladan".equals(planet) && ore == Material.DEEPSLATE_IRON_ORE;
            boolean redstone = "caladan".equals(planet) && ore == Material.REDSTONE_ORE;
            int fallback = tin ? 8 : deepGold ? 2 : (deepIron || redstone) ? 12 : 0;
            int attempts = Math.clamp(ores.getInt(key, fallback), 0, 64);
            int size = debris ? Math.clamp(config.getInt(path + "ancient-debris.vein-size", 5), 1, 16) : defaultSize;
            int oldMin = debris ? Math.max(minWorldY + 1, config.getInt(path + "ancient-debris.min-y", -59)) : legacyMin;
            int oldMax = debris ? Math.min(maxWorldY - 4, config.getInt(path + "ancient-debris.max-y", 16)) : legacyMax;
            if (deepGold) {
                oldMin = Math.max(oldMin, -47);
                oldMax = Math.min(oldMax, -1);
            }
            if (oldMax < oldMin) continue;
            int lower = HEIGHTS.containsKey(ore) ? minWorldY + 1 : oldMin;
            int upper = HEIGHTS.containsKey(ore) ? maxWorldY - 4 : oldMax;
            // Sample the full Ordos redstone curve and retain only the deep band.
            // Compressing all twelve attempts into eleven levels would inflate density.
            int extra = deepGold && attempts > 0 ? 12 : 0;
            for (int attempt = 0; attempt < attempts + extra; attempt++) {
                boolean deepBand = deepIron || attempt >= attempts;
                int x = random.nextInt(16), z = random.nextInt(16);
                int priorDraw = random.nextInt(oldMax - oldMin + 1);
                int column = x * 16 + z;
                if (ceilingByColumn[column] == Integer.MIN_VALUE) {
                    int ceiling = maxWorldY - 4;
                    while (ceiling > minWorldY && !host(data.getType(x, ceiling, z))) ceiling--;
                    ceilingByColumn[column] = ceiling;
                }
                double quantile = quantile(priorDraw, column, attempt);
                int height = deepBand
                    ? choose(Material.REDSTONE_ORE, minWorldY + 1, Math.min(maxWorldY - 4, ceilingByColumn[column]), quantile)
                    : choose(deepGold ? Material.GOLD_ORE : ore, lower, Math.min(upper, ceilingByColumn[column]), quantile);
                for (int n = 0; n < size; n++) {
                    int vx = Math.clamp(x + random.nextInt(3) - 1, 0, 15);
                    int vz = Math.clamp(z + random.nextInt(3) - 1, 0, 15);
                    int dy = random.nextInt(3) - 1;
                    if (height == Integer.MIN_VALUE) continue;
                    int vy = deepBand ? height + dy : Math.clamp(height + dy, lower, upper);
                    if (deepBand && (vy < -58 || vy > -48 || vy <= minWorldY || vy >= maxWorldY)) continue;
                    Material existing = data.getType(vx, vy, vz);
                    if (tin && existing == Material.DEEPSLATE) data.setBlock(vx, vy, vz, TinMigration.ore());
                    else if (!tin && host(existing)) data.setBlock(vx, vy, vz, variant(ore, existing));
                }
            }
        }
        if ("arrakis".equals(planet)) pockets(data, new Random(random.nextLong()), minWorldY, maxWorldY);
    }

    private static void pockets(ChunkData data, Random rng, int min, int max) {
        for (Material rock : new Material[]{Material.DIORITE, Material.GRANITE, Material.ANDESITE, Material.TUFF}) {
            boolean deep = rock == Material.TUFF;
            int lo = Math.max(min + 3, deep ? -58 : 3);
            int hi = Math.min(max - 3, deep ? -3 : 55);
            if (lo > hi) continue;
            for (int i = 0; i < 3; i++) {
                int r = 2 + rng.nextInt(3);
                int x = r + rng.nextInt(16 - 2*r), z = r + rng.nextInt(16 - 2*r);
                int y = lo + rng.nextInt(hi - lo + 1);
                for (int dx = -r; dx <= r; dx++)
                    for (int dz = -r; dz <= r; dz++)
                        for (int dy = -2; dy <= 2; dy++)
                            if (dx*dx + dz*dz + 4*dy*dy <= r*r &&
                                data.getType(x+dx,y+dy,z+dz) == Material.STONE)
                                data.setBlock(x+dx,y+dy,z+dz,rock);
            }
        }
    }

    private static boolean host(Material material) {
        return material == Material.STONE || material == Material.DEEPSLATE || material == Material.TUFF;
    }

    // Keep the generator's original random draws and derive the height entropy from their values.
    private static double quantile(int draw, int column, int attempt) {
        long mixed = (draw * 256L + column + 1) * 0x9e3779b97f4a7c15L + attempt;
        mixed = (mixed ^ (mixed >>> 30)) * 0xbf58476d1ce4e5b9L;
        mixed = (mixed ^ (mixed >>> 27)) * 0x94d049bb133111ebL;
        return ((mixed ^ (mixed >>> 31)) >>> 11) * 0x1.0p-53;
    }
}
