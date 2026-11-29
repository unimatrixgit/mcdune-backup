package com.dunerealms.menus;

import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Heads only, no decoration noise. Shared by clan and company. */
final class MembersMenu extends Menu {
    private final String kind;
    private final String organisationId;
    MembersMenu(DuneMenusPlugin plugin, Player p, Menu parent, String kind, String organisationId) { super(plugin, p, parent); this.kind = kind; this.organisationId = organisationId; }
    String id() { return "members"; }
    Skin skin() { return kind.equals("clan") ? Skin.CLAN : Skin.COMPANY; }
    String title() { return "Members"; }
    int rows() { return 6; }

    void draw() {
        backdrop(Material.BLACK_STAINED_GLASS_PANE);
        back(49);
        load(backend().members(player, kind, organisationId), list -> {
            for (int i = 0; i < Math.min(45, list.size()); i++) {
                var m = list.get(i);
                put(i, Ui.head(m.id(), "<white>" + m.name(), "<gray>" + m.role()));
            }
        });
    }
}
