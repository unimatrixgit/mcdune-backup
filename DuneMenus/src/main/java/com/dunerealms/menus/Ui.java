package com.dunerealms.menus;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

final class Ui {
    private Ui() {}
    private static final MiniMessage MM = MiniMessage.miniMessage();

    static Component text(String s) { return MM.deserialize(s).decoration(TextDecoration.ITALIC, false); }
    static String dm(long minor) { return BigDecimal.valueOf(minor, 2).toPlainString() + " DM"; }

    private static void style(ItemMeta m, String name, String... lore) {
        m.displayName(text(name));
        if (lore.length > 0) m.lore(Arrays.stream(lore).map(Ui::text).toList());
        m.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
    }

    static ItemStack item(Material m, String name, String... lore) { return item(m, 1, name, lore); }

    static ItemStack item(Material m, int amount, String name, String... lore) {
        var s = new ItemStack(m, Math.max(1, Math.min(64, amount)));
        var meta = s.getItemMeta();
        style(meta, name, lore);
        s.setItemMeta(meta);
        return s;
    }

    static ItemStack glow(ItemStack s) {
        var meta = s.getItemMeta();
        meta.setEnchantmentGlintOverride(true);
        s.setItemMeta(meta);
        return s;
    }

    static ItemStack pane(Material m) {
        var s = new ItemStack(m);
        var meta = s.getItemMeta();
        meta.displayName(Component.empty());
        meta.setHideTooltip(true);
        s.setItemMeta(meta);
        return s;
    }

    static ItemStack head(UUID id, String name, String... lore) {
        var s = new ItemStack(Material.PLAYER_HEAD);
        var meta = (SkullMeta) s.getItemMeta();
        meta.setOwningPlayer(Bukkit.getOfflinePlayer(id));
        style(meta, name, lore);
        s.setItemMeta(meta);
        return s;
    }
}
