package com.example.dunechest;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.inventory.ItemStack;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.junit.jupiter.api.Test;

class StorageRulesTest {
    @Test void tiersAreFasterThanVanilla() {
        double vanilla = 20.0 / 8;
        assertEquals(2.5, vanilla);
        double prev = vanilla;
        for (var t : StorageRules.Tier.values()) { assertTrue(t.itemsPerSecond() > prev, t.name()); prev = t.itemsPerSecond(); }
        assertEquals(5.0, StorageRules.Tier.MK1.itemsPerSecond()); assertEquals(10.0, StorageRules.Tier.MK2.itemsPerSecond()); assertEquals(40.0, StorageRules.Tier.MK3.itemsPerSecond());
        assertEquals(StorageRules.Tier.MK3, StorageRules.Tier.of(9)); assertEquals(StorageRules.Tier.MK1, StorageRules.Tier.of(0));
    }

    @Test void filtersWhitelistAndBlacklist() {
        List<Material> f = List.of(Material.STONE, Material.BONE);
        assertTrue(StorageRules.accepts(true, f, Material.BONE)); assertFalse(StorageRules.accepts(true, f, Material.DIRT));
        assertFalse(StorageRules.accepts(false, f, Material.BONE)); assertTrue(StorageRules.accepts(false, f, Material.DIRT));
        assertTrue(StorageRules.accepts(true, List.of(), Material.DIRT) && StorageRules.accepts(false, List.of(), Material.DIRT));
    }

    @Test void colourFrequenciesGive4096SharedAndPrivateKeys() {
        Set<String> keys = new HashSet<>();
        for (int a = 0; a < 16; a++) for (int b = 0; b < 16; b++) for (int c = 0; c < 16; c++) keys.add(StorageRules.frequency(new int[]{a, b, c}, null));
        assertEquals(4096, keys.size());
        UUID u = UUID.fromString("00000000-0000-0000-0000-000000000001");
        assertNotEquals(StorageRules.frequency(new int[]{1, 2, 3}, null), StorageRules.frequency(new int[]{1, 2, 3}, u));
        assertEquals("p:" + u + ":1-2-3", StorageRules.frequency(new int[]{1, 2, 3}, u));
        assertEquals(StorageRules.frequency(new int[]{17, -1, 3}, null), "1-15-3");
        assertArrayEquals(new int[]{4, 5, 6}, StorageRules.parseColors("4,5,6"));
        assertArrayEquals(new int[]{0, 0, 0}, StorageRules.parseColors("junk"));
        assertEquals("4,5,6", StorageRules.colorsToString(new int[]{4, 5, 6}));
        assertEquals(0, StorageRules.cycle(15, true)); assertEquals(15, StorageRules.cycle(0, false));
    }

    @Test void padGeometryIsViewerRelativeAndInvertible() {
        for (BlockFace f : new BlockFace[]{BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST}) {
            Set<Double> positions = new HashSet<>();
            for (int i = 0; i < 3; i++) {
                double[] c = StorageRules.padCentre(f, i);
                assertEquals(i, StorageRules.padAt(f, c[0], c[1]), f + " pad " + i);
                positions.add(c[0] * 10 + c[1]);
            }
            assertEquals(3, positions.size());
        }
        // facing south, viewer looks north and their right is east (+x): pad 0 is the smallest x
        assertTrue(StorageRules.padCentre(BlockFace.SOUTH, 0)[0] < StorageRules.padCentre(BlockFace.SOUTH, 2)[0]);
        assertTrue(StorageRules.padCentre(BlockFace.NORTH, 0)[0] > StorageRules.padCentre(BlockFace.NORTH, 2)[0]);
    }

    @Test void crafterReservesOnlyMatchingHopperTiersAndCountsEachIngredient() {
        ItemStack mk1 = new HopperStack(1, 1);
        ItemStack mk2 = new HopperStack(2, 2);
        ItemStack vanilla = new HopperStack(0, 64);

        assertNull(StorageRules.matchIngredients(new ItemStack[]{mk1}, new ItemStack[]{vanilla, mk2}, new ItemStack[1], ItemStack::isSimilar));
        assertNull(StorageRules.matchIngredients(new ItemStack[]{mk1, mk1}, new ItemStack[]{vanilla, mk1}, new ItemStack[2], ItemStack::isSimilar));
        ItemStack[] actualGrid = new ItemStack[3];
        assertArrayEquals(new int[]{0, 0, 2}, StorageRules.matchIngredients(
                new ItemStack[]{mk2, null, mk2}, new ItemStack[]{vanilla, mk1, mk2}, actualGrid, ItemStack::isSimilar));
        assertTrue(mk2.isSimilar(actualGrid[0]));
        assertNull(actualGrid[1]);
        assertEquals(1, actualGrid[2].getAmount());
        assertEquals(2, mk2.getAmount());
    }

    // Model the Bukkit metadata comparison without booting a Paper server.
    private static final class HopperStack extends ItemStack {
        private final int tier, amount;
        HopperStack(int tier, int amount) { this.tier = tier; this.amount = amount; }
        @Override public Material getType() { return Material.HOPPER; }
        @Override public boolean isEmpty() { return false; }
        @Override public ItemStack asOne() { return new HopperStack(tier, 1); }
        @Override public int getAmount() { return amount; }
        @Override public boolean isSimilar(ItemStack other) {
            return other instanceof HopperStack hopper && tier == hopper.tier;
        }
    }

    @Test void recipeWindowAllowsCursorMovesButBlocksCrossInventoryActions() {
        assertTrue(StorageRules.canUseRecipeCursor(ClickType.LEFT, InventoryAction.PICKUP_ALL));
        assertTrue(StorageRules.canUseRecipeCursor(ClickType.RIGHT, InventoryAction.PICKUP_HALF));
        assertTrue(StorageRules.canUseRecipeCursor(ClickType.RIGHT, InventoryAction.PLACE_ONE));
        assertFalse(StorageRules.canUseRecipeCursor(ClickType.SHIFT_LEFT, InventoryAction.MOVE_TO_OTHER_INVENTORY));
        assertFalse(StorageRules.canUseRecipeCursor(ClickType.DOUBLE_CLICK, InventoryAction.COLLECT_TO_CURSOR));
        assertFalse(StorageRules.canUseRecipeCursor(ClickType.NUMBER_KEY, InventoryAction.HOTBAR_SWAP));
    }

    @Test void mostCommonItemPicksBiggestTotal() {
        var counts = new java.util.LinkedHashMap<Material, Integer>();
        counts.put(Material.DIRT, 50); counts.put(Material.STONE, 40);
        assertEquals(Material.DIRT, StorageRules.pick(counts));
        assertNull(StorageRules.pick(new java.util.LinkedHashMap<>()));
        assertFalse(StorageRules.transferable("BREWING")); assertTrue(StorageRules.transferable("CHEST"));
    }
}
