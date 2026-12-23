package com.example.dunenpc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;

class SmugglerCoverTest {
    @Test void bonusGrowsTwoPercentPerRunAndCapsAtTen() {
        assertEquals(0, SmugglerCover.bonusPercent(0));
        assertEquals(4, SmugglerCover.bonusPercent(2));
        assertEquals(10, SmugglerCover.bonusPercent(5));
        assertEquals(10, SmugglerCover.bonusPercent(50));
        assertEquals(0, SmugglerCover.bonusPercent(-3));
    }
    @Test void coverTimeGrowsTenSecondsPerRunAndCapsAt120() {
        assertEquals(180, SmugglerCover.durationSeconds(180, 0));
        assertEquals(230, SmugglerCover.durationSeconds(180, 5));
        assertEquals(300, SmugglerCover.durationSeconds(180, 99));
        assertEquals(10, SmugglerCover.durationSeconds(0, 0));
    }

    @Test void recipeRequiresUnlockAndEachExactTaggedIngredient() {
        Player player = mock(Player.class);
        ItemStack module = tagged(Material.EGG, "jerboa_egg");
        ItemStack spice = tagged(Material.ORANGE_DYE, "smuggled_spice");
        ItemStack paste = tagged(Material.CLAY_BALL, "jerboa_hide_paste");
        ItemStack[] genuine = {module, spice, paste, null};
        assertFalse(SmugglerCover.canCraft(player, genuine));
        when(player.hasDiscoveredRecipe(SmugglerCover.RECIPE)).thenReturn(true);
        assertTrue(SmugglerCover.canCraft(player, genuine));
        assertFalse(SmugglerCover.canCraft(player, new ItemStack[] {tagged(Material.EGG, null), spice, paste}));
        assertFalse(SmugglerCover.canCraft(player, new ItemStack[] {module, spice, paste, paste}));
        assertFalse(SmugglerCover.canCraft(player, new ItemStack[] {module, spice, tagged(Material.LEATHER, "jerboa_leather")}));
    }

    private static ItemStack tagged(Material material, String id) {
        ItemStack stack = mock(ItemStack.class);
        ItemMeta meta = mock(ItemMeta.class);
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(stack.getType()).thenReturn(material);
        when(stack.hasItemMeta()).thenReturn(true);
        when(stack.getItemMeta()).thenReturn(meta);
        when(meta.getPersistentDataContainer()).thenReturn(data);
        when(data.get(new NamespacedKey("executableitems", "ei-id"), PersistentDataType.STRING)).thenReturn(id);
        return stack;
    }
}
