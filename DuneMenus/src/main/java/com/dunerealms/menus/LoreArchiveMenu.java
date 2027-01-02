package com.dunerealms.menus;

import org.bukkit.Material;
import org.bukkit.entity.Player;

final class LoreArchiveMenu extends Menu {
    LoreArchiveMenu(DuneMenusPlugin plugin, Player player, Menu parent) { super(plugin, player, parent); }

    String id() { return "lore"; }
    Skin skin() { return Skin.GOLD; }
    String title() { return "Item lore archive"; }
    int rows() { return 3; }

    void draw() {
        backdrop(Material.BLACK_STAINED_GLASS_PANE);
        back(22);
        var samples = backend().loreArchive();
        if (samples.isEmpty()) put(13, Ui.item(Material.BARRIER, "<red>Item previews are temporarily unavailable"));
        for (int i = 0; i < samples.size() && i < 9; i++) put(9 + i, samples.get(i));
    }
}
