package com.example.dunechest;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;

/** Ordinary material names remain compatible with saved hoppers. Freight uses its catalogue model. */
final class HopperFilter {
    private static final String PREFIX = "freight/";
    private HopperFilter() {}

    static String key(ItemStack item) {
        if (!GuildFreight.isBox(item)) return item.getType().name();
        // Pack writes the catalogue ID into the model. Avoid decoding the cargo on each tick.
        String model = modelKey(item);
        if (model != null) return model;
        ItemStack cargo = GuildFreight.unpack(item);
        String id = cargo == null ? null : GuildFreight.freightKey(cargo);
        return id == null ? "freight/invalid" : PREFIX + id.replace(':', '/');
    }

    private static String modelKey(ItemStack item) {
        var model = item.getItemMeta().getItemModel();
        return model != null && model.getNamespace().equals("dunerealms")
            && model.getKey().startsWith(PREFIX) ? model.getKey() : null;
    }

    static boolean accepts(boolean whitelist, List<String> filters, ItemStack item) {
        return filters.isEmpty() || whitelist == filters.contains(key(item));
    }

    record Snapshot(boolean whitelist, List<String> entries) {
        Snapshot { entries = List.copyOf(entries); }
        boolean fits(int tier) { return entries.size() <= capacity(tier); }
        String encode() { return (whitelist ? "+" : "-") + String.join(",", entries); }
        static Snapshot decode(String text) {
            return decode(text, id -> GuildFreight.label(id) != null);
        }
        static Snapshot decode(String text, java.util.function.Predicate<String> known) {
            if (text == null || text.isEmpty() || text.length() > 4096 ||
                    (text.charAt(0) != '+' && text.charAt(0) != '-')) return null;
            var entries = new java.util.ArrayList<String>();
            if (text.length() > 1) for (String id : text.substring(1).split(",", -1)) {
                if (id.isEmpty()) return null;
                int before = entries.size();
                if (id.startsWith(PREFIX) && !known.test(id.substring(PREFIX.length()).replaceFirst("/", ":")))
                    return null;
                restore(entries, id, 3);
                if (entries.size() != before + 1) return null;
            }
            return new Snapshot(text.charAt(0) == '+', entries);
        }
    }

    static int capacity(int tier) {
        return switch (tier) { case 2 -> 12; case 3 -> 16; default -> 6; };
    }

    static int menuSize(int tier) {
        return ((capacity(tier) + 3 + 8) / 9) * 9;
    }

    static void restore(List<String> filters, String value, int tier) {
        if (filters.size() >= capacity(tier)) return;
        if (!value.startsWith(PREFIX)) {
            Material material = Material.matchMaterial(value);
            if (material == null || material.isAir() || !material.isItem()) return;
            value = material.name();
        } else if (!value.matches("freight/[a-z0-9_./-]+")) return;
        if (!filters.contains(value)) filters.add(value);
    }

    // Ghost items never contain redeemable freight or any player metadata.
    static ItemStack icon(String key) {
        if (!key.startsWith(PREFIX)) return new ItemStack(Material.valueOf(key));
        String id = key.substring(PREFIX.length()).replaceFirst("/", ":");
        String label = GuildFreight.label(id);
        var icon = new ItemStack(Material.BARREL);
        icon.editMeta(meta -> {
            meta.setItemModel(new NamespacedKey("dunerealms", key));
            meta.displayName(Component.text(label == null ? id : label + " × " + GuildFreight.capacity(id), NamedTextColor.GOLD));
        });
        return icon;
    }

    static String iconKey(ItemStack icon) {
        String model = icon.getType() == Material.BARREL && icon.hasItemMeta() ? modelKey(icon) : null;
        return model == null ? icon.getType().name() : model;
    }
}
