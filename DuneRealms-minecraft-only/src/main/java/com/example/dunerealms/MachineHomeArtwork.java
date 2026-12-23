package com.example.dunerealms;

import java.util.HashMap;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class MachineHomeArtwork implements Listener {
    static final NamespacedKey MODEL = new NamespacedKey("dunerealms", "spice_harvester");
    private static MachineHomeArtwork active;
    private final Map<Block, ItemDisplay> displays = new HashMap<>();

    static void start(DuneCore core) {
        active = new MachineHomeArtwork();
        Bukkit.getPluginManager().registerEvents(active, core);
        for (var world : Bukkit.getWorlds()) for (var chunk : world.getLoadedChunks()) active.load(chunk);
    }

    static void show(Block block) {
        if (active == null || active.displays.containsKey(block) || MachineHome.identify(block) == null) return;
        var facing = ((Directional) block.getBlockData()).getFacing();
        float yaw = switch (facing) {
            case EAST -> -90;
            case SOUTH -> 180;
            case WEST -> 90;
            default -> 0;
        };
        var body = new ItemStack(Material.PAPER);
        body.editMeta(meta -> meta.setItemModel(MODEL));
        var display = block.getWorld().spawn(block.getLocation().add(.5, .5, .5), ItemDisplay.class, entity -> {
            entity.setPersistent(false);
            entity.setViewRange(.7f);
            entity.setItemStack(body);
            entity.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            entity.setTransformation(new Transformation(new Vector3f(),
                new Quaternionf().rotateY((float) Math.toRadians(yaw)), new Vector3f(1.008f), new Quaternionf()));
        });
        active.displays.put(block, display);
    }

    @EventHandler public void load(ChunkLoadEvent event) { load(event.getChunk()); }

    private void load(Chunk chunk) {
        for (var tile : chunk.getTileEntities(false)) if (tile.getType() == Material.BARREL) show(tile.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void unload(ChunkUnloadEvent event) {
        var chunk = event.getChunk();
        displays.keySet().stream().filter(block -> block.getWorld() == chunk.getWorld()
            && block.getX() >> 4 == chunk.getX() && block.getZ() >> 4 == chunk.getZ()).toList().forEach(this::remove);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void broken(BlockBreakEvent event) { remove(event.getBlock()); }

    private void remove(Block block) {
        var display = displays.remove(block);
        if (display != null) display.remove();
    }

    static void stop() {
        if (active == null) return;
        org.bukkit.event.HandlerList.unregisterAll(active);
        active.displays.values().forEach(ItemDisplay::remove);
        active = null;
    }
}
