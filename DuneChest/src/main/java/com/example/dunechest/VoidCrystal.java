package com.example.dunechest;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Crafter;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

final class VoidCrystal implements Listener {
    private static final NamespacedKey VOID_CRYSTAL = new NamespacedKey("dunetekkit", "void_crystal");
    private static final NamespacedKey ITEM_ID = new NamespacedKey("dunerealms", "item");
    private static final NamespacedKey PREVIEW = new NamespacedKey("dunerealms", "preview_only");

    static void start(Plugin plugin) {
        var result = new ItemStack(Material.END_CRYSTAL);
        result.editMeta(meta -> {
            meta.displayName(Component.text("Void Crystal"));
            meta.getPersistentDataContainer().set(VOID_CRYSTAL, PersistentDataType.BYTE, (byte) 1);
        });
        var recipe = new ShapelessRecipe(VOID_CRYSTAL, result);
        recipe.addIngredient(Material.END_CRYSTAL);
        recipe.addIngredient(Material.ORANGE_DYE);
        if (!Bukkit.addRecipe(recipe)) throw new IllegalStateException("Could not register the Void Crystal recipe");
        Bukkit.getPluginManager().registerEvents(new VoidCrystal(), plugin);
    }

    private static boolean recipe(Recipe recipe) {
        return recipe instanceof Keyed keyed && VOID_CRYSTAL.equals(keyed.getKey());
    }

    private static boolean marked(ItemStack stack) {
        return stack != null && stack.hasItemMeta()
            && stack.getItemMeta().getPersistentDataContainer().has(VOID_CRYSTAL, PersistentDataType.BYTE);
    }

    private static boolean ingredients(ItemStack[] contents) {
        boolean crystal = false;
        boolean spice = false;
        for (var stack : contents) {
            if (stack == null || stack.isEmpty()) continue;
            if (stack.getType() == Material.END_CRYSTAL && !crystal && !marked(stack)) {
                crystal = true;
            } else if (stack.getType() == Material.ORANGE_DYE && !spice && stack.hasItemMeta()) {
                var tags = stack.getItemMeta().getPersistentDataContainer();
                if (tags.has(PREVIEW) || !"spice".equals(tags.get(ITEM_ID, PersistentDataType.STRING))) return false;
                spice = true;
            } else {
                return false;
            }
        }
        return crystal && spice;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void preview(PrepareItemCraftEvent event) {
        if (recipe(event.getRecipe()) && !ingredients(event.getInventory().getMatrix())) {
            event.getInventory().setResult(null);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void craft(CraftItemEvent event) {
        if (recipe(event.getRecipe()) && !ingredients(event.getInventory().getMatrix())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void automate(CrafterCraftEvent event) {
        if (recipe(event.getRecipe()) && (!(event.getBlock().getState() instanceof Crafter crafter)
            || !ingredients(crafter.getInventory().getContents()))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void place(EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof EnderCrystal crystal) || event.getPlayer() == null
            || event.getHand() == null || !marked(event.getPlayer().getInventory().getItem(event.getHand()))) return;
        crystal.getPersistentDataContainer().set(VOID_CRYSTAL, PersistentDataType.BYTE, (byte) 1);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void explode(ExplosionPrimeEvent event) {
        if (event.getEntity() instanceof EnderCrystal crystal
            && crystal.getPersistentDataContainer().has(VOID_CRYSTAL, PersistentDataType.BYTE)) {
            event.setRadius(event.getRadius() * 2);
        }
    }

    static void stop() { Bukkit.removeRecipe(VOID_CRYSTAL); }
}
