package com.dunerealms.jarvis;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.GameEvent;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Beehive;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.GenericGameEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

final class KaitainHoney implements Listener {
    private final Plugin plugin;
    private final RegionalCooking cooking;
    private final ItemStack vanillaHoney = new ItemStack(Material.HONEY_BOTTLE);
    private final Map<UUID, Harvest> pending = new HashMap<>();

    private static final class Harvest {
        private final Block hive;
        private final int[] honeyCounts;
        private Item overflow;

        private Harvest(Block hive, int[] honeyCounts) {
            this.hive = hive;
            this.honeyCounts = honeyCounts;
        }
    }

    KaitainHoney(Plugin plugin, RegionalCooking cooking) {
        this.plugin = plugin;
        this.cooking = cooking;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void interact(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        ItemStack bottle = event.getItem();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() == null
                || event.useInteractedBlock() == Event.Result.DENY || event.useItemInHand() == Event.Result.DENY
                || bottle == null || bottle.getType() != Material.GLASS_BOTTLE
                || block == null || block.getWorld().getEnvironment() != World.Environment.NORMAL
                || !block.getWorld().getName().equals("kaitain") || !fullHive(block)) {
            return;
        }

        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        ItemStack[] contents = player.getInventory().getContents();
        int[] counts = new int[contents.length];
        for (int slot = 0; slot < counts.length; slot++) {
            counts[slot] = count(contents[slot]);
        }
        Harvest harvest = new Harvest(block, counts);
        pending.put(id, harvest);
        plugin.getServer().getScheduler().runTask(plugin, () -> pending.remove(id, harvest));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void dropped(PlayerDropItemEvent event) {
        Harvest harvest = pending.get(event.getPlayer().getUniqueId());
        if (harvest != null && count(event.getItemDrop().getItemStack()) == 1) {
            harvest.overflow = event.getItemDrop();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void filled(GenericGameEvent event) {
        if (event.getEvent() != GameEvent.FLUID_PICKUP || !(event.getEntity() instanceof Player player)) {
            return;
        }
        UUID id = player.getUniqueId();
        Harvest harvest = pending.get(id);
        if (harvest == null || !harvest.hive.equals(event.getLocation().getBlock()) || !fullHive(harvest.hive)) {
            return;
        }

        // Vanilla emits this synchronously after producing the bottle and before resetting the hive.
        pending.remove(id);
        ItemStack regional = cooking.item("kaitain_honey", "kaitain").asOne();
        var inventory = player.getInventory();
        for (int slot = 0; slot < harvest.honeyCounts.length; slot++) {
            ItemStack stack = inventory.getItem(slot);
            int after = count(stack);
            if (after != harvest.honeyCounts[slot] + 1) {
                continue;
            }
            if (after == 1) {
                inventory.setItem(slot, regional);
            } else {
                inventory.setItem(slot, stack.asQuantity(after - 1));
                inventory.addItem(regional).values().forEach(item -> player.getWorld().dropItemNaturally(player.getLocation(), item));
            }
            return;
        }
        if (harvest.overflow != null && count(harvest.overflow.getItemStack()) == 1) {
            harvest.overflow.setItemStack(regional);
        }
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        pending.remove(event.getPlayer().getUniqueId());
    }

    private int count(ItemStack stack) {
        return stack != null && vanillaHoney.isSimilar(stack) ? stack.getAmount() : 0;
    }

    private static boolean fullHive(Block block) {
        return block.getBlockData() instanceof Beehive hive && hive.getHoneyLevel() == hive.getMaximumHoneyLevel();
    }
}
