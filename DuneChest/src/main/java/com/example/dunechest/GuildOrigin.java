package com.example.dunechest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/** Match Jarvis origin labels without replacing other data or opening nested inventories. */
final class GuildOrigin {
    private static final NamespacedKey ORIGIN = new NamespacedKey("dunerealms","origin_world");
    private static final NamespacedKey PREVIEW = new NamespacedKey("dunerealms","preview_only");
    static final Map<String,String> LABELS = Map.of(
        "caladan","Caladan", "arrakis","Arrakis", "kaitain","Kaitain",
        "salusa_secundus","Salusa Secundus", "giedi_prime","Giedi Prime · Harkonnen",
        "giedi_prime_nether","Giedi Prime · Nether", "sigma_draconis_iv","Sigma Draconis IV",
        "sigma_draconis_iv_the_end","Sigma Draconis IV · The End");

    static List<Component> update(List<Component> lore, String label) {
        var lines = new ArrayList<Component>();
        boolean dutch = false;
        for (var line : lore) {
            String text = PlainTextComponentSerializer.plainText().serialize(line);
            if (text.startsWith("Herkomstwereld: ")) dutch = true;
            else if (!text.startsWith("Origin world: ")) lines.add(line);
        }
        lines.add(Component.text(dutch ? "Herkomstwereld: " : "Origin world: ", TextColor.color(0xE5B95E))
            .append(Component.text(label, TextColor.color(0xEAE3CC))).decoration(TextDecoration.ITALIC,false));
        return lines;
    }

    static ItemStack stamp(ItemStack input, String world) {
        if (input == null || input.isEmpty() || world == null || !LABELS.containsKey(world)) return null;
        var copy = input.clone();
        var meta = copy.getItemMeta();
        if (meta == null) return null;
        var tags = meta.getPersistentDataContainer();
        if (tags.has(PREVIEW)) return null;
        tags.set(ORIGIN, PersistentDataType.STRING, world);
        meta.lore(update(meta.hasLore() ? meta.lore() : List.of(), LABELS.get(world)));
        return copy.setItemMeta(meta) ? copy : null;
    }
}
