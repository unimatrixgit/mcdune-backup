package com.dunerealms.menus;

import org.bukkit.Material;
import org.bukkit.entity.Player;

/** 3 rows. A single pipeline: your spice, the Guild, a smuggler, and the purse. */
final class SpiceMenu extends Menu {
    SpiceMenu(DuneMenusPlugin plugin, Player p, Menu parent) { super(plugin, p, parent); }
    String id() { return "spice"; }
    Skin skin() { return Skin.SPICE; }
    String title() { return "Arrakis · The Spice Trade"; }
    String subtitle() { return "“The spice flows, and fortunes flow with it.”"; }
    int rows() { return 3; }

    void draw() {
        backdrop(Material.BLACK_STAINED_GLASS_PANE);
        for (int s : new int[]{11, 13, 15}) put(s, Ui.pane(Material.ORANGE_STAINED_GLASS_PANE));
        back(18);
        load(backend().spice(player), s -> {
            put(10, Ui.item(Material.BLAZE_POWDER, Math.max(1, s.carried()), "<gold><b>Your spice", "<white>" + s.carried() + " Melange"));
            put(12, Ui.item(Material.GOLD_INGOT, "<gold><b>Sell through the Guild",
                    "<gray>Eligible units: " + s.guildCount(),
                    "", s.guildEnabled() ? "<yellow>Click to sell all" : "<gray>Unavailable"), t -> { if (s.guildEnabled()) act(backend().sellSpice(player, "guild", s.guildCount())); });
            put(14, Ui.item(Material.SPYGLASS, "<red><b>Sell through a smuggler",
                    "<gray>Eligible units: " + s.smugglerCount(),
                    "", s.smugglerEnabled() ? "<yellow>Click to sell all" : "<gray>Unavailable"), t -> { if (s.smugglerEnabled()) act(backend().sellSpice(player, "smuggler", s.smugglerCount())); });
            var collect = Ui.item(Material.CHEST, "<green><b>Collect payments", "<gray>Pending payments: <gold>" + s.pendingCount());
            put(16, s.pendingCount() > 0 ? Ui.glow(collect) : collect, t -> act(backend().collectSpice(player)));
        });
    }
}
