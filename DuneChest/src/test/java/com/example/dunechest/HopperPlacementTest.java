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
                var event = mock(PlayerInteractEvent.class, RETURNS_DEEP_STUBS);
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

    @Test void sneakingLeavesNativePlacementUntouched() {
        var event = mock(PlayerInteractEvent.class, RETURNS_DEEP_STUBS);
        when(event.getPlayer().isSneaking()).thenReturn(true);
        when(event.getItem().getType()).thenReturn(Material.HOPPER);
        assertTrue(StorageModule.placeHopper(event));
        verify(event, never()).setUseInteractedBlock(any());
        verify(event, never()).setUseItemInHand(any());
    }

    @Test void pickupUsesFreshGradedTierWithoutExportingFilter() {
        for (int tier = 1; tier <= 3; tier++) {
            var module = mock(StorageModule.class);
            var fresh = mock(ItemStack.class);
            var p = new StorageData.Placed();
            p.kind = StorageData.Kind.SPEED_HOPPER;
            p.tier = tier;
            p.whitelist = true;
            p.filter.add("GRAVEL");
            when(module.issue(StorageItems.HOPPER, tier)).thenReturn(fresh);
            when(module.pickupItem(p)).thenCallRealMethod();
            assertSame(fresh, module.pickupItem(p));
            verifyNoInteractions(fresh);
            assertTrue(p.whitelist);
            assertEquals(java.util.List.of("GRAVEL"), p.filter);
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
