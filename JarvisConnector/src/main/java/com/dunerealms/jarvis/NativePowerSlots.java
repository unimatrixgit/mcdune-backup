package com.dunerealms.jarvis;

import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.inventory.BrewerInventory;
import org.bukkit.inventory.FurnaceInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/** Native inventory screens stay in use. Existing fuel can be removed from powered machines. */
final class NativePowerSlots implements Listener {
    private final FoodWorkshops workshops;

    NativePowerSlots(FoodWorkshops workshops) {
        this.workshops = workshops;
    }

    private static int fuelSlot(Inventory inventory) {
        if (inventory instanceof FurnaceInventory nativeFurnace && nativeFurnace.getHolder() != null
            && BatBox.externalConsumer(nativeFurnace.getHolder())) return 1;
        if (inventory instanceof BrewerInventory nativeBrewer && nativeBrewer.getHolder() != null
            && CoffeeBrewing.marked(nativeBrewer.getHolder())) return 4;
        return -1;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void click(InventoryClickEvent event) {
        var top = event.getView().getTopInventory();
        int slot = fuelSlot(top);
        if (slot < 0) return;
        if (event.getRawSlot() == slot) {
            switch (event.getAction()) {
                case PLACE_ALL, PLACE_SOME, PLACE_ONE, SWAP_WITH_CURSOR, HOTBAR_SWAP, HOTBAR_MOVE_AND_READD ->
                    event.setCancelled(true);
                default -> { }
            }
        } else if (event.getRawSlot() >= top.getSize()
            && event.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY
            && wouldEnterFuel(top, event.getCurrentItem(), false)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void drag(InventoryDragEvent event) {
        int slot = fuelSlot(event.getView().getTopInventory());
        if (slot >= 0 && event.getRawSlots().contains(slot)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void hopper(InventoryMoveItemEvent event) {
        var target = event.getDestination();
        if (fuelSlot(target) < 0) return;
        var source = event.getSource().getLocation();
        var destination = target.getLocation();
        boolean above = source != null && destination != null && source.getWorld() == destination.getWorld()
            && source.getBlockX() == destination.getBlockX() && source.getBlockZ() == destination.getBlockZ()
            && source.getBlockY() == destination.getBlockY() + 1;
        if (target instanceof FurnaceInventory furnace && furnace.getHolder() != null
            && FoodWorkshops.doughMaker(furnace.getHolder())
            && (!above || !(event.getSource().getHolder() instanceof org.bukkit.block.Hopper)
                || !workshops.doughFlour(event.getItem()))) {
            event.setCancelled(true);
            return;
        }
        if (wouldEnterFuel(target, event.getItem(), !above)) event.setCancelled(true);
    }

    private static boolean wouldEnterFuel(Inventory target, ItemStack stack, boolean side) {
        if (stack == null || stack.isEmpty()) return false;
        if (target instanceof FurnaceInventory furnace)
            return furnace.isFuel(stack) && (side || !furnace.canSmelt(stack));
        return stack.getType() == Material.BLAZE_POWDER;
    }
}
