package com.example.dunechest;

import static org.bukkit.Material.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

class ChopblockGrowthTest {
    @Test void giantSpruceCanRegrowOnConvertedGround() {
        for (var soil : java.util.List.of(PODZOL, GRASS_BLOCK, COARSE_DIRT, DIRT))
            assertTrue(ChopblockGrowth.soil(SPRUCE_SAPLING, soil));
        assertFalse(ChopblockGrowth.soil(SPRUCE_SAPLING, STONE));
        assertFalse(ChopblockGrowth.soil(SPRUCE_SAPLING, CLAY));
    }

    @Test void fillOnlyVacantSquares() {
        assertTrue(ChopblockGrowth.vacant(SPRUCE_SAPLING, AIR));
        for (var occupied : java.util.List.of(SPRUCE_SAPLING, SPRUCE_LOG, OAK_SAPLING, WATER, CHEST))
            assertFalse(ChopblockGrowth.vacant(SPRUCE_SAPLING, occupied));
        assertTrue(ChopblockGrowth.vacant(MANGROVE_PROPAGULE, WATER));
    }

    @Test void foliageMustMatchTheSelectedSpecies() {
        assertTrue(ChopblockGrowth.foliage(SPRUCE_SAPLING, SPRUCE_LEAVES));
        assertTrue(ChopblockGrowth.foliage(AZALEA, FLOWERING_AZALEA_LEAVES));
        assertTrue(ChopblockGrowth.foliage(MANGROVE_PROPAGULE, MANGROVE_LEAVES));
        assertFalse(ChopblockGrowth.foliage(SPRUCE_SAPLING, BIRCH_LEAVES));
        assertFalse(ChopblockGrowth.foliage(SPRUCE_SAPLING, SPRUCE_PLANKS));
    }

    @Test void reserveOverflowWithoutOverwritingAnotherDrop() {
        var inv = mock(Inventory.class);
        when(inv.getSize()).thenReturn(1);
        when(inv.getMaxStackSize()).thenReturn(64);
        var sapling = mock(ItemStack.class);
        var stick = mock(ItemStack.class);
        when(sapling.getMaxStackSize()).thenReturn(64);
        when(sapling.asQuantity(64)).thenReturn(sapling);
        var plan = new Chopblock.Slots(inv);
        assertEquals(2, plan.offer(sapling, 66));
        assertEquals(1, plan.offer(stick, 1));
        verify(inv, never()).setItem(anyInt(), any());
        plan.commit();
        verify(inv).setItem(0, sapling);
    }
}
