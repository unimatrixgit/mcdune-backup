package com.dunerealms.menus;

import org.bukkit.Material;
import org.bukkit.entity.Player;

final class OrganisationChoiceMenu extends Menu {
    private final String kind;
    private int page;

    OrganisationChoiceMenu(DuneMenusPlugin plugin, Player player, Menu parent, String kind) {
        super(plugin, player, parent);
        this.kind = kind;
    }

    String id() { return kind + "-chooser"; }
    Skin skin() { return kind.equals("clan") ? Skin.CLAN : Skin.COMPANY; }
    String title() { return kind.equals("clan") ? "Your clans" : "Your companies"; }
    int rows() { return 6; }

    void draw() {
        backdrop(Material.BLACK_STAINED_GLASS_PANE);
        back(49);
        load(backend().organisations(player, kind), organisations -> {
            if (organisations.isEmpty()) {
                put(22, Ui.item(Material.BARRIER, "<gray>No current membership"));
                return;
            }
            if (organisations.size() == 1) {
                go(detail(organisations.getFirst().id(), parent));
                return;
            }
            page = Math.min(page, (organisations.size() - 1) / 45);
            int start = page * 45;
            for (int i = start; i < Math.min(start + 45, organisations.size()); i++) {
                var organisation = organisations.get(i);
                put(i - start, Ui.item(Material.PAPER, "<gold>" + organisation.name(), "<gray>" + organisation.role()),
                    click -> go(detail(organisation.id(), this)));
            }
            if (page > 0) put(45, Ui.item(Material.ARROW, "<gray>Previous"), click -> { page--; redraw(); });
            if (start + 45 < organisations.size())
                put(53, Ui.item(Material.ARROW, "<gray>Next"), click -> { page++; redraw(); });
        });
    }

    private Menu detail(String id, Menu back) {
        return kind.equals("clan") ? new ClanMenu(plugin, player, back, id) : new CompanyMenu(plugin, player, back, id);
    }
}
