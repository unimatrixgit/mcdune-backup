package com.dunerealms.menus;

import org.bukkit.Material;
import org.bukkit.entity.Player;

/** 6 rows. Worlds laid out as a constellation around the Guild, joined by cyan light lanes. */
final class TravelMenu extends Menu {
    private static final int[] STARS = {4, 19, 25, 37, 43};
    private static final int[] LANES = {13, 22, 30, 29, 32, 33, 39, 38, 41, 42};

    TravelMenu(DuneMenusPlugin plugin, Player p, Menu parent) { super(plugin, p, parent); }
    String id() { return "travel"; }
    Skin skin() { return Skin.TRAVEL; }
    String title() { return "Spacing Guild · Passage"; }
    String subtitle() { return "“The Guild charts the void. Name your destination.”"; }
    int rows() { return 6; }

    void draw() {
        backdrop(Material.BLACK_STAINED_GLASS_PANE);
        for (int s : LANES) put(s, Ui.pane(Material.CYAN_STAINED_GLASS_PANE));
        put(31, Ui.glow(Ui.item(Material.NETHER_STAR, "<gold><b>Spacing Guild", "<gray>Choose a world.", "<gray>One click books your passage.")));
        back(45);
        if (!backend().inGuildLobby(player)) {
            put(31, Ui.glow(Ui.item(Material.NETHER_STAR, "<gold><b>Return to the Spacing Guild")),
                    click -> {
                        end();
                        try { say(backend().returnToGuild(player)); }
                        catch (RuntimeException unavailable) { say(Backend.Result.no("The Guild could not confirm your return.")); }
                    });
            return;
        }
        load(backend().worlds(player), worlds -> {
            for (int i = 0; i < Math.min(STARS.length, worlds.size()); i++) {
                var w = worlds.get(i);
                String fare = w.fareMinor() > 0 ? "<gray>Fare: <gold>" + Ui.dm(w.fareMinor()) : w.fareMinor() == 0 ? "<green>Free passage" : "";
                var icon = Ui.item(w.up() ? w.icon() : Material.GRAY_DYE, (w.up() ? "<gold><b>" : "<gray>") + w.name(),
                        (w.tagline().startsWith("Unsanctioned") ? "<red>" : "<gray>") + w.tagline(), w.online() < 0 ? "" : "<gray>Players: <white>" + w.online(), w.up() ? fare : "", "",
                        w.up() ? "<yellow>Click to travel" : "");
                if (w.up()) put(STARS[i], icon, t -> { end(); book(w); });
                else put(STARS[i], icon);
            }
        });
    }

    private void book(Backend.World destination) {
        backend().book(player, destination).whenComplete((r, err) -> org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> {
            if (err != null) player.sendMessage(Ui.text("<red>Passage is unavailable right now."));
            else say(r);
        }));
    }
}
