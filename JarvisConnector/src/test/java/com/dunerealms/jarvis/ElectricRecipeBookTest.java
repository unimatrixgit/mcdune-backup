package com.dunerealms.jarvis;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Furnace;
import org.bukkit.inventory.FurnaceInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ElectricRecipeBookTest {
    @Test void protectEachSlotOnlyOnOccupiedElectricFurnaces() {
        var inv = mock(FurnaceInventory.class);
        var furnace = mock(Furnace.class);
        var tags = mock(PersistentDataContainer.class);
        when(inv.getHolder()).thenReturn(furnace);
        when(furnace.getType()).thenReturn(Material.FURNACE);
        when(furnace.getPersistentDataContainer()).thenReturn(tags);
        var slots = new ItemStack[3];
        when(inv.getContents()).thenReturn(slots);
        var stack = mock(ItemStack.class);
        slots[0] = stack;
        assertFalse(BatBox.protectContents(inv));
        when(tags.has(new NamespacedKey("dunerealms","electric_furnace"),PersistentDataType.BYTE)).thenReturn(true);
        slots[0] = null;
        assertFalse(BatBox.protectContents(inv));
        for (int i=0;i<3;i++) {
            slots[i] = stack;
            assertTrue(BatBox.protectContents(inv));
            slots[i] = null;
        }
        verify(inv, never()).clear();
    }
}