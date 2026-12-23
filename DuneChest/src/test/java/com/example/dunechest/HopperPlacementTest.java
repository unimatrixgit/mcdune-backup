package com.example.dunechest;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.bukkit.Material;
import org.bukkit.event.Event.Result;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

class HopperPlacementTest {
    @Test void hopperPlacementSkipsMenuAndHonorsDeniedItemUse() {
        for (var hand : new EquipmentSlot[]{EquipmentSlot.HAND, EquipmentSlot.OFF_HAND}) {
            for (var usage : new Result[]{Result.DEFAULT, Result.DENY}) {
                var event = mock(PlayerInteractEvent.class);
                var item = mock(ItemStack.class);
                when(event.getHand()).thenReturn(hand);
                when(event.getItem()).thenReturn(item);
                when(item.getType()).thenReturn(Material.HOPPER);
                when(event.useItemInHand()).thenReturn(usage);
                assertTrue(StorageModule.placeHopper(event));
                verify(event).setUseInteractedBlock(Result.DENY);
                verify(event, times(usage == Result.DENY ? 0 : 1)).setUseItemInHand(Result.ALLOW);
            }
        }
    }

    @Test void emptyMainHandDefersOnlyToOffhandHopper() {
        var event = mock(PlayerInteractEvent.class, RETURNS_DEEP_STUBS);
        when(event.getItem()).thenReturn(null);
        when(event.getHand()).thenReturn(EquipmentSlot.HAND);
        when(event.getPlayer().getInventory().getItemInOffHand().getType()).thenReturn(Material.AIR, Material.HOPPER);
        assertFalse(StorageModule.placeHopper(event));
        assertTrue(StorageModule.placeHopper(event));
    }
}
