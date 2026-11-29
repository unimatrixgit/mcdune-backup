package com.dunerealms.menus;

import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

/** One-line text input for Java and Bedrock alike: the next chat line is captured (not broadcast). "cancel" aborts. */
final class ChatPrompt implements Listener {
    private static final Map<UUID, Consumer<String>> WAIT = new ConcurrentHashMap<>();
    private final DuneMenusPlugin plugin;
    ChatPrompt(DuneMenusPlugin plugin) { this.plugin = plugin; }

    static void ask(Player p, String prompt, Consumer<String> done) {
        WAIT.put(p.getUniqueId(), done);
        p.sendMessage(Ui.text(prompt + " <dark_gray>(type <white>cancel</white> to go back)"));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent e) {
        var cb = WAIT.remove(e.getPlayer().getUniqueId());
        if (cb == null) return;
        e.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        Bukkit.getScheduler().runTask(plugin, () -> cb.accept(text.equalsIgnoreCase("cancel") ? null : text));
    }

    @EventHandler public void onQuit(PlayerQuitEvent e) { WAIT.remove(e.getPlayer().getUniqueId()); }
}
