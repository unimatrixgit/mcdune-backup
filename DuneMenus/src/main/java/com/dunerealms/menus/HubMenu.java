package com.dunerealms.menus;

import org.bukkit.Material;
import org.bukkit.entity.Player;

/** 4 rows. The House crest on top, two rows of doors, and the Postbank and ATM at the bottom. */
final class HubMenu extends Menu {
    HubMenu(DuneMenusPlugin plugin, Player p) { super(plugin, p, null); }
    String id() { return "hub"; }
    Skin skin() { return Skin.GOLD; }
    String title() { return "Dune Realms"; }
    String subtitle() { return "“The caravan endures. Where will you lead it?”"; }
    int rows() { return 4; }

    private void door(int slot, Material m, String name, String sub, String menu) {
        put(slot, Ui.item(m, name, "<gray>" + sub), t -> go(plugin.create(menu, player, this)));
    }

    void draw() {
        backdrop(Material.BLACK_STAINED_GLASS_PANE);
        for (int i = 0; i < 9; i += 2) put(i, Ui.pane(Material.CYAN_STAINED_GLASS_PANE));      // holo strip
        door(4, Material.WHITE_BANNER, "<#eed49a><b>Your House", "Allegiance and your Mentat", "house");
        put(8, Ui.item(Material.TOTEM_OF_UNDYING, "<red><b>Emergency rescue", "<gray>Instant teleport and heal · 1,000 DM · 24 hours"),
                click -> {
                    end();
                    if (!player.performCommand("duneess:rescue")) player.sendMessage("Emergency rescue is temporarily unavailable.");
                });
        door(10, Material.COMPASS, "<#7fd6e8><b>Travel", "Imperial Guild passage", "travel");
        door(12, Material.EMERALD, "<#f2c94c><b>Exchange", "Buy and sell", "exchange");
        door(14, Material.WRITABLE_BOOK, "<#9fc27a><b>Missions", "Your journal", "missions");
        door(16, Material.ANVIL, "<#7fb2d9><b>Equipment", "Refit your gear", "equipment");
        door(19, Material.GREEN_BANNER, "<#4fbf8a><b>Clan", "Your people", "clan");
        door(21, Material.COPPER_BLOCK, "<#5cc8d6><b>Company", "Your business", "company");
        door(23, Material.LECTERN, "<#b07ce8><b>Politics", "Decisions of your office", "politics");
        door(25, Material.BLAZE_POWDER, "<#e07b2e><b>Spice", "Sell and collect", "spice");
        door(28, Material.PLAYER_HEAD, "<#eed49a><b>Your Mentat", "House briefing and missions", "mentat");
        door(29, Material.GOLD_BLOCK, "<#f2c94c><b>Imperial Postbank", "Your account", "bank");
        door(31, Material.BOOK, "<#eed49a><b>Item lore archive", "Preview issued item cards", "lore");
        door(33, Material.LIGHTNING_ROD, "<#7fd6e8><b>ATM", "Quick deposit and withdrawal", "atm");
    }
}
