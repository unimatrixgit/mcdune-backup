package com.dunerealms.menus;

import org.bukkit.Material;
import org.bukkit.entity.Player;

/** 6 rows. Left half = your roster (2 x 4), right half = status. Right-click a member to clear the slot. */
final class WarMenu extends Menu {
    private static final int[] ROSTER = {10, 11, 19, 20, 28, 29, 37, 38};

    WarMenu(DuneMenusPlugin plugin, Player p, Menu parent) { super(plugin, p, parent); }
    String id() { return "war"; }
    Skin skin() { return Skin.WAR; }
    String title() { return "War Muster Room"; }
    String subtitle() { return "“Name your fighters. The banners are already raised.”"; }
    int rows() { return 6; }

    void draw() {
        var red = Ui.pane(Material.RED_STAINED_GLASS_PANE);
        var dark = Ui.pane(Material.BLACK_STAINED_GLASS_PANE);
        for (int i = 0; i < 54; i++) put(i, i % 9 <= 3 ? red : dark);
        back(45);
        load(backend().war(player), w -> {
            put(4, Ui.item(Material.RED_BANNER, "<red><b>" + w.title()));
            for (int i = 0; i < ROSTER.length; i++) {
                final int idx = i;
                String name = idx < w.roster().size() ? w.roster().get(idx) : null;
                boolean empty = name == null || name.isBlank();
                var seat = empty
                        ? Ui.item(Material.GRAY_DYE, "<gray>Slot " + (idx + 1) + " · empty", "<yellow>Click to choose someone")
                        : Ui.item(Material.PLAYER_HEAD, "<white>Slot " + (idx + 1) + " · " + name, "<yellow>Click to change", "<yellow>Right-click to clear");
                if (!w.editable()) { put(ROSTER[idx], seat); continue; }
                put(ROSTER[idx], seat, t -> {
                            if (!empty && t.isRightClick()) act(backend().warAssign(player, w, idx, null));
                            else go(new RosterPicker(plugin, player, this, idx, w));
                        });
            }
            put(16, Ui.item(Material.WRITABLE_BOOK, "<gold><b>Status", w.status().stream().map(s -> "<gray>" + s).toArray(String[]::new)));
            put(51, w.canLaunch() ? Ui.glow(Ui.item(Material.TNT, "<red><b>Launch war")) : Ui.item(Material.GRAY_DYE, "<gray>Launch not ready"),
                    t -> { if (w.canLaunch()) act(backend().warLaunch(player,w)); });
            if (w.editable()) put(47, Ui.item(Material.WRITABLE_BOOK, "<green><b>Save roster"), t -> act(backend().warSave(player,w)));
        });
        put(49, Ui.item(Material.CLOCK, "<gray>Refresh"), t -> redraw());
    }

    /** Pick a member for one roster slot. One click assigns and returns. */
    static final class RosterPicker extends Menu {
        private final int slot;
        private final Backend.War war;
        RosterPicker(DuneMenusPlugin plugin, Player p, Menu parent, int slot, Backend.War war) { super(plugin, p, parent); this.slot = slot; this.war = war; }
        String id() { return "war-picker"; }
        Skin skin() { return Skin.WAR; }
        String title() { return "Choose for slot " + (slot + 1); }
        int rows() { return 3; }
        void draw() {
            backdrop(Material.BLACK_STAINED_GLASS_PANE);
            back(22);
            load(backend().warCandidates(player,war), list -> {
                for (int i = 0; i < Math.min(18, list.size()); i++) {
                    var m = list.get(i);
                    put(i, Ui.head(m.id(), "<white>" + m.name(), "<gray>" + m.role(), "", "<yellow>Click to assign"),
                            t -> load(backend().warAssign(player, war, slot, m.id()), r -> { say(r); go(parent); }));
                }
            });
        }
    }
}
