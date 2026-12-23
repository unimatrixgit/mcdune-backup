package com.example.duneterrain;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Biome;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkPopulateEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

final class SeaSaltDeposits implements Listener {
    private static final NamespacedKey DEPOSIT = new NamespacedKey("dunerealms", "sea_salt_deposits");
    private SeaSaltDeposits() {}

    static void start(Plugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(new SeaSaltDeposits(), plugin);
    }

    @EventHandler public void populate(ChunkPopulateEvent event) {
        World world = event.getWorld();
        if (world.getEnvironment() != World.Environment.NORMAL
            || !(world.getName().equals("caladan") || world.getName().equals("kaitain"))) return;
        var chunk = event.getChunk();
        var container = chunk.getPersistentDataContainer();
        if (container.has(DEPOSIT)) return;
        int[] positions = new int[256];
        int count = 0;
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            Block floor = seabed(chunk.getBlock(x, world.getSeaLevel() - 1, z));
            if (floor == null) continue;
            Material material = floor.getType();
            boolean sandDeposit = material == Material.SAND && TemperateLandscape.noise(
                world.getSeed() ^ 0x53414c54534541L, floor.getX(), floor.getZ(), 12) > .3;
            if (material != Material.GRAVEL && !sandDeposit) continue;
            floor.setType(Material.CALCITE, false);
            positions[count++] = encode(x, floor.getY(), z, world.getMinHeight());
        }
        container.set(DEPOSIT, PersistentDataType.INTEGER_ARRAY, java.util.Arrays.copyOf(positions, count));
    }

    private static Block seabed(Block upper) {
        if (upper.getType() != Material.WATER || !isOcean(upper.getBiome())) return null;
        int depth = 0;
        Block block = upper;
        int lower = Math.max(upper.getWorld().getMinHeight(), upper.getY() - 96);
        while (block.getY() > lower && block.getType() == Material.WATER) {
            depth++;
            block = block.getRelative(0, -1, 0);
        }
        return depth >= 3 && isOcean(block.getBiome()) ? block : null;
    }

    private static boolean isOcean(Biome biome) {
        return biome == Biome.OCEAN || biome == Biome.DEEP_OCEAN
            || biome == Biome.LUKEWARM_OCEAN || biome == Biome.DEEP_LUKEWARM_OCEAN || biome == Biome.WARM_OCEAN;
    }

    static int encode(int x, int y, int z, int bottom) {
        return ((y - bottom) << 8) | (z << 4) | x;
    }
}
