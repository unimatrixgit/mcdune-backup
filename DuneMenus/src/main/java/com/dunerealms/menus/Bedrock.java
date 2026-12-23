package com.dunerealms.menus;

import java.util.List;
import java.util.function.IntConsumer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Floodgate forms built from the same menu definition. */
final class Bedrock {
    private Bedrock() {}

    static boolean is(Player p) {
        if (!Bukkit.getPluginManager().isPluginEnabled("floodgate")) return false;
        try { return Impl.is(p); } catch (LinkageError missing) { return false; }
    }

    static void show(JavaPlugin plugin, Player p, String title, String subtitle, List<String> info, List<Card> cards,
                     IntConsumer pick, Runnable closed) {
        try { Impl.show(plugin, p, title, subtitle, info, cards, pick, closed); }
        catch (LinkageError missing) { closed.run(); }
    }

    private static String label(Card c) {
        List<String> lore = c.lore().stream().filter(s -> !s.isBlank()).limit(2).toList();
        String sub = String.join(" · ", lore);
        if (sub.length() > 60) sub = sub.substring(0, 57) + "…";
        return sub.isEmpty() ? c.title() : c.title() + "\n" + sub;
    }

    private static final class Impl {
        static boolean is(Player p) { return org.geysermc.floodgate.api.FloodgateApi.getInstance().isFloodgatePlayer(p.getUniqueId()); }

        static void show(JavaPlugin plugin, Player p, String title, String subtitle, List<String> info, List<Card> cards,
                         IntConsumer pick, Runnable closed) {
            StringBuilder content = new StringBuilder(subtitle == null ? "" : subtitle);
            for (String line : info) { if (content.length() > 0) content.append('\n'); content.append(line); }
            var form = org.geysermc.cumulus.form.SimpleForm.builder().title(title).content(content.toString());
            for (Card c : cards) form.button(label(c));
            form.closedOrInvalidResultHandler(() -> {
                if (plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, closed);
            });
            form.validResultHandler(result -> {
                int index = result.clickedButtonId();
                if (!plugin.isEnabled()) return;
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (p.isOnline() && index >= 0 && index < cards.size()) pick.accept(cards.get(index).slot());
                });
            });
            if (!org.geysermc.floodgate.api.FloodgateApi.getInstance().sendForm(p.getUniqueId(), form.build())) closed.run();
        }
    }
}
