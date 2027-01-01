package com.dunerealms.menus;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** 6 rows. Online players on top; amount chips and a live tax preview below. Clicking a person sends at once. */
final class TransferMenu extends Menu {
    private long amount;

    TransferMenu(DuneMenusPlugin plugin, Player p, Menu parent, long startMinor) { super(plugin, p, parent); this.amount = Math.max(100, startMinor); }
    String id() { return "transfer"; }
    Skin skin() { return Skin.GOLD; }
    String title() { return "Rihla · Send money"; }
    String subtitle() { return "Set the amount, then click the person to send to."; }
    int rows() { return 6; }

    private void chip(int slot, long delta) {
        boolean up = delta > 0;
        put(slot, Ui.item(up ? Material.LIME_DYE : Material.RED_DYE, (up ? "<green>+" : "<red>−") + Ui.dm(Math.abs(delta))),
                t -> { amount = Math.max(100, amount + delta); redraw(); });
    }

    void draw() {
        backdrop(Material.BLACK_STAINED_GLASS_PANE);
        for (int r = 4; r <= 4; r++) for (int c = 0; c < 9; c++) put(r * 9 + c, Ui.pane(Material.YELLOW_STAINED_GLASS_PANE));
        back(45);
        int i = 0;
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (other.getUniqueId().equals(player.getUniqueId()) || i >= 36) continue;
            put(i++, Ui.head(other.getUniqueId(), "<white>" + other.getName(),
                    "<gray>Send <gold>" + Ui.dm(amount) + " <gray>(tax " + Ui.dm(Rihla.tax(amount)) + ")", "", "<yellow>Click to send"),
                    t -> act(backend().bankSend(player, other.getUniqueId(), amount)));
        }
        if (i == 0) put(13, Ui.item(Material.BARRIER, "<red>Nobody else is online"));
        chip(36, -100_000); chip(37, -10_000); chip(38, -1_000);
        chip(42, 1_000); chip(43, 10_000); chip(44, 100_000);
        put(40, Ui.glow(Ui.item(Material.GOLD_NUGGET, "<gold><b>" + Ui.dm(amount), "<gray>Amount sent")));
        put(49, Ui.item(Material.OAK_SIGN, "<gold>Cost to you: " + Ui.dm(Rihla.total(amount)),
                "<gray>Amount: <white>" + Ui.dm(amount), "<gray>Tax: <white>" + Ui.dm(Rihla.tax(amount)) + " <dark_gray>(" + Rihla.rateText() + ")",
                "<gray>They receive the full " + Ui.dm(amount)));
    }
}
