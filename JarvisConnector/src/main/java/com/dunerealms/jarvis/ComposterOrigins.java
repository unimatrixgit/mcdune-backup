package com.dunerealms.jarvis;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.inventory.HopperInventorySearchEvent;
import org.bukkit.inventory.BlockInventoryHolder;
import org.bukkit.inventory.ItemStack;

/** Tags native composter output at creation or before the hopper takes it. */
final class ComposterOrigins implements Listener {
    private static final StackWalker STACK = StackWalker.getInstance();
    private static final String COMPOSTER = "net.minecraft.world.level.block.ComposterBlock";

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void dropped(ItemSpawnEvent event) {
        var entity = event.getEntity();
        var output = entity.getItemStack();
        if (!boneMeal(output) || !nativeExtraction()) return;
        // The native composter spawns the result 1.01 above its bottom, inside its horizontal footprint.
        var location = entity.getLocation();
        var source = location.getWorld().getBlockAt(location.getBlockX(), location.getBlockY() - 1, location.getBlockZ());
        if (!ready(source)) return;
        var marked = marked(output, source);
        if (!marked.equals(output)) entity.setItemStack(marked);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void hopper(HopperInventorySearchEvent event) {
        if (event.getContainerType() != HopperInventorySearchEvent.ContainerType.SOURCE) return;
        var source = event.getSearchBlock();
        var inventory = event.getInventory();
        if (inventory == null || !ready(source) || inventory.getSize() != 1
                || !(inventory.getHolder() instanceof BlockInventoryHolder holder)
                || !source.equals(holder.getBlock())) return;
        var output = inventory.getItem(0);
        if (!boneMeal(output)) return;
        var marked = marked(output, source);
        // Paper's composter output container only empties the block when its slot becomes empty.
        // Leave the native extraction, inventory capacity and protection checks in control.
        if (!marked.equals(output)) inventory.setItem(0, marked);
    }

    private static boolean nativeExtraction() {
        return STACK.walk(frames -> {
            var enclosingCalls = frames.filter(frame ->
                    frame.getClassName().equals(COMPOSTER) && frame.getMethodName().equals("extractProduce")
                    || frame.getClassName().equals("org.bukkit.craftbukkit.event.CraftEventFactory")
                        && frame.getMethodName().equals("callItemSpawnEvent")).limit(2).toList();
            return enclosingCalls.size() == 2 && enclosingCalls.get(1).getClassName().equals(COMPOSTER);
        });
    }

    private static boolean ready(Block block) {
        return block.getType() == Material.COMPOSTER && block.getBlockData() instanceof Levelled level
                && level.getLevel() == level.getMaximumLevel();
    }

    private static boolean boneMeal(ItemStack item) {
        return item != null && item.getType() == Material.BONE_MEAL && item.getAmount() == 1;
    }

    private static ItemStack marked(ItemStack original, Block source) {
        var output = original.clone();
        ItemOrigin.created(output, source.getWorld().getName());
        return output;
    }
}
