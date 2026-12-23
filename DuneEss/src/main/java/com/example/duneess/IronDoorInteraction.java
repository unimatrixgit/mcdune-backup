package com.example.duneess;

import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.SoundCategory;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Door;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

/** Give iron doors a manual interaction while retaining their redstone behavior. */
final class IronDoorInteraction implements Listener {
    @EventHandler(priority = EventPriority.HIGHEST)
    public void interact(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
                || event.useInteractedBlock() == Event.Result.DENY) return;
        var clicked = event.getClickedBlock();
        if (clicked == null || clicked.getType() != Material.IRON_DOOR
                || !(clicked.getBlockData() instanceof Door door)) return;
        var player = event.getPlayer();
        if (player.getGameMode() == GameMode.SPECTATOR) return;
        if (player.isSneaking() && (!player.getInventory().getItemInMainHand().isEmpty()
                || !player.getInventory().getItemInOffHand().isEmpty())) return;

        var other = clicked.getRelative(door.getHalf() == Bisected.Half.TOP ? BlockFace.DOWN : BlockFace.UP);
        if (other.getType() != Material.IRON_DOOR || !(other.getBlockData() instanceof Door otherDoor)
                || otherDoor.getHalf() == door.getHalf()) return;
        boolean open = !door.isOpen();
        door.setOpen(open);
        otherDoor.setOpen(open);
        clicked.setBlockData(door, false);
        other.setBlockData(otherDoor, false);
        clicked.getWorld().playSound(clicked.getLocation().add(.5, .5, .5),
                open ? "minecraft:block.iron_door.open" : "minecraft:block.iron_door.close",
                SoundCategory.BLOCKS, 1, 1);
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
    }
}
