package com.example.dunerealms;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

class IxianFarmWorkerTest {
    @Test
    void acceptsOnlyStorageBoundToTheSameNewDock() {
        assertTrue(IxianFarmWorker.matchingStorageLink("dock-a", "dock-a"));
        assertFalse(IxianFarmWorker.matchingStorageLink("dock-a", "dock-b"));
        assertFalse(IxianFarmWorker.matchingStorageLink("dock-a", null));
        assertFalse(IxianFarmWorker.matchingStorageLink(null, "dock-a"));
        assertFalse(IxianFarmWorker.matchingStorageLink(null, null));
        assertFalse(IxianFarmWorker.matchingStorageLink("", ""));
    }

    @Test void onlyDualUseProduceCanOverflow() {
        for (var type : java.util.List.of(org.bukkit.Material.POTATO, org.bukkit.Material.CARROT,
                org.bukkit.Material.SUGAR_CANE, org.bukkit.Material.BAMBOO, org.bukkit.Material.SWEET_BERRIES,
                org.bukkit.Material.WHEAT_SEEDS, org.bukkit.Material.BEETROOT_SEEDS,
                org.bukkit.Material.POISONOUS_POTATO, org.bukkit.Material.STICK)) {
            var stock = org.mockito.Mockito.mock(org.bukkit.inventory.Inventory.class);
            var cargo = org.mockito.Mockito.mock(org.bukkit.inventory.Inventory.class);
            var item = org.mockito.Mockito.mock(org.bukkit.inventory.ItemStack.class);
            org.mockito.Mockito.when(item.getType()).thenReturn(type);
            org.mockito.Mockito.when(item.clone()).thenReturn(item);
            var full = new java.util.HashMap<Integer,org.bukkit.inventory.ItemStack>();
            full.put(0, item);
            org.mockito.Mockito.when(stock.addItem(item)).thenReturn(full);
            org.mockito.Mockito.when(cargo.addItem(item)).thenReturn(full);
            boolean waste = type == org.bukkit.Material.POISONOUS_POTATO || type == org.bukkit.Material.STICK;
            boolean discarded = waste || type.name().endsWith("_SEEDS");
            assertTrue(IxianFarmWorker.routeDrop(stock,cargo,item,type.name(),type) == discarded);
            if (discarded) org.mockito.Mockito.verifyNoInteractions(cargo);
            if (waste) org.mockito.Mockito.verifyNoInteractions(stock);
            else org.mockito.Mockito.verify(stock).addItem(item);
        }
    }
    @Test void strawberrySeedsGoToStockAndFruitGoesToCargo() {
        var stock = mock(Inventory.class);
        var cargo = mock(Inventory.class);
        for (String id : java.util.List.of("strawberries_seeds", "strawberries")) {
            boolean seeds = id.endsWith("_seeds");
            var item = mock(ItemStack.class);
            var meta = mock(ItemMeta.class);
            var tags = mock(PersistentDataContainer.class);
            when(item.getType()).thenReturn(seeds ? Material.WHEAT_SEEDS : Material.SWEET_BERRIES);
            when(item.clone()).thenReturn(item);
            when(item.hasItemMeta()).thenReturn(true);
            when(item.getItemMeta()).thenReturn(meta);
            when(meta.getPersistentDataContainer()).thenReturn(tags);
            var food = new NamespacedKey("dunerealms","regional_food");
            var engine = new NamespacedKey("executableitems","ei-id");
            when(tags.getKeys()).thenReturn(java.util.Set.of(food, engine));
            when(tags.get(food, PersistentDataType.STRING)).thenReturn(id);
            when(tags.get(engine, PersistentDataType.STRING)).thenReturn(id);
            assertTrue(IxianFarmWorker.routeDrop(stock,cargo,item,"strawberries_seeds",Material.SWEET_BERRIES));
            verify(seeds ? stock : cargo).addItem(item);
            verify(seeds ? cargo : stock, never()).addItem(item);
        }
    }
}
