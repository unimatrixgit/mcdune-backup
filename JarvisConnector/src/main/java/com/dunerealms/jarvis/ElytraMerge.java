package com.dunerealms.jarvis;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;

final class ElytraMerge {
    private static final NamespacedKey PREVIEW = new NamespacedKey("dunerealms", "preview_only");

    static ItemStack result(ItemStack chestplate, ItemStack wings) {
        if (chestplate == null || chestplate.getAmount() != 1
                || !isChestplate(chestplate.getType()) || !genuine(wings)
                || wings.getType() != Material.ELYTRA || !genuine(chestplate)) return null;
        ItemStack output = chestplate.clone();
        var meta = output.getItemMeta();
        if (meta.isGlider()) return null;
        meta.setGlider(true);
        return output.setItemMeta(meta) ? output : null;
    }

    private static boolean genuine(ItemStack item) {
        return item != null && !item.isEmpty()
                && !item.getItemMeta().getPersistentDataContainer().has(PREVIEW);
    }

    private static boolean isChestplate(Material material) {
        return switch (material) {
            case LEATHER_CHESTPLATE, CHAINMAIL_CHESTPLATE,
                    IRON_CHESTPLATE, GOLDEN_CHESTPLATE, DIAMOND_CHESTPLATE,
                    NETHERITE_CHESTPLATE -> true;
            default -> material.name().equals("COPPER_CHESTPLATE");
        };
    }
}
