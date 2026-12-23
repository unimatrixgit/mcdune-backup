package com.dunerealms.menus;

import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/**
 * 6 rows. Left: your private account. Centre: Send money, Withdraw cash, Collect transfers.
 * Right: pending transfers: outgoing ones cancel on click (releases the reservation), incoming ones collect on click.
 */
final class BankMenu extends Menu {
    private static final int[] LIST = {15, 16, 24, 25, 33, 34};

    BankMenu(DuneMenusPlugin plugin, Player p, Menu parent) { super(plugin, p, parent); }
    String id() { return "bank"; }
    Skin skin() { return Skin.GOLD; }
    String title() { return "Rihla · Money Transfer"; }
    String subtitle() { return "Corrino Group. Your private account. Send and collect transfers."; }
    int rows() { return 6; }

    void draw() {
        backdrop(Material.BLACK_STAINED_GLASS_PANE);
        for (int i = 0; i < 9; i += 2) put(i, Ui.pane(Material.CYAN_STAINED_GLASS_PANE));
        for (int s : new int[]{12, 14, 21, 23, 30, 32}) put(s, Ui.pane(Material.YELLOW_STAINED_GLASS_PANE));
        back(45);
        put(13, Ui.item(Material.WRITABLE_BOOK, "<yellow><b>Send money</b>", "<gray>Choose an amount, pick a person.", "<gray>Tax: " + Rihla.rateText()),
                t -> go(new TransferMenu(plugin, player, this, 10_000)));
        put(22, Ui.item(Material.PAPER, "<green><b>Withdraw cash</b>", "<gray>Take bills and coins from your account"),
                t -> go(new AtmMenu(plugin, player, this, AtmMenu.Tab.WITHDRAW)));
        put(31, Ui.item(Material.CHEST, "<green>Collect transfers", "<gray>Loading…"));
        put(47, Ui.item(Material.BOOK, "<aqua>Statement", "<gray>Opens your full statement in User CP"), t -> {
            player.sendMessage(Ui.text("<gold>Your statement: <click:open_url:'https://cp.dunerealms.com/#bank/bank-overview'><aqua><u>open User CP</u></click>"));
        });
        put(11, Ui.item(Material.NAME_TAG, "<gold><b>Rihla reference", "<gray>Loading…"));
        load(backend().bankAccount(player), a -> {
            put(11, Ui.item(Material.NAME_TAG, "<gold><b>Rihla reference", "<gray>Account: <white>" + a.accountNo()));
            put(20, Ui.glow(Ui.item(Material.GOLD_BLOCK, "<gold><b>Postbank available", "<white>" + (a.postbankAvailableMinor()==null?"Unavailable":Ui.dm(a.postbankAvailableMinor())))));
            put(29, Ui.item(Material.IRON_BARS, "<gray>Reserved for transfers", "<white>" + Ui.dm(a.reservedMinor()), "<dark_gray>Amount plus tax, until collected"));
            var collect = Ui.item(Material.CHEST, "<green><b>Collect transfers", "<gray>Waiting: <gold>" + Ui.dm(a.collectableMinor()),
                    a.collectableMinor() > 0 ? "<yellow>Click to collect everything" : "<dark_gray>Nothing waiting");
            put(31, a.collectableMinor() > 0 ? Ui.glow(collect) : collect, t -> act(backend().bankCollect(player, null)));
        });
        load(backend().bankTransfers(player), list -> {
            for (int i = 0; i < Math.min(LIST.length, list.size()); i++) row(LIST[i], list.get(i));
            if (list.isEmpty()) put(24, Ui.item(Material.PAPER, "<gray>No pending transfers"));
        });
        put(49, Ui.item(Material.OAK_SIGN, "<gold>Transfer tax", "<gray>1% of the amount up to 3,000 DM", "<gray>5% of the amount above 3,000 DM",
                "<gray>The recipient gets the full amount."));
    }

    private void row(int slot, Backend.Transfer t) {
        if (t.direction().equals("OUT"))
            put(slot, Ui.item(Material.ORANGE_DYE, "<gold>To " + t.counterparty() + " · " + Ui.dm(t.amountMinor()),
                    "<gray>Tax: <white>" + Ui.dm(t.taxMinor()), "<gray>" + t.when(), "", "<yellow>Click to cancel and release the reservation"),
                    c -> act(backend().bankCancel(player, t.id())));
        else
            put(slot, Ui.glow(Ui.item(Material.LIME_DYE, "<green>From " + t.counterparty() + " · " + Ui.dm(t.amountMinor()),
                    "<gray>" + t.when(), "", "<yellow>Click to collect")),
                    c -> act(backend().bankCollect(player, t.id())));
    }
}
