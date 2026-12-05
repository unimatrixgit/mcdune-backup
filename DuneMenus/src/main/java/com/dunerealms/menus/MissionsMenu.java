package com.dunerealms.menus;

import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** 6 rows. Each mission is one row: icon, a 7-segment progress bar, one action button. */
final class MissionsMenu extends Menu {
    private static final int PER_PAGE = 4;
    private String filter = "ACTIVE";
    private int page = 0;

    MissionsMenu(DuneMenusPlugin plugin, Player p, Menu parent) { super(plugin, p, parent); }
    String id() { return "missions"; }
    Skin skin() { return Skin.QUEST; }
    String title() { return "Mission Journal"; }
    String subtitle() { return "“Every deed is written in the chronicle.”"; }
    int rows() { return 6; }

    private void tab(int slot, Material m, String label, String key) {
        var item = Ui.item(m, (filter.equals(key) ? "<green><b>" : "<gray>") + label);
        if (filter.equals(key)) Ui.glow(item);
        put(slot, item, t -> { filter = key; page = 0; redraw(); });
    }

    void draw() {
        backdrop(Material.BLACK_STAINED_GLASS_PANE);
        tab(1, Material.WRITABLE_BOOK, "In progress", "ACTIVE");
        tab(2, Material.COMPASS, "Available", "AVAILABLE");
        tab(3, Material.EMERALD, "Completed", "DONE");
        back(45);
        load(backend().missions(player), all -> {
            List<Backend.Mission> list = all.stream().filter(m -> m.state().equals(filter)).toList();
            int from = page * PER_PAGE;
            for (int i = 0; i < PER_PAGE && from + i < list.size(); i++) row(i + 1, list.get(from + i));
            if (list.isEmpty()) put(22, Ui.item(Material.PAPER, "<gray>Nothing here yet"));
            if (page > 0) put(48, Ui.item(Material.ARROW, "<gray>◀ Previous"), t -> { page--; redraw(); });
            if (from + PER_PAGE < list.size()) put(50, Ui.item(Material.ARROW, "<gray>Next ▶"), t -> { page++; redraw(); });
        });
    }

    private void row(int r, Backend.Mission m) {
        int base = r * 9;
        put(base, Ui.item(m.icon(), "<white><b>" + m.title(), "<gray>" + m.summary(), "<gray>Progress: <white>" + m.percent() + "%"));
        int filled = Math.round(m.percent() * 7 / 100f);
        for (int i = 0; i < 7; i++)
            put(base + 1 + i, Ui.pane(i < filled ? Material.LIME_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE));
        if (m.claimable())
            put(base + 8, Ui.glow(Ui.item(Material.EMERALD, "<green><b>Claim reward</b> <gray>· " + m.title())), t -> act(backend().missionAction(player, m, true)));
        else if (m.turnIn() != null) {
            var turnIn = m.turnIn();
            String items = (turnIn.quantity() > 0 ? turnIn.quantity() + " " : "") + turnIn.label();
            put(base + 8, Ui.item(Material.CHEST, "<gold>Surrender " + items,
                    "<gray>Visit " + turnIn.role().replace('_', ' ')), click -> act(backend().missionTurnIn(player, m)));
        } else if (m.state().equals("AVAILABLE"))
            put(base + 8, Ui.item(Material.LIME_DYE, "<green><b>Start</b> <gray>· " + m.title()), t -> act(backend().missionAction(player, m, false)));
        else if (m.state().equals("DONE"))
            put(base + 8, Ui.item(Material.GREEN_STAINED_GLASS_PANE, "<green>Done"));
        else
            put(base + 8, Ui.item(Material.GRAY_DYE, "<gray>In progress"));
    }
}
