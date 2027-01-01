package com.dunerealms.jarvis;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RawTinTest {
    @Test void oldAndNewTinRequireAuthenticMarkerAndModel() {
        var item=mock(ItemStack.class);
        var meta=mock(ItemMeta.class);
        var tags=mock(PersistentDataContainer.class);
        when(item.hasItemMeta()).thenReturn(true);
        when(item.getItemMeta()).thenReturn(meta);
        when(meta.getPersistentDataContainer()).thenReturn(tags);
        when(meta.getItemModel()).thenReturn(new NamespacedKey("dunerealms","tin/raw_tin_block"));
        when(item.getType()).thenReturn(Material.ECHO_SHARD);
        assertFalse(TinOre.rawBlock(item));
        when(tags.get(new NamespacedKey("dunetekkit","raw_tin_block"),PersistentDataType.BYTE)).thenReturn((byte)1);
        assertTrue(TinOre.rawBlock(item));
        when(item.getType()).thenReturn(Material.POLISHED_BASALT);
        assertTrue(TinOre.rawBlock(item));
        when(tags.has(new NamespacedKey("dunerealms","preview_only"))).thenReturn(true);
        assertFalse(TinOre.rawBlock(item));
    }
}
