package com.dunerealms.jarvis;

import java.util.Arrays;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

final class SeaSaltHarvest implements Listener {
    private static final NamespacedKey DEPOSIT = new NamespacedKey("dunerealms", "sea_salt_deposits");
    private final Plugin plugin;
    private final RegionalCooking cooking;

    private SeaSaltHarvest(Plugin plugin, RegionalCooking cooking) {
        this.plugin = plugin;
        this.cooking = cooking;
    }

    static void start(Plugin plugin, RegionalCooking cooking, String server) {
        if (server.equals("caladan") || server.equals("kaitain"))
            Bukkit.getPluginManager().registerEvents(new SeaSaltHarvest(plugin, cooking), plugin);
    }

    private static boolean knownWorld(World world) {
        return world.getEnvironment() == World.Environment.NORMAL
            && (world.getName().equals("caladan") || world.getName().equals("kaitain"));
    }

    private static int position(Block block) {
        return ((block.getY() - block.getWorld().getMinHeight()) << 8)
            | ((block.getZ() & 15) << 4) | (block.getX() & 15);
    }

    private static int[] markedPositions(Block block) {
        if (!knownWorld(block.getWorld()) || !block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)) return null;
        return block.getChunk().getPersistentDataContainer().get(DEPOSIT, PersistentDataType.INTEGER_ARRAY);
    }

    private static boolean marked(Block block) {
        int[] positions = markedPositions(block);
        if (positions == null) return false;
        int encoded = position(block);
        for (int row : positions) if (row == encoded) return true;
        return false;
    }

    private static void unmark(Block block) {
        int[] positions = markedPositions(block);
        if (positions == null) return;
        int encoded = position(block);
        int[] keep = Arrays.stream(positions).filter(row -> row != encoded).toArray();
        if (keep.length != positions.length)
            block.getChunk().getPersistentDataContainer().set(DEPOSIT, PersistentDataType.INTEGER_ARRAY, keep);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void harvest(BlockDropItemEvent event) {
        Block block = event.getBlock();
        if (event.getBlockState().getType() != Material.CALCITE || !marked(block)) return;
        for (var drop : event.getItems()) {
            if (drop.getItemStack().getType() != Material.CALCITE) continue;
            ItemStack salt = cooking.item("sea_salt", block.getWorld().getName());
            salt.setAmount(9);
            drop.setItemStack(salt);
            break;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void broken(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (event.getBlock().getType() == Material.CALCITE && marked(block))
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!event.isCancelled() && block.getType() != Material.CALCITE) unmark(block);
            });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void placed(BlockPlaceEvent event) {
        if (marked(event.getBlockPlaced())) unmark(event.getBlockPlaced());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void piston(BlockPistonExtendEvent event) {
        if (event.getBlocks().stream().anyMatch(SeaSaltHarvest::marked)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void piston(BlockPistonRetractEvent event) {
        if (event.getBlocks().stream().anyMatch(SeaSaltHarvest::marked)) event.setCancelled(true);
    }
}
