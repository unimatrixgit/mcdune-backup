package com.example.dunechat;

import com.example.dunechat.ChatLogic.Channel;
import com.example.dunechat.ChatLogic.Identity;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Chat prefixes (race, clan, company) and private clan, company and staff channels.
 * Identity comes from the central JARVIS briefing, pushed in by DuneRealmsGUI through {@link #identity}.
 * Chat is per server; there is no cross-server relay.
 */
public final class DuneChat extends JavaPlugin implements Listener, CommandExecutor {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private final Map<UUID, Identity> identities = new ConcurrentHashMap<>();
    private final Map<UUID, ChatLogic.Membership> memberships = new ConcurrentHashMap<>();
    private final Map<UUID, Channel> mode = new ConcurrentHashMap<>();
    private record CommandMessage(UUID sender, Channel channel) {}
    private final ThreadLocal<CommandMessage> commandMessage = new ThreadLocal<>();
    private DiscordPrivacy discordPrivacy;
    private final Set<UUID> spies = ConcurrentHashMap.newKeySet();
    private List<String> order = List.of("staff", "race", "clan", "company");
    private int max = 16;

    @Override public void onEnable() {
        saveDefaultConfig();
        order = getConfig().getStringList("prefix-order");
        max = Math.max(4, getConfig().getInt("max-prefix-length", 16));
        if (getServer().getPluginManager().isPluginEnabled("DiscordSRV")) {
            try {
                discordPrivacy = new DiscordPrivacy(this);
            } catch (RuntimeException | LinkageError unavailable) {
                getLogger().warning("DiscordSRV privacy hook failed; private channels are unavailable.");
            }
        }
        getServer().getPluginManager().registerEvents(this, this);
        for (String c : List.of("clanchat", "companychat", "staffchat", "globalchat", "chatspy")) {
            var cmd = getCommand(c);
            if (cmd != null) cmd.setExecutor(this);
        }
    }

    @Override public void onDisable() {
        if (discordPrivacy != null) discordPrivacy.close();
    }

    /** Called by DuneRealmsGUI (by reflection) whenever the central briefing for a player changes. */
    public void identity(UUID player, String briefingJson, String faction, String race) {
        Identity next = Identity.NONE;
        try {
            if (briefingJson != null) next = ChatLogic.parse(JsonParser.parseString(briefingJson).getAsJsonObject(), faction, race, max);
        } catch (RuntimeException malformed) { getLogger().warning("Ignored malformed identity for " + player); }
        identities.put(player, next);
    }

    /** Called with an authenticated JARVIS organisation-list response for this player. */
    public void memberships(UUID player, String json) {
        ChatLogic.Membership membership = ChatLogic.Membership.NONE;
        try {
            if (json != null) membership = ChatLogic.memberships(
                JsonParser.parseString(json).getAsJsonObject(), player, System.currentTimeMillis());
        } catch (RuntimeException invalid) {
            getLogger().warning("Ignored malformed chat membership projection");
        }
        memberships.put(player, membership);
    }

    private Identity of(Player p) {
        UUID id = p.getUniqueId();
        return ChatLogic.withMembership(identities.getOrDefault(id, Identity.NONE),
            memberships.getOrDefault(id, ChatLogic.Membership.NONE), System.currentTimeMillis());
    }
    private boolean staff(Player p) { return p.hasPermission("dunechat.staff"); }
    private Channel channel(Player player) {
        var command = commandMessage.get();
        return command != null && command.sender().equals(player.getUniqueId())
            ? command.channel() : mode.getOrDefault(player.getUniqueId(), Channel.GLOBAL);
    }
    boolean isPrivate(Player player) { return channel(player) != Channel.GLOBAL; }

    private boolean privateReady() {
        return discordPrivacy != null || !getServer().getPluginManager().isPluginEnabled("DiscordSRV");
    }

    @EventHandler public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId(); identities.remove(id); memberships.remove(id); mode.remove(id); spies.remove(id);
    }

    /** Never un-cancels: if another plugin cancelled the chat (mute, filter), we leave it alone. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        Channel c = channel(p);
        Identity me = of(p);
        if (c != Channel.GLOBAL) {
            if (!privateReady() || !ChatLogic.canSend(c, me, staff(p))) {
                e.setCancelled(true);
                p.sendMessage(Component.text("Your private channel is unavailable. Use /g to return to public chat.", NamedTextColor.RED));
                return;
            }
        }
        final Channel channel = c;
        if (channel != Channel.GLOBAL) {
            e.viewers().removeIf(v -> !(v instanceof Player vp) || !ChatLogic.receives(channel, me, of(vp), staff(vp), spies.contains(vp.getUniqueId()) && vp.hasPermission("dunechat.spy")));
        }
        e.renderer((source, name, message, viewer) -> render(channel, me, name, message));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void logAcceptedPrivateChat(AsyncChatEvent event) {
        Channel channel = channel(event.getPlayer());
        if (channel != Channel.GLOBAL) logPrivate(channel, event.getPlayer(), event.message());
    }

    private Component render(Channel c, Identity me, Component name, Component message) {
        Component sep = Component.text(": ", NamedTextColor.GRAY);
        if (c == Channel.GLOBAL) {
            String prefix = ChatLogic.prefix(me, order);
            Component head = prefix.isEmpty() ? Component.empty() : LEGACY.deserialize(prefix).append(Component.space());
            return head.append(name).append(sep).append(message);
        }
        String label = switch (c) {
            case CLAN -> getConfig().getString("clan-chat-label", "CLAN") + (me.clanTag().isBlank() ? "" : " " + me.clanTag());
            case COMPANY -> getConfig().getString("company-chat-label", "COMPANY") + (me.companyName().isBlank() ? "" : " " + me.companyName());
            default -> getConfig().getString("staff-chat-label", "STAFF");
        };
        NamedTextColor color = c == Channel.CLAN ? NamedTextColor.GOLD : c == Channel.COMPANY ? NamedTextColor.DARK_AQUA : NamedTextColor.RED;
        return Component.text("[" + ChatLogic.clean(label, 40) + "] ", color).append(name).append(sep).append(message.color(NamedTextColor.WHITE));
    }

    private void logPrivate(Channel c, Player p, Component message) {
        if (getConfig().getBoolean("log-private-chat", false))
            getLogger().info("[" + c + "] " + p.getName() + ": " + net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(message));
    }

    @Override public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage("Players only."); return true; }
        Channel c = switch (cmd.getName()) {
            case "clanchat" -> Channel.CLAN; case "companychat" -> Channel.COMPANY; case "staffchat" -> Channel.STAFF;
            case "globalchat" -> Channel.GLOBAL; default -> null;
        };
        if (cmd.getName().equals("chatspy")) {
            if (!p.hasPermission("dunechat.spy")) { p.sendMessage(Component.text("No permission.", NamedTextColor.RED)); return true; }
            boolean on = spies.add(p.getUniqueId()); if (!on) spies.remove(p.getUniqueId());
            p.sendMessage(Component.text("Chat spy " + (on ? "on" : "off") + ".", NamedTextColor.GOLD)); return true;
        }
        if (c == null) return false;
        Identity me = of(p);
        if (c == Channel.GLOBAL) { mode.remove(p.getUniqueId()); p.sendMessage(Component.text("Public chat.", NamedTextColor.GOLD)); return true; }
        if (!privateReady()) {
            p.sendMessage(Component.text("Private channels are unavailable.", NamedTextColor.RED));
            return true;
        }
        if (!ChatLogic.canSend(c, me, staff(p))) {
            p.sendMessage(Component.text(c == Channel.STAFF ? "No permission." : "You are not in a " + (c == Channel.CLAN ? "clan" : "company") + ".", NamedTextColor.RED)); return true;
        }
        if (a.length == 0) {
            boolean off = mode.get(p.getUniqueId()) == c;
            if (off) mode.remove(p.getUniqueId()); else mode.put(p.getUniqueId(), c);
            p.sendMessage(Component.text(off ? "Public chat." : c + " chat on. /g to leave.", NamedTextColor.GOLD)); return true;
        }
        String message = String.join(" ", a).strip();
        if (message.isEmpty() || message.length() > 256 || message.startsWith("/")
                || message.chars().anyMatch(ch -> ch == '§' || Character.isISOControl(ch))) {
            p.sendMessage(Component.text("Enter ordinary chat text of up to 256 characters.", NamedTextColor.RED));
            return true;
        }
        commandMessage.set(new CommandMessage(p.getUniqueId(), c));
        try {
            p.chat(message);
        } finally {
            commandMessage.remove();
        }
        return true;
    }
}
