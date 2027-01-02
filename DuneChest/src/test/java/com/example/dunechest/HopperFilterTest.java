package com.example.dunechest;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

class HopperFilterTest {
    @Test void tierLimitsSurviveReloadWithoutOverlappingControls() {
        int[] limits = {0, 6, 12, 16};
        for (int tier = 1; tier <= 3; tier++) {
            var entries = new ArrayList<String>();
            for (int i = 0; i < 20; i++)
                HopperFilter.restore(entries, "freight/minecraft/test_" + i, tier);
            assertEquals(limits[tier], entries.size());
            assertEquals(9 * tier, HopperFilter.menuSize(tier));
            assertTrue(entries.size() <= HopperFilter.menuSize(tier) - 3);
            var restored = new ArrayList<String>();
            for (String id : entries) HopperFilter.restore(restored, id, tier);
            assertEquals(entries, restored);
            var last = pallet("test_" + (limits[tier] - 1));
            assertTrue(HopperFilter.accepts(true, restored, last));
            assertFalse(HopperFilter.accepts(false, restored, last));
        }
    }

    @Test void brushKeepsFreightAndModeWithoutSharingMutableLists() {
        var ids = new ArrayList<>(List.of("freight/minecraft/stone", "freight/minecraft/cobblestone"));
        var copy = new HopperFilter.Snapshot(false, ids);
        ids.clear();
        assertEquals(2, copy.entries().size());
        assertEquals(copy, HopperFilter.Snapshot.decode(copy.encode(), key -> true));
        assertNull(HopperFilter.Snapshot.decode(copy.encode(), key -> false));
        assertNull(HopperFilter.Snapshot.decode(copy.encode() + ",", key -> true));
        assertEquals(new HopperFilter.Snapshot(true, List.of()), HopperFilter.Snapshot.decode("+"));
        for (int i = 0; i < 16; i++) ids.add("freight/minecraft/k" + i);
        var full = HopperFilter.Snapshot.decode(new HopperFilter.Snapshot(true, ids).encode(), key -> true);
        assertTrue(full.fits(3));
        assertFalse(full.fits(2));
        assertFalse(full.fits(1));
        assertNull(HopperFilter.Snapshot.decode(full.encode()+",freight/minecraft/k17", key -> true));
    }

    private ItemStack pallet(String id) {
        var item = mock(ItemStack.class, RETURNS_DEEP_STUBS);
        when(item.getType()).thenReturn(Material.BARREL);
        when(item.hasItemMeta()).thenReturn(true);
        when(item.getItemMeta().getPersistentDataContainer().has(
            new NamespacedKey("dunetekkit","guild_freight"))).thenReturn(true);
        when(item.getItemMeta().getItemModel()).thenReturn(new NamespacedKey("dunerealms","freight/minecraft/" + id));
        return item;
    }

    @Test void freightAndOrdinaryBarrelsAreSeparate() {
        var stone = pallet("stone");
        var cobble = pallet("cobblestone");
        var barrel = mock(ItemStack.class);
        when(barrel.getType()).thenReturn(Material.BARREL);
        var filters = List.of(HopperFilter.key(stone));
        assertEquals("freight/minecraft/stone", filters.getFirst());
        assertTrue(HopperFilter.accepts(true, filters, pallet("stone")));
        assertFalse(HopperFilter.accepts(true, filters, cobble));
        assertFalse(HopperFilter.accepts(true, filters, barrel));
        assertFalse(HopperFilter.accepts(true, List.of("BARREL"), stone));
        assertTrue(HopperFilter.accepts(true, List.of("BARREL"), barrel));
        assertTrue(HopperFilter.accepts(false, filters, cobble));
        assertFalse(HopperFilter.accepts(false, filters, stone));
        assertTrue(HopperFilter.accepts(true, List.of(), stone));
        var both = new ArrayList<String>();
        for (String id : String.join(",", HopperFilter.iconKey(stone), HopperFilter.iconKey(cobble), HopperFilter.iconKey(stone)).split(","))
            HopperFilter.restore(both, id, 1);
        assertEquals(List.of("freight/minecraft/stone","freight/minecraft/cobblestone"), both);
    }
}
