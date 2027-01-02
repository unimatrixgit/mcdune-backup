package com.example.duneterrain;

import java.util.List;
import java.util.Random;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.bukkit.plugin.Plugin;

final class SalusaTerrain extends ChunkGenerator implements Listener {
    static final String WORLD = "salusa_secundus";
    private static final Provider BIOMES = new Provider();
    private static final String KAITAIN_ORES = "planets.kaitain.";
    private static final String LIMITS_PACK = "file/dunerealms-salusa-ore-limits.zip";
    private final DuneTerrain plugin;
    private final boolean nativeDecorations;

    SalusaTerrain(DuneTerrain plugin) {
        this.plugin = plugin;
        var pack = Bukkit.getDatapackManager().getPack(LIMITS_PACK);
        nativeDecorations = pack != null && pack.isEnabled();
    }

    static boolean requested(String worldName, String id) {
        return WORLD.equals(worldName) && (id == null || id.isBlank() || WORLD.equals(id));
    }

    static void start(Plugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(new SalusaTerrain((DuneTerrain)plugin), plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void noVillagers(CreatureSpawnEvent event) {
        if (event.getEntity() instanceof AbstractVillager && event.getLocation().getWorld().getEnvironment() == World.Environment.NORMAL
            && WORLD.equals(event.getLocation().getWorld().getName())) event.setCancelled(true);
    }

    @Override public BiomeProvider getDefaultBiomeProvider(WorldInfo world) {
        return BIOMES;
    }

    static BiomeProvider provider() {
        return BIOMES;
    }

    @Override public void generateNoise(WorldInfo world, Random random, int chunkX, int chunkZ, ChunkData chunk) {
        int bottom = chunk.getMinHeight();
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            int worldX = (chunkX << 4) + x, worldZ = (chunkZ << 4) + z;
            long seed = world.getSeed();
            int height = Math.min(chunk.getMaxHeight() - 2, Math.max(bottom + 8, height(seed, worldX, worldZ)));
            Biome biome = biome(seed, worldX, worldZ);
            Material surface = switch (biome.getKey().getKey()) {
                case "desert" -> Material.SAND;
                case "badlands", "eroded_badlands" -> Material.RED_SAND;
                case "snowy_slopes" -> Material.SNOW_BLOCK;
                case "windswept_gravelly_hills" -> Material.GRAVEL;
                default -> Material.STONE;
            };
            if (height < 58) surface = Material.MUD;
            if (height > 98 && field(seed ^ 3811, worldX, worldZ, 95) > .06)
                surface = height > 134 ? Material.BLACKSTONE : Material.BASALT;
            Material below = surface == Material.SAND ? Material.SANDSTONE
                : surface == Material.RED_SAND ? Material.RED_SANDSTONE : Material.STONE;
            chunk.setRegion(x, bottom, z, x + 1, bottom + 1, z + 1, Material.BEDROCK);
            chunk.setRegion(x, bottom + 1, z, x + 1, Math.min(height - 3, 0), z + 1, Material.DEEPSLATE);
            if (height > 3) chunk.setRegion(x, 0, z, x + 1, height - 3, z + 1, Material.STONE);
            chunk.setRegion(x, height - 3, z, x + 1, height, z + 1, below);
            chunk.setBlock(x, height, z, surface);
        }
        OreHeights.place(plugin.getConfig().getConfigurationSection(KAITAIN_ORES + "ores"), chunk, random,
            KAITAIN_ORES, "kaitain", world.getMinHeight(), world.getMaxHeight() - 1);
    }

    @Override public java.util.List<org.bukkit.generator.BlockPopulator> getDefaultPopulators(World world) {
        var allowed = java.util.EnumSet.noneOf(Material.class);
        var ores = plugin.getConfig().getConfigurationSection(KAITAIN_ORES + "ores");
        if (ores != null) for (String key : ores.getKeys(false)) {
            Material type = Material.matchMaterial(key);
            if (type != null && key.endsWith("_ORE") && ores.getInt(key, 0) > 0) {
                allowed.add(type);
                Material deep = Material.matchMaterial("DEEPSLATE_" + key);
                if (deep != null) allowed.add(deep);
            }
        }
        return java.util.List.of(new DryTerrain(allowed));
    }

    /** Final native population pass: no generated lakes, springs, aquifers or waterlogged blocks. */
    private static final class DryTerrain extends org.bukkit.generator.BlockPopulator {
        private final java.util.Set<Material> allowedOres;
        DryTerrain(java.util.Set<Material> allowedOres) { this.allowedOres = java.util.Set.copyOf(allowedOres); }
        @Override public void populate(WorldInfo world, Random random, int chunkX, int chunkZ,
                                       org.bukkit.generator.LimitedRegion region) {
            for (int x = chunkX << 4; x < (chunkX << 4) + 16; x++)
                for (int z = chunkZ << 4; z < (chunkZ << 4) + 16; z++)
                    for (int y = world.getMinHeight(); y < world.getMaxHeight(); y++) {
                        Material type = region.getType(x, y, z);
                        if ((type.name().endsWith("_ORE") || type == Material.ANCIENT_DEBRIS) && !allowedOres.contains(type))
                            region.setType(x, y, z, y < 0 ? Material.DEEPSLATE : Material.STONE);
                        else if (type == Material.WATER || type == Material.BUBBLE_COLUMN)
                            region.setType(x, y, z, Material.AIR);
                        else if (type == Material.ICE || type == Material.FROSTED_ICE)
                            region.setType(x, y, z, Material.STONE);
                        else if (region.getBlockData(x, y, z) instanceof org.bukkit.block.data.Waterlogged wet && wet.isWaterlogged()) {
                            wet.setWaterlogged(false); region.setBlockData(x, y, z, wet);
                        }
                    }
        }
    }

    @Override public boolean shouldGenerateCaves(WorldInfo world, Random random, int x, int z) { return true; }
    // Disable the whole decoration pass if the pack has not filtered its parallel ore features.
    @Override public boolean shouldGenerateDecorations(WorldInfo world, Random random, int x, int z) { return nativeDecorations; }
    @Override public boolean shouldGenerateMobs(WorldInfo world, Random random, int x, int z) { return true; }
    @Override public boolean shouldGenerateStructures(WorldInfo world, Random random, int x, int z) { return false; }

    private static double field(long seed, int x, int z, int span) {
        return TemperateLandscape.noise(seed, x, z, span);
    }

    static int height(long seed, int x, int z) {
        double massif = Math.max(0, field(seed ^ 0x5341524441554bL, x, z, 460));
        double ridge = 1 - Math.abs(field(seed ^ 0x48831L, x, z, 120));
        double basin = field(seed ^ 0x712eL, x, z, 520);
        double erosion = field(seed ^ 0x1eb6L, x, z, 37);
        double fault = Math.abs(field(seed ^ 30477, x, z, 330));
        double ravine = Math.max(0, 1 - fault / .16);
        double fade = Math.clamp((Math.hypot(x, z) - 192) / 256, 0, 1);
        return (int)Math.round(76 - 24 * fade * ravine * ravine + 28 * basin + 105 * massif * massif + 18 * massif * ridge + 7 * erosion);
    }

    static Biome biome(long seed, int x, int z) {
        int elevation = height(seed, x, z);
        double dry = field(seed ^ 0x524f434bL, x, z, 240);
        if (elevation >= 143) return Biome.JAGGED_PEAKS;
        if (elevation >= 127) return dry < 0 ? Biome.SNOWY_SLOPES : Biome.STONY_PEAKS;
        if (elevation >= 104) return Biome.WINDSWEPT_GRAVELLY_HILLS;
        if (dry > .4) return Biome.ERODED_BADLANDS;
        if (dry > -.05) return Biome.BADLANDS;
        return Biome.DESERT;
    }

    private static final class Provider extends BiomeProvider {
        @Override public Biome getBiome(WorldInfo world, int x, int y, int z) {
            if (y < -16 && field(world.getSeed() ^ 0x5353414cL, x, z, 280) > .36) return Biome.DEEP_DARK;
            if (y < 22 && field(world.getSeed() ^ 0x6563L, x, z, 160) < -.27) return Biome.DRIPSTONE_CAVES;
            return biome(world.getSeed(), x, z);
        }

        @Override public List<Biome> getBiomes(WorldInfo world) {
            return List.of(Biome.JAGGED_PEAKS, Biome.SNOWY_SLOPES, Biome.STONY_PEAKS, Biome.WINDSWEPT_GRAVELLY_HILLS,
                Biome.ERODED_BADLANDS, Biome.BADLANDS, Biome.DESERT, Biome.DEEP_DARK, Biome.DRIPSTONE_CAVES);
        }
    }
}
