package com.dunerealms.jarvis;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.persistence.PersistentDataType;

/**
 * Rechargeable Power Cell: salt, water and copper. Put it in a BatBox's top slot and the box fills it from its stored power;
 * a charged cell then fuels an ornithopter anywhere. The charge lives on the item, so cells survive trading and storage.
 */
final class PowerCells {
    static final String ID = "flight_power_cell";
    static final NamespacedKey CHARGE = new NamespacedKey("dunerealms", "power_cell_charge");
    private static final NamespacedKey ENGINE = new NamespacedKey("executableitems", "ei-id");
    /** Two Alchemical Coals' worth of power. */
    static final int CAPACITY = 2 * ExtraFuels.ALCHEMICAL_TICKS;
    /** Units moved from the box into the cell on each BatBox visit. */
    static final int RATE = Math.max(1, ExtraFuels.ALCHEMICAL_TICKS / 100);

    private PowerCells() {}

    static ItemStack item(int charge) {
        var item = new ItemStack(Material.OMINOUS_TRIAL_KEY);
        item.editMeta(meta -> {
            meta.displayName(Component.text("Flight Power Cell", NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false));
            meta.setItemModel(new NamespacedKey("dunerealms", "tin/power_cell"));
            var data = meta.getPersistentDataContainer();
            data.set(ENGINE, PersistentDataType.STRING, ID);
            data.set(CHARGE, PersistentDataType.INTEGER, Math.max(0, Math.min(CAPACITY, charge)));
            data.set(ItemMetadataOverlay.QUALITY, PersistentDataType.STRING, "rare");
            data.set(ItemMetadataOverlay.MARK, PersistentDataType.STRING, "6");
            data.set(ItemMetadataOverlay.CLASS, PersistentDataType.STRING, "resource");
            data.set(ItemMetadataOverlay.POLICY, PersistentDataType.STRING, ItemMetadataPolicy.VERSION);
            meta.lore(lore(charge));
        });
        return item;
    }

    static List<Component> lore(int charge) {
        return List.of(
            Component.text("RARE | MK VI", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
            Component.text("Charge: " + percent(charge) + "%", charge > 0 ? NamedTextColor.AQUA : NamedTextColor.DARK_GRAY).decoration(TextDecoration.ITALIC, false),
            Component.text("Charge it in a BatBox's top slot.", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, true));
    }

    static int percent(int charge) { return Math.max(0, Math.min(100, (int) Math.round(charge * 100.0 / CAPACITY))); }

    static boolean isCell(ItemStack item) {
        return item != null && !item.isEmpty() && item.getType() == Material.OMINOUS_TRIAL_KEY && item.hasItemMeta()
            && ID.equals(item.getItemMeta().getPersistentDataContainer().get(ENGINE, PersistentDataType.STRING));
    }

    static int charge(ItemStack item) {
        return isCell(item) ? item.getItemMeta().getPersistentDataContainer().getOrDefault(CHARGE, PersistentDataType.INTEGER, 0) : 0;
    }

    /** How much a cell and a box can exchange this visit. Pure, so it can be tested. */
    static int transfer(int boxStored, int cellCharge) {
        return Math.max(0, Math.min(Math.min(RATE, boxStored), CAPACITY - cellCharge));
    }

    static void setCharge(ItemStack cell, int charge) {
        cell.editMeta(meta -> {
            meta.getPersistentDataContainer().set(CHARGE, PersistentDataType.INTEGER, Math.max(0, Math.min(CAPACITY, charge)));
            meta.lore(lore(charge));
        });
    }

    /** Ornithopter seconds in a given charge: one Alchemical Coal's worth is one fuel item. */
    static int seconds(int charge) {
        return (int) ((long) charge * Ornithopters.FUEL_PER_ITEM / ExtraFuels.ALCHEMICAL_TICKS);
    }

    static void registerRecipe(RegionalCooking cooking) {
        if (cooking.product("sea_salt") == null) return;
        var recipe = new ShapedRecipe(new NamespacedKey("dunerealms", ID), item(0));
        recipe.shape(" C ", "SWS", " C ");
        recipe.setIngredient('C', Material.COPPER_INGOT);
        recipe.setIngredient('S', new RecipeChoice.ExactChoice(FoodWorkshops.variants(cooking, "sea_salt")));
        recipe.setIngredient('W', Material.WATER_BUCKET);
        Bukkit.removeRecipe(recipe.getKey());
        Bukkit.addRecipe(recipe);
    }
}
