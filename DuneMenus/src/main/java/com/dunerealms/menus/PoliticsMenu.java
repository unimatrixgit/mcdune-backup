package com.dunerealms.menus;

import org.bukkit.Material;
import org.bukkit.entity.Player;

/** 6 rows. A centre column of decisions, cost on its left, effect on its right. One click enacts. */
final class PoliticsMenu extends Menu {
    private static final int PER_PAGE = 4;
    private int page = 0;

    PoliticsMenu(DuneMenusPlugin plugin, Player p, Menu parent) { super(plugin, p, parent); }
    String id() { return "politics"; }
    Skin skin() { return Skin.POLITICS; }
    String title() { return "Decisions of Office"; }
    String subtitle() { return "“A decree is only words until someone enacts it.”"; }
    int rows() { return 6; }

    void draw() {
        backdrop(Material.BLACK_STAINED_GLASS_PANE);
        for (int r = 1; r <= 4; r++) { put(r * 9 + 3, Ui.pane(Material.PURPLE_STAINED_GLASS_PANE)); put(r * 9 + 5, Ui.pane(Material.PURPLE_STAINED_GLASS_PANE)); }
        put(4, Ui.item(Material.LECTERN, "<light_purple><b>Your office"));
        back(45);
        load(backend().decisions(player), list -> {
            int from = page * PER_PAGE;
            for (int i = 0; i < PER_PAGE && from + i < list.size(); i++) {
                var d = list.get(from + i);
                int r = i + 1;
                put(r * 9 + 2, Ui.item(Material.GOLD_NUGGET, "<gold>Cost", "<white>" + d.cost()));
                put(r * 9 + 6, Ui.item(Material.BOOK, "<aqua>Effect", "<white>" + d.effect()));
                if (d.allowed())
                    put(r * 9 + 4, Ui.glow(Ui.item(d.icon(), "<light_purple><b>" + d.title(), "<gray>Cost: <white>" + d.cost(),
                            "<gray>Effect: <white>" + d.effect(), "", "<yellow>Click to enact")), t -> act(backend().enact(player, d)));
                else
                    put(r * 9 + 4, Ui.item(Material.GRAY_DYE, "<gray>" + d.title(), "<red>Not available to you"));
            }
            if (list.isEmpty()) put(22, Ui.item(Material.PAPER, "<gray>No decisions available"));
            if (page > 0) put(48, Ui.item(Material.ARROW, "<gray>◀ Previous"), t -> { page--; redraw(); });
            if (from + PER_PAGE < list.size()) put(50, Ui.item(Material.ARROW, "<gray>Next ▶"), t -> { page++; redraw(); });
        });
    }
}
