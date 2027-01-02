package com.dunerealms.gui;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.plugin.java.JavaPlugin;

final class CookbookCatalog {
    private static final List<String> ROMAN = List.of("0", "I", "II", "III", "IV", "V");

    record Recipe(String id, String name, Material material, int mark, String quality, String ingredients, String details) {
        NamespacedKey key() {
            if (id.equals("spice_tender")) return new NamespacedKey("minecarttrains", "fuel_cart");
            if (id.equals("stone_burner")) return new NamespacedKey("dunerealms", id);
            if (id.equals("spice_coal")) return new NamespacedKey("dunerealms", id);
            return new NamespacedKey("dunerealms", "spice_cooker_" + material.name().toLowerCase(Locale.ROOT));
        }
        String grade() { return quality + " Â· MK " + ROMAN.get(mark); }
    }

    private CookbookCatalog() {}

    static List<Recipe> load(JavaPlugin plugin) {
        try (var source = plugin.getResource("spice-crafting.json")) {
            if (source == null) throw new IllegalStateException("Cookbook resource missing");
            var records = JsonParser.parseReader(new InputStreamReader(source, StandardCharsets.UTF_8)).getAsJsonArray();
            List<Recipe> recipes = new ArrayList<>();
            for (var entry : records) {
                var row = entry.getAsJsonObject();
                String quality = row.get("quality").getAsString();
                quality = quality.substring(0, 1).toUpperCase(Locale.ROOT) + quality.substring(1);
                int mark = row.get("mark").getAsInt();
                if (mark < 0 || mark >= ROMAN.size()) throw new IllegalStateException("Unsupported Cookbook mark");
                recipes.add(new Recipe(row.get("id").getAsString(), row.get("name").getAsString(),
                    Material.valueOf(row.get("material").getAsString()), mark, quality.replace('_', ' '),
                    row.get("ingredients").getAsString(), row.get("details").getAsString()));
            }
            return List.copyOf(recipes);
        } catch (Exception failure) {
            plugin.getLogger().warning("Spice Cookbook could not load: " + failure.getClass().getSimpleName());
            return List.of();
        }
    }
}
