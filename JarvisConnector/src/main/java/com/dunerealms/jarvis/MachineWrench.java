package com.dunerealms.jarvis;

import java.util.Set;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.TileState;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

final class MachineWrench implements Listener {
    private static final NamespacedKey MACHINE_WRENCH = new NamespacedKey("dunerealms", "machine_supply");
    private static final NamespacedKey STORAGE_WRENCH = new NamespacedKey("dunechest", "storage_type");
    private static final Set<NamespacedKey> MACHINES = Set.of(
        new NamespacedKey("dunerealms", "batbox"), new NamespacedKey("dunerealms", "electric_furnace"),
        new NamespacedKey("dunerealms", "electric_blast_furnace"), new NamespacedKey("dunerealms", "electric_smoker"),
        new NamespacedKey("dunerealms", "food_workshop"),
        new NamespacedKey("dunerealms", "power_device"), new NamespacedKey("dunerealms", "ixian_farm_owner"),
        new NamespacedKey("dunerealms", "lava_harvester_owner"),
        new NamespacedKey("dunetekkit", "chopblock_owner"), new NamespacedKey("dunetekkit", "quarry_owner"),
        new NamespacedKey("dunetekkit", "water_machine"));

    static boolean isWrench(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        var tags = item.getItemMeta().getPersistentDataContainer();
        return (item.getType() == Material.SHEARS && "wrench".equals(tags.get(MACHINE_WRENCH, PersistentDataType.STRING)))
            || (item.getType() == Material.KNOWLEDGE_BOOK && "wrench".equals(tags.get(STORAGE_WRENCH, PersistentDataType.STRING)));
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void dismantle(PlayerInteractEvent event) {
        var block = event.getClickedBlock();
        var player = event.getPlayer();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
            || block == null || player.isSneaking() || !isWrench(event.getItem())
            || !(block.getState(false) instanceof TileState tile)) return;
        if (MACHINES.stream().noneMatch(tile.getPersistentDataContainer()::has)
            && !(tile instanceof org.bukkit.block.BrewingStand stand && CoffeeBrewing.marked(stand))) return;
        event.setCancelled(true);

        var inventory = player.getInventory();
        int slot = inventory.getHeldItemSlot();
        var original = inventory.getItemInMainHand();
        var breakingTool = original.clone();
        breakingTool.editMeta(meta -> {
            var tool = meta.getTool();
            tool.addRule(block.getType(), 1.0F, true);
            tool.setDamagePerBlock(0);
            meta.setTool(tool);
        });
        inventory.setItem(slot, breakingTool);
        try {
            player.breakBlock(block);
        } finally {
            if (breakingTool.equals(inventory.getItem(slot))) inventory.setItem(slot, original);
        }
    }
}
