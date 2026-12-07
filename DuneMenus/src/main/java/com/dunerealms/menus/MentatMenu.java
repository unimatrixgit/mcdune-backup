package com.dunerealms.menus;

import org.bukkit.Material;
import org.bukkit.entity.Player;

final class MentatMenu extends Menu {
    MentatMenu(DuneMenusPlugin plugin, Player player, Menu parent) { super(plugin, player, parent); }

    String id() { return "mentat"; }
    Skin skin() { return Skin.HOUSE; }
    String title() { return "Your Mentat"; }
    int rows() { return 3; }

    void draw() {
        backdrop(Material.BLACK_STAINED_GLASS_PANE);
        back(18);
        load(backend().mentat(player), name -> {
            if (name.isBlank()) {
                put(13, Ui.item(Material.WHITE_BANNER, "<gold>Choose your House"), click -> go(new HouseMenu(plugin, player, this)));
                return;
            }
            put(13, Ui.item(Material.PLAYER_HEAD, "<gold>"+name));
            put(11, Ui.item(Material.WRITABLE_BOOK, "<gold>Mission journal"), click -> go(new MissionsMenu(plugin, player, this)));
            put(15, Ui.item(Material.COMPASS, "<gold>Spacing Guild"), click -> go(new TravelMenu(plugin, player, this)));
        });
    }
}
