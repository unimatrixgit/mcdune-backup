package com.dunerealms.menus;

import org.bukkit.Material;
import org.bukkit.entity.Player;

/** 6 rows. The crest in the middle, a plus-shaped spine of duties, and four diagonal spokes. */
final class ClanMenu extends Menu {
    ClanMenu(DuneMenusPlugin plugin, Player p, Menu parent, String organisationId) { super(plugin, p, parent); this.organisationId = organisationId; }
    String id() { return "clan"; }
    Skin skin() { return Skin.CLAN; }
    String title() { return "House & Clan · Hearth"; }
    String subtitle() { return "“A House is only as strong as its people.”"; }
    int rows() { return 6; }
    private Backend.Org shown;
    private final String organisationId;

    private void spoke(int slot, Material m, String name, String sub, String action) {
        put(slot, Ui.item(m, name, "<gray>" + sub), t -> act(backend().orgAction(player, "clan", action, shown)));
    }

    void draw() {
        backdrop(Material.BLACK_STAINED_GLASS_PANE);
        for (int s : new int[]{13, 21, 23, 31}) put(s, Ui.pane(Material.GREEN_STAINED_GLASS_PANE));
        back(45);
        put(43, Ui.item(Material.MAP, "<gold>Estate services", "<gray>Claims, Home Block and deployment controls"), t -> { end(); plugin.organisationServices(player,"clan",organisationId); });
        put(22, Ui.item(Material.WHITE_BANNER, "<green><b>Your clan", "<gray>Loading…"));
        load(backend().org(player, "clan", organisationId), o -> {
            shown = o;
            put(22, Ui.glow(Ui.item(Material.WHITE_BANNER, "<green><b>" + o.name(),
                "<gray>Role: <white>" + o.role(), "<gray>Members: <white>" + o.members(), "<gray>Vault: <gold>" + (o.vaultMinor() == null ? "Unavailable" : Ui.dm(o.vaultMinor())))));
        });
        put(4, Ui.item(Material.PLAYER_HEAD, "<green>Members", "<gray>Your roster"), t -> go(new MembersMenu(plugin, player, this, "clan", organisationId)));
        spoke(40, Material.RED_BED, "<green>Clan home", "Teleport to base", "home");
        spoke(20, Material.FILLED_MAP, "<gold>Territory", "Claims and borders", "claims");
        spoke(24, Material.ENDER_CHEST, "<gold>Vault", "Shared funds", "vault");
        spoke(11, Material.LEAD, "<aqua>Allies", "Friendly clans", "allies");
        spoke(15, Material.DIAMOND_SWORD, "<red>Wars", "Active conflicts", "wars");
        put(29, Ui.item(Material.IRON_SWORD, "<red>War muster", "<gray>Set your team"), t -> go(new WarMenu(plugin, player, this)));
        spoke(37, Material.BOOK, "<green>Message of the day", "Read your clan message", "motd");
        spoke(33, Material.WRITABLE_BOOK, "<green>Invite", "Bring someone in", "invite");
    }
}
