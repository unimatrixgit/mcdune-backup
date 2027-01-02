package com.example.dunechest;

import static org.bukkit.Material.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

class ChopblockGrowthTest {
    @Test void mushroomsUseTheirOwnCapsAndSinglePlantingPads() {
        for (var seed : java.util.List.of(RED_MUSHROOM, BROWN_MUSHROOM)) {
            assertTrue(ChopblockGrowth.planting(seed));
            assertFalse(ChopblockGrowth.twoByTwo(seed));
            assertTrue(ChopblockGrowth.soil(seed, PODZOL));
            assertTrue(ChopblockGrowth.soil(seed, MYCELIUM));
            assertFalse(ChopblockGrowth.soil(seed, STONE));
            assertTrue(ChopblockGrowth.matches(seed, org.bukkit.TreeType.valueOf(seed.name())));
            assertFalse(ChopblockGrowth.matches(seed, org.bukkit.TreeType.TREE));
        }
        assertEquals(RED_MUSHROOM, ChopblockGrowth.yieldType(RED_MUSHROOM_BLOCK));
        assertEquals(BROWN_MUSHROOM, ChopblockGrowth.yieldType(BROWN_MUSHROOM_BLOCK));
        assertEquals(MUSHROOM_STEM, ChopblockGrowth.yieldType(MUSHROOM_STEM));
        assertEquals(OAK_LOG, ChopblockGrowth.yieldType(OAK_LOG));
    }

    @Test void acceptsChickenAndNativeChukkaEggsOnly() {
        for (var egg : java.util.List.of(EGG, BLUE_EGG, BROWN_EGG)) assertTrue(Livestock.egg(egg, null));
        assertTrue(Livestock.egg(EGG, "chukka_egg"));
        assertFalse(Livestock.egg(EGG, "jerboa_egg"));
        assertFalse(Livestock.egg(CHICKEN_SPAWN_EGG, null));
    }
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

    @Test void applePodsReserveFruitBeforeCommittingAndBurnOnlyExcessSeeds() {
        checkPod("apple_seeds", APPLE);
    }
    @Test void datePodsSeparateDatesAndBurnOnlyOverflowSeeds() {
        checkPod("date_seeds", org.bukkit.Material.DRIED_KELP);
    }
    private void checkPod(String seedId, org.bukkit.Material material) {
        var stock = mock(Inventory.class);
        var out = mock(Inventory.class);
        when(stock.getSize()).thenReturn(1);
        when(out.getSize()).thenReturn(1);
        when(stock.getMaxStackSize()).thenReturn(64);
        when(out.getMaxStackSize()).thenReturn(64);
        var fruit = mock(ItemStack.class);
        when(fruit.getType()).thenReturn(material);
        when(fruit.getAmount()).thenReturn(1);
        when(fruit.getMaxStackSize()).thenReturn(64);
        when(fruit.asQuantity(1)).thenReturn(fruit);
        var seeds = mock(ItemStack.class);
        var meta = mock(org.bukkit.inventory.meta.ItemMeta.class);
        var tags = mock(org.bukkit.persistence.PersistentDataContainer.class);
        when(seeds.hasItemMeta()).thenReturn(true);
        when(seeds.getItemMeta()).thenReturn(meta);
        when(meta.getPersistentDataContainer()).thenReturn(tags);
        when(tags.get(new org.bukkit.NamespacedKey("dunerealms","regional_food"),
            org.bukkit.persistence.PersistentDataType.STRING)).thenReturn(seedId);
        when(seeds.getAmount()).thenReturn(2);
        when(seeds.getMaxStackSize()).thenReturn(64);
        var full = mock(ItemStack.class);
        when(full.getAmount()).thenReturn(64);
        when(full.isSimilar(seeds)).thenReturn(true);
        when(seeds.asQuantity(64)).thenReturn(full);
        var drops = java.util.List.of(seeds, fruit);
        when(stock.getItem(0)).thenReturn(full);
        Chopblock.orchardDeposit(stock,out,drops).run();
        verify(out).setItem(0,fruit);
        verify(stock,never()).setItem(anyInt(),any());
        when(full.getAmount()).thenReturn(63);
        when(out.getItem(0)).thenReturn(full);
        assertNull(Chopblock.orchardDeposit(stock,out,drops));
        verify(stock,never()).setItem(anyInt(),any());
        when(out.getItem(0)).thenReturn(null);
        Chopblock.orchardDeposit(stock,out,drops).run();
        verify(stock).setItem(0,full);
        verify(out,times(2)).setItem(0,fruit);
        assertNull(Chopblock.orchardDeposit(stock,stock,drops));
    }
}
