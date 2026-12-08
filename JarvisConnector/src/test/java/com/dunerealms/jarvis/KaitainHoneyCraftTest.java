package com.dunerealms.jarvis;

import java.util.List;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class KaitainHoneyCraftTest {
    @Test
    void sugarSubstitutionRequiresAnAuthenticPrototypeInTheKaitainOverworld() {
        var choice = mock(RecipeChoice.class);
        when(choice.test(any(ItemStack.class))).thenReturn(true);
        var ingredient = new RegionalFoodStations.Ingredient(choice, null, null, true);
        var recipe = new RegionalFoodStations.Production(
            NamespacedKey.minecraft("honey_test"), "kaitain", RegionalFoodStations.Station.CRAFTING,
            List.of(ingredient), mock(ItemStack.class), 0);
        var sugar = item(Material.SUGAR, null, null, false);
        var honey = item(Material.HONEY_BOTTLE, "kaitain_honey", "kaitain", false);
        assertTrue(RegionalFoodStations.permitted(recipe, world("kaitain", World.Environment.NORMAL), new ItemStack[]{sugar}));
        assertTrue(RegionalFoodStations.permitted(recipe, world("kaitain", World.Environment.NORMAL), new ItemStack[]{honey}));
        assertFalse(RegionalFoodStations.permitted(recipe, world("caladan", World.Environment.NORMAL), new ItemStack[]{honey}));
        assertFalse(RegionalFoodStations.permitted(recipe, world("kaitain", World.Environment.NETHER), new ItemStack[]{honey}));
        assertFalse(ingredient.matches(item(Material.HONEY_BOTTLE, null, "kaitain", false)));
        assertFalse(ingredient.matches(item(Material.HONEY_BOTTLE, "kaitain_honey", "caladan", false)));
        assertFalse(ingredient.matches(item(Material.HONEY_BOTTLE, "kaitain_honey", "kaitain", true)));
        when(choice.test(honey)).thenReturn(false);
        assertFalse(ingredient.matches(honey));
    }

    @Test
    void explicitHoneyIngredientNeverAcceptsSugar() {
        var choice = mock(RecipeChoice.class);
        when(choice.test(any(ItemStack.class))).thenReturn(true);
        var ingredient = new RegionalFoodStations.Ingredient(choice, "kaitain_honey", null);
        assertTrue(ingredient.matches(item(Material.HONEY_BOTTLE, "kaitain_honey", "kaitain", false)));
        assertFalse(ingredient.matches(item(Material.SUGAR, null, null, false)));
    }

    private static World world(String name, World.Environment environment) {
        var world = mock(World.class);
        when(world.getName()).thenReturn(name);
        when(world.getEnvironment()).thenReturn(environment);
        return world;
    }

    private static ItemStack item(Material material, String id, String origin, boolean preview) {
        var item = mock(ItemStack.class);
        var meta = mock(ItemMeta.class);
        var tags = mock(PersistentDataContainer.class);
        when(item.getType()).thenReturn(material);
        when(item.hasItemMeta()).thenReturn(true);
        when(item.getItemMeta()).thenReturn(meta);
        when(meta.getPersistentDataContainer()).thenReturn(tags);
        when(tags.get(RegionalFoodItem.ENGINE_ID, PersistentDataType.STRING)).thenReturn(id);
        when(tags.get(ItemOrigin.WORLD, PersistentDataType.STRING)).thenReturn(origin);
        when(tags.has(new NamespacedKey("dunerealms", "preview_only"))).thenReturn(preview);
        return item;
    }
}
