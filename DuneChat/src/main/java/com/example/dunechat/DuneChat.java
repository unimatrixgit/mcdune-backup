package com.example.dunechat;

import com.example.dunechat.ChatLogic.Channel;
import com.example.dunechat.ChatLogic.Identity;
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
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Chat prefixes (race, clan, company) and private clan, company and staff channels.
 * Identity and private membership come from the installed JARVIS read APIs.
 * Only accepted network-public messages leave this server.
 */
public final class DuneChat extends JavaPlugin implements Listener, CommandExecutor {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private final Map<UUID, Identity> identities = new ConcurrentHashMap<>();
    private final Map<UUID, ChatLogic.Membership> memberships = new ConcurrentHashMap<>();
    private final Map<UUID, Player> refreshing = new ConcurrentHashMap<>();
    private ChatIdentitySource identitySource;
    private final Map<UUID, Channel> mode = new ConcurrentHashMap<>();
    private record CommandMessage(UUID sender, Channel channel) {}
    private final ThreadLocal<CommandMessage> commandMessage = new ThreadLocal<>();
    private DiscordPrivacy discordPrivacy;
    private final Set<UUID> spies = ConcurrentHashMap.newKeySet();
    private List<String> order = List.of("staff", "race", "clan", "company");
    private boolean lobby;
    private PublicRelay relay;
    private final Set<AsyncChatEvent> network = java.util.Collections.newSetFromMap(
        java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>()));
    private final java.util.concurrent.ScheduledExecutorService worker =
        java.util.concurrent.Executors.newSingleThreadScheduledExecutor();
    private long nextWarning;
    private void relayFailure(Exception error) {
        if (System.currentTimeMillis() > nextWarning) {
            nextWarning = System.currentTimeMillis()+60000;
            getLogger().warning("Chat relay error: "+error.getClass().getSimpleName());
        }
    }
    private void receive(PublicRelay.Line line) {
        Bukkit.getScheduler().runTask(this, () -> {
            Component text = Component.text(line.name()).append(Component.text(": ", NamedTextColor.GRAY))
                .append(Component.text(line.text()));
            for (Player viewer : Bukkit.getOnlinePlayers())
                if (!line.sender().equals(viewer.getUniqueId())) viewer.sendMessage(text);
        });
    }

    @EventHandler(priority=EventPriority.HIGH, ignoreCancelled=true)
    public void clanShortcut(org.bukkit.event.player.PlayerCommandPreprocessEvent event) {
        if (event.getMessage().equalsIgnoreCase("/clan")) event.setMessage("/dunechat:clanchat");
    }

    private int max = 16;

    @Override public void onEnable() {
        saveDefaultConfig();
        lobby = getConfig().getBoolean("lobby", getServer().getPort()==25571);
        String directory = getConfig().getString("relay-directory", "");
        if (!directory.isBlank()) {
            try { relay = new PublicRelay(java.nio.file.Path.of(directory)); }
            catch (java.io.IOException ex) { throw new IllegalStateException("Public relay unavailable",ex); }
            worker.scheduleWithFixedDelay(() -> {
                try { relay.poll(this::receive); }
                catch (Exception ex) { relayFailure(ex); }
            },0,150,java.util.concurrent.TimeUnit.MILLISECONDS);
            getLogger().info("Global chat active. Lobby="+lobby);
        }
        order = getConfig().getStringList("prefix-order");
        max = Math.max(4, getConfig().getInt("max-prefix-length", 16));
        try {
            identitySource = new ChatIdentitySource(getServer().getPluginManager().getPlugin("JarvisTranslator"));
        } catch (ReflectiveOperationException | IllegalStateException unavailable) {
            getLogger().warning("JARVIS identity unavailable; organisation channels are unavailable.");
        }
        if (getServer().getPluginManager().isPluginEnabled("DiscordSRV")) {
            try {
                discordPrivacy = new DiscordPrivacy(this);
            } catch (RuntimeException | LinkageError unavailable) {
                getLogger().warning("DiscordSRV privacy hook failed; private channels are unavailable.");
            }
        }
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getScheduler().runTaskTimer(this, () -> Bukkit.getOnlinePlayers().forEach(this::refresh), 20L, 400L);
        for (String c : List.of("clanchat", "companychat", "staffchat", "globalchat", "localchat", "chatspy")) {
            var cmd = getCommand(c);
            if (cmd != null) cmd.setExecutor(this);
        }
    }

    @Override public void onDisable() {
        worker.shutdownNow();
        if (discordPrivacy != null) discordPrivacy.close();
    }

    @EventHandler public void onJoin(PlayerJoinEvent event) {
        if (getConfig().getBoolean("proxy-notices",false)) event.joinMessage(null);
        refresh(event.getPlayer());
    }

    private void refresh(Player player) {
        UUID id = player.getUniqueId();
        if (identitySource == null || refreshing.putIfAbsent(id, player) != null) return;
        getServer().getScheduler().runTaskAsynchronously(this, () -> {
            Identity display = Identity.NONE;
            ChatLogic.Membership membership = ChatLogic.Membership.NONE;
            try { display = ChatLogic.house(identitySource.house(id), max); }
            catch (ReflectiveOperationException | RuntimeException unavailable) { /* Default display. */ }
            try { membership = ChatLogic.memberships(identitySource.organisations(id), id, System.currentTimeMillis()); }
            catch (ReflectiveOperationException | RuntimeException unavailable) { /* Private access fails closed. */ }
            Identity nextDisplay = display;
            ChatLogic.Membership nextMembership = membership;
            if (!isEnabled()) return;
            getServer().getScheduler().runTask(this, () -> {
                if (!refreshing.remove(id, player) || Bukkit.getPlayer(id) != player || !player.isOnline()) return;
                identities.put(id, nextDisplay);
                memberships.put(id, nextMembership);
            });
        });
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
        if (getConfig().getBoolean("proxy-notices",false)) e.quitMessage(null);
        UUID id = e.getPlayer().getUniqueId(); identities.remove(id); memberships.remove(id); refreshing.remove(id, e.getPlayer()); mode.remove(id); spies.remove(id);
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
        if (c == Channel.GLOBAL && relay != null) network.add(e);
        final Channel channel = c;
        if (channel != Channel.GLOBAL) {
            e.viewers().removeIf(v -> !(v instanceof Player vp) || !ChatLogic.receives(channel, me, of(vp), staff(vp), spies.contains(vp.getUniqueId()) && vp.hasPermission("dunechat.spy")));
        }
        e.renderer((source, name, message, viewer) -> render(channel, me, name, message));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void logAcceptedPrivateChat(AsyncChatEvent event) {
        Channel channel = channel(event.getPlayer());
        if (network.remove(event) && channel == Channel.GLOBAL
                && event.viewers().containsAll(Bukkit.getOnlinePlayers())) {
            var line = new PublicRelay.Line(event.getPlayer().getUniqueId(),event.getPlayer().getName(),
                net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(event.message()));
            worker.execute(() -> {
                try { relay.publish(line); } catch (Exception ex) { relayFailure(ex); }
            });
        }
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
            case LOCAL -> "LOCAL";
            case CLAN -> getConfig().getString("clan-chat-label", "CLAN") + (me.clanTag().isBlank() ? "" : " " + me.clanTag());
            case COMPANY -> getConfig().getString("company-chat-label", "COMPANY") + (me.companyName().isBlank() ? "" : " " + me.companyName());
            default -> getConfig().getString("staff-chat-label", "STAFF");
        };
        NamedTextColor color = c == Channel.LOCAL ? NamedTextColor.GRAY : c == Channel.CLAN ? NamedTextColor.GOLD : c == Channel.COMPANY ? NamedTextColor.DARK_AQUA : NamedTextColor.RED;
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
            case "localchat" -> Channel.LOCAL; case "globalchat" -> Channel.GLOBAL; default -> null;
        };
        if (cmd.getName().equals("chatspy")) {
            if (!p.hasPermission("dunechat.spy")) { p.sendMessage(Component.text("No permission.", NamedTextColor.RED)); return true; }
            boolean on = spies.add(p.getUniqueId()); if (!on) spies.remove(p.getUniqueId());
            p.sendMessage(Component.text("Chat spy " + (on ? "on" : "off") + ".", NamedTextColor.GOLD)); return true;
        }
        if (c == null) return false;
        Identity me = of(p);
        if (lobby && c == Channel.LOCAL) {
            p.sendMessage(Component.text("Lobby public chat is always global.",NamedTextColor.GOLD)); return true;
        }
        if (c == Channel.GLOBAL) { mode.remove(p.getUniqueId()); p.sendMessage(Component.text("Global chat.", NamedTextColor.GOLD)); return true; }
        if (!privateReady()) {
            p.sendMessage(Component.text("Private channels are unavailable.", NamedTextColor.RED));
            return true;
        }
        if (!ChatLogic.canSend(c, me, staff(p))) {
            p.sendMessage(Component.text(c == Channel.STAFF ? "No permission." : "You are not in a " + (c == Channel.CLAN ? "clan" : "company") + ".", NamedTextColor.RED)); return true;
        }
        if (a.length == 0) {
            boolean off = (label.equalsIgnoreCase("cc") || label.equalsIgnoreCase("coc") || label.equalsIgnoreCase("sc")) && mode.get(p.getUniqueId()) == c;
            if (off) mode.remove(p.getUniqueId()); else mode.put(p.getUniqueId(), c);
            p.sendMessage(Component.text(off ? "Global chat." : c + " chat on. /g to leave.", NamedTextColor.GOLD)); return true;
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
