package com.dunerealms.jarvis;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.Furnace;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.inventory.FurnaceStartSmeltEvent;
import org.bukkit.event.inventory.HopperInventorySearchEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.inventory.FurnaceInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

final class ItemOriginRemainders implements Listener {
    private final Map<Block, Burn> burns = new HashMap<>();
    private final Set<Block> decayingLeaves = new HashSet<>();

    private record Burn(FurnaceBurnEvent event, FurnaceInventory inventory, String origin) {}

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void fillBucket(PlayerBucketFillEvent event) {
        ItemStack result = event.getItemStack();
        var source = event.getBlock();
        if (result == null || !bucketPickup(event.getBucket(), source.getType(), result.getType())) return;
        var meta = result.getItemMeta();
        if (meta == null || meta.getPersistentDataContainer().has(ItemOrigin.WORLD)) return;

        ItemStack held = event.getPlayer().getInventory().getItem(event.getHand());
        if (held == null || held.getType() != Material.BUCKET) return;
        var heldMeta = held.getItemMeta();
        String previous = heldMeta == null ? null
                : heldMeta.getPersistentDataContainer().get(ItemOrigin.WORLD, PersistentDataType.STRING);
        String origin = pickupOrigin(previous, source.getWorld().getName());
        if (origin == null) return;
        var tagged = result.clone();
        ItemOrigin.created(tagged, origin);
        event.setItemStack(tagged);
    }

    static boolean bucketPickup(Material held, Material source, Material result) {
        if (held != Material.BUCKET) return false;
        return switch (result) {
            case LAVA_BUCKET -> source == Material.LAVA || source == Material.LAVA_CAULDRON;
            case WATER_BUCKET -> source == Material.WATER || source == Material.WATER_CAULDRON;
            case POWDER_SNOW_BUCKET -> source == Material.POWDER_SNOW || source == Material.POWDER_SNOW_CAULDRON;
            default -> false;
        };
    }

    static String pickupOrigin(String previous, String world) {
        String origin = previous == null ? world : previous;
        return ItemOrigin.label(origin) == null ? null : origin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void burn(FurnaceBurnEvent event) {
        ItemStack fuel = event.getFuel();
        if (fuel.getType() != Material.LAVA_BUCKET || fuel.getAmount() != 1
                || !consumes(event) || !(event.getBlock().getState(false) instanceof Furnace furnace)) return;
        var meta = fuel.getItemMeta();
        if (meta == null) return;
        String origin = pickupOrigin(meta.getPersistentDataContainer().get(ItemOrigin.WORLD, PersistentDataType.STRING),
                event.getBlock().getWorld().getName());
        if (origin != null && ItemOrigin.label(origin) != null)
            burns.put(event.getBlock(), new Burn(event, furnace.getInventory(), origin));
    }

    static boolean consumes(FurnaceBurnEvent event) {
        return !event.isCancelled() && event.isBurning() && event.willConsumeFuel() && event.getBurnTime() > 0;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void started(FurnaceStartSmeltEvent event) {
        finishPending(event.getBlock());
    }

    // Paper calls this before looking up or removing the first extractable slot.
    @EventHandler(priority = EventPriority.MONITOR)
    public void hopperSearch(HopperInventorySearchEvent event) {
        if (event.getContainerType() != HopperInventorySearchEvent.ContainerType.SOURCE
                || event.getInventory() == null) return;
        var block = event.getSearchBlock();
        var burn = burns.get(block);
        if (burn != null && burn.inventory().equals(event.getInventory())) finishPending(block);
    }

    private void finishPending(Block block) {
        var burn = burns.get(block);
        if (burn != null && finish(block, burn)) burns.remove(block, burn);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void tickEnd(ServerTickEndEvent event) {
        burns.forEach(ItemOriginRemainders::finish);
        burns.clear();
        decayingLeaves.clear();
    }

    private static boolean finish(Block block, Burn burn) {
        if (!consumes(burn.event()) || !block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
                || !(block.getState(false) instanceof Furnace furnace)
                || !burn.inventory().equals(furnace.getInventory())) return false;
        ItemStack remainder = burn.inventory().getFuel();
        if (remainder == null || !plainRemainder(remainder.getType(), remainder.getAmount(), remainder.hasItemMeta())) return false;
        var result = remainder.clone();
        ItemOrigin.created(result, burn.origin());
        burn.inventory().setFuel(result);
        return true;
    }

    static boolean plainRemainder(Material material, int amount, boolean decorated) {
        return material == Material.BUCKET && amount == 1 && !decorated;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void broken(BlockDropItemEvent event) {
        for (var entity : event.getItems()) {
            var stack = entity.getItemStack();
            if (!Tag.SAPLINGS.isTagged(stack.getType())) continue;
            ItemOrigin.created(stack, event.getBlock().getWorld().getName());
            entity.setItemStack(stack);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void decay(LeavesDecayEvent event) {
        decayingLeaves.add(event.getBlock());
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void falling(ItemSpawnEvent event) {
        if (decayingLeaves.isEmpty()) return;
        var entity = event.getEntity();
        var stack = entity.getItemStack();
        var block = entity.getLocation().getBlock();
        if (!Tag.SAPLINGS.isTagged(stack.getType()) || entity.getThrower() != null || entity.getOwner() != null
                || entity.getPickupDelay() != 10 || !decayingLeaves.contains(block)
                || !Tag.LEAVES.isTagged(block.getType())) return;
        ItemOrigin.created(stack, block.getWorld().getName());
        entity.setItemStack(stack);
    }
}
