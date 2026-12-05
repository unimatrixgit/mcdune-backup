package com.dunerealms.menus;

import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.entity.Player;

final class SavedItemMenu extends Menu {
    private final UUID design;
    private final int revision;

    SavedItemMenu(DuneMenusPlugin plugin, Player player, UUID design, int revision) {
        super(plugin, player, new HubMenu(plugin, player));
        this.design = design;
        this.revision = revision;
    }

    String id() { return "saved-item"; }
    Skin skin() { return Skin.GOLD; }
    String title() { return "Saved item preview"; }
    int rows() { return 3; }

    void draw() {
        backdrop(Material.BLACK_STAINED_GLASS_PANE);
        back(22);
        load(backend().savedItem(player, design, revision), item -> put(13, item));
    }
}
