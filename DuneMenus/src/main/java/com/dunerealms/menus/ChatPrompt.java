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
    private record Request(UUID token,UUID world,Consumer<String> done){}
    private static final Map<UUID, Request> WAIT = new ConcurrentHashMap<>();
    private static final Map<UUID, Request> ACTIVE = new ConcurrentHashMap<>();
    private final DuneMenusPlugin plugin;
    ChatPrompt(DuneMenusPlugin plugin) { this.plugin = plugin; }

    static void ask(Player p, String prompt, Consumer<String> done) {
        var request=new Request(UUID.randomUUID(),p.getWorld().getUID(),done);
        WAIT.put(p.getUniqueId(),request);ACTIVE.put(p.getUniqueId(),request);
        p.sendMessage(Ui.text(prompt + " <dark_gray>(type <white>cancel</white> to go back)"));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent e) {
        var cb = WAIT.remove(e.getPlayer().getUniqueId());
        if (cb == null) return;
        e.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        Bukkit.getScheduler().runTask(plugin, () -> {
            var player=e.getPlayer();
            if(!ACTIVE.remove(player.getUniqueId(),cb)||!plugin.isEnabled()||!player.isOnline()||!cb.world().equals(player.getWorld().getUID()))return;
            cb.done().accept(text.equalsIgnoreCase("cancel") ? null : text);
        });
    }

    @EventHandler public void onQuit(PlayerQuitEvent e) { WAIT.remove(e.getPlayer().getUniqueId());ACTIVE.remove(e.getPlayer().getUniqueId()); }
    static void clear(){WAIT.clear();ACTIVE.clear();}
}
