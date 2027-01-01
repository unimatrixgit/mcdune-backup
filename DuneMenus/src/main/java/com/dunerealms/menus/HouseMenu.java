package com.dunerealms.menus;

import org.bukkit.Material;
import org.bukkit.entity.Player;

/** 3 rows. Five Houses arranged as a pentagon. One click declares allegiance. */
final class HouseMenu extends Menu {
    private static final int[] DAIS = {4, 11, 15, 20, 24};

    HouseMenu(DuneMenusPlugin plugin, Player p, Menu parent) { super(plugin, p, parent); }
    String id() { return "house"; }
    Skin skin() { return Skin.HOUSE; }
    String title() { return "Choose your House"; }
    String subtitle() { return "“Every story begins with a banner.”"; }
    int rows() { return 3; }

    void draw() {
        backdrop(Material.BLACK_STAINED_GLASS_PANE);
        back(18);
        load(backend().houses(player), houses -> {
            for (int i = 0; i < Math.min(DAIS.length, houses.size()); i++) {
                var h = houses.get(i);
                put(DAIS[i], Ui.item(h.banner(), "<#eed49a><b>" + h.name(), "<gray>" + h.motto(), "", "<yellow>Click to join"),
                        t -> load(backend().chooseHouse(player, h), r -> { say(r); end(); }));
            }
        });
    }
}
