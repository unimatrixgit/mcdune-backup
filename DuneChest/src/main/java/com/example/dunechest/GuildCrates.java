package com.example.dunechest;

import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.HopperInventorySearchEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Sealed freight. Only the barrel owns the contents; displays carry the model alone. */
final class GuildCrates implements Listener {
    private static final NamespacedKey BOX = new NamespacedKey("dunetekkit", "guild_crate");
    private final JavaPlugin plugin;
    private final MachineFaces faces = new MachineFaces();

    private GuildCrates(JavaPlugin plugin) { this.plugin = plugin; }

    static void start(JavaPlugin plugin) {
        var crates = new GuildCrates(plugin);
        plugin.getServer().getPluginManager().registerEvents(crates, plugin);
        for (var world : plugin.getServer().getWorlds())
            for (var chunk : world.getLoadedChunks()) crates.restore(chunk);
    }

    private static boolean marked(BlockState state) {
        return state instanceof Barrel barrel && barrel.getPersistentDataContainer().has(BOX);
    }

    static boolean isCrate(Block block) {
        return block != null && block.getType() == Material.BARREL && marked(block.getState(false));
    }

    private static ItemStack read(BlockState state) {
        if (!(state instanceof Barrel barrel)) return null;
        try {
            var bytes = barrel.getPersistentDataContainer().get(BOX, PersistentDataType.BYTE_ARRAY);
            if (bytes == null) return null;
            var item = ItemStack.deserializeBytes(bytes);
            return item.getAmount() == 1 && GuildFreight.isBox(item) && GuildFreight.unpack(item) != null ? item : null;
        } catch (RuntimeException invalid) {
            return null; // Leave the original data intact for recovery.
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void place(BlockPlaceEvent event) {
        var item = event.getItemInHand();
        if (item.getType() != Material.BARREL || !GuildFreight.isBox(item)) return;
        var block = event.getBlockPlaced();
        if (!event.canBuild() || !(block.getState(false) instanceof Barrel barrel)
                || !barrel.getInventory().isEmpty() || GuildFreight.unpack(item.asOne()) == null) {
            event.setCancelled(true);
            return;
        }
        barrel.getPersistentDataContainer().set(BOX, PersistentDataType.BYTE_ARRAY, item.asOne().serializeAsBytes());
        if (!barrel.update(false, false)) {
            event.setCancelled(true);
            return;
        }
        // A later protection listener may still reject this placement.
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4) && isCrate(block))
                show(block.getState(false));
        });
    }

    private void show(BlockState state) {
        var box = read(state);
        if (box == null || !box.getItemMeta().hasItemModel()) return;
        faces.show(state.getBlock(), BlockFace.NORTH, box.getItemMeta().getItemModel());
    }

    private void restore(Chunk chunk) {
        for (var state : chunk.getTileEntities(b -> b.getType() == Material.BARREL, false))
            if (marked(state)) show(state);
    }

    @EventHandler public void load(ChunkLoadEvent event) { restore(event.getChunk()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void unload(ChunkUnloadEvent event) { faces.remove(event.getChunk()); }
    @EventHandler public void disable(PluginDisableEvent event) {
        if (event.getPlugin() == plugin) faces.clear();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void guard(BlockBreakEvent event) {
        if (isCrate(event.getBlock()) && read(event.getBlock().getState(false)) == null) {
            event.setCancelled(true);
            event.getPlayer().sendMessage("This sealed crate needs recovery. Please contact staff.");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void broken(BlockBreakEvent event) {
        if (isCrate(event.getBlock())) faces.remove(event.getBlock());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void drops(BlockDropItemEvent event) {
        if (!marked(event.getBlockState())) return;
        var box = read(event.getBlockState());
        if (box == null) { event.setCancelled(true); return; }
        // Replace the native barrel drop only. Never spawn a second item or bypass no-drop rules.
        for (var drop : event.getItems()) {
            if (drop.getItemStack().getType() != Material.BARREL) continue;
            drop.setItemStack(box);
            break;
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void use(PlayerInteractEvent event) {
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK && isCrate(event.getClickedBlock()))
            event.setUseInteractedBlock(Event.Result.DENY);
    }

    private static boolean sealed(Inventory inv) {
        return inv != null && inv.getType() == org.bukkit.event.inventory.InventoryType.BARREL
            && inv.getHolder(false) instanceof Barrel barrel && marked(barrel);
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void open(InventoryOpenEvent event) {
        if (sealed(event.getInventory())) event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void search(HopperInventorySearchEvent event) {
        if (sealed(event.getInventory())) event.setInventory(null);
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void move(InventoryMoveItemEvent event) {
        if (sealed(event.getSource()) || sealed(event.getDestination())) event.setCancelled(true);
    }
    @EventHandler(ignoreCancelled = true)
    public void extend(BlockPistonExtendEvent event) {
        if (event.getBlocks().stream().anyMatch(GuildCrates::isCrate)) event.setCancelled(true);
    }
    @EventHandler(ignoreCancelled = true)
    public void retract(BlockPistonRetractEvent event) {
        if (event.getBlocks().stream().anyMatch(GuildCrates::isCrate)) event.setCancelled(true);
    }
    @EventHandler(ignoreCancelled = true)
    public void burn(BlockBurnEvent event) { if (isCrate(event.getBlock())) event.setCancelled(true); }
    @EventHandler(ignoreCancelled = true)
    public void explode(EntityExplodeEvent event) { event.blockList().removeIf(GuildCrates::isCrate); }
    @EventHandler(ignoreCancelled = true)
    public void explode(BlockExplodeEvent event) { event.blockList().removeIf(GuildCrates::isCrate); }
}
