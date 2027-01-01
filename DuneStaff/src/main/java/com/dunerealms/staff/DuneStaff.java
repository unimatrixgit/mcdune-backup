package com.dunerealms.staff;

import com.dunerealms.ban.DuneBan;
import com.example.dunelobby.BuilderTransfer;
import com.example.duneprotect.DuneProtect;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.bukkit.configuration.file.YamlConfiguration;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.bukkit.GameMode;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class DuneStaff extends JavaPlugin implements Listener {
    private static final String FLY = "dunestaff.fly";
    private static final String VANISH = "dunestaff.vanish";
    private static final String SEE_VANISHED = "dunestaff.vanish.see";

    private final Set<UUID> flight = new HashSet<>();
    private final Set<UUID> vanished = new HashSet<>();

    private static final Map<String, String> LEGACY_COMMANDS = Map.of(
            "duneban:duneban", "duneban",
            "duneban:duneunban", "duneunban",
            "duneprotect:duneprotect", "duneprotect");
    private DuneBan moderation;
    private BuilderTransfer builder;

    @Override public void onEnable() {
        var config = legacyModerationConfig();
        String serverId = config.getString("server-id");
        if (!DuneBan.validServer(serverId)) throw new IllegalStateException("Invalid legacy DuneBan server-id");
        boolean lobby = "lobby".equals(serverId);
        if (lobby && !getServer().getPluginManager().isPluginEnabled("WorldEdit")) {
            throw new IllegalStateException("The Lobby builder requires WorldEdit");
        }
        requireExclusiveOwnership();

        new DuneProtect().register(this);
        moderation = new DuneBan(this);
        moderation.start(config);
        if (lobby) {
            builder = new BuilderTransfer(this, legacyDirectory("DuneBuilder"));
            builder.start();
        }
        Objects.requireNonNull(getCommand("fly")).setExecutor(this);
        Objects.requireNonNull(getCommand("vanish")).setExecutor(this);
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getScheduler().runTaskTimer(this, this::refreshPermissions, 20L, 20L);
    }

    private Path legacyDirectory(String plugin) {
        return getDataFolder().toPath().getParent().resolve(plugin);
    }

    private YamlConfiguration legacyModerationConfig() {
        Path path = legacyDirectory("DuneBan").resolve("config.yml");
        if (!Files.isRegularFile(path)) throw new IllegalStateException("DuneBan config is required");
        YamlConfiguration config = new YamlConfiguration();
        try {
            config.load(path.toFile());
            return config;
        } catch (Exception failure) {
            throw new IllegalStateException("The legacy DuneBan config could not be loaded");
        }
    }

    private void requireExclusiveOwnership() {
        var manager = getServer().getPluginManager();
        for (String name : List.of("DuneBan", "DuneProtect", "DuneBuilder")) {
            var installed = manager.getPlugin(name);
            if (installed != null && installed != this) {
                throw new IllegalStateException("Remove the competing plugin before enabling unified staff: " + name);
            }
        }
        var commands = getServer().getCommandMap().getKnownCommands();
        for (String name : LEGACY_COMMANDS.keySet()) {
            if (commands.containsKey(name)) throw new IllegalStateException("Legacy command already registered: " + name);
        }
        LEGACY_COMMANDS.forEach((name, command) -> commands.put(name, Objects.requireNonNull(getCommand(command))));
    }

    public CompletableFuture<DuneBan.Result> banScoped(Player actor, UUID target, String reason, Duration duration, String scope) {
        return moderation.banScoped(actor, target, reason, duration, scope);
    }

    public CompletableFuture<List<DuneBan.BanView>> listBans(Player actor, String scope) {
        return moderation.listBans(actor, scope);
    }

    public CompletableFuture<DuneBan.Result> unbanScoped(Player actor, UUID target, String expectedCreated, String reason, String scope) {
        return moderation.unbanScoped(actor, target, expectedCreated, reason, scope);
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String alias, String[] arguments) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Use this command in game.");
            return true;
        }
        if (arguments.length != 0) return false;
        switch (command.getName()) {
            case "fly" -> {
                if (player.hasPermission(FLY)) toggleFlight(player);
                else player.sendMessage("You don't have permission to fly.");
            }
            case "vanish" -> {
                if (player.hasPermission(VANISH)) toggleVanish(player);
                else player.sendMessage("You don't have permission to vanish.");
            }
            default -> { return false; }
        }
        return true;
    }

    private static boolean nativeFlight(GameMode mode) {
        return mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR;
    }

    private void toggleFlight(Player player) {
        if (flight.contains(player.getUniqueId())) {
            releaseFlight(player);
            player.sendMessage("Staff flight disabled.");
        } else if (nativeFlight(player.getGameMode()) || player.getAllowFlight()) {
            player.sendMessage("Your current mode already allows flight.");
        } else {
            flight.add(player.getUniqueId());
            player.setAllowFlight(true);
            player.sendMessage("Staff flight enabled.");
        }
    }

    private void releaseFlight(Player player) {
        if (!flight.remove(player.getUniqueId()) || nativeFlight(player.getGameMode())) return;
        player.setFlying(false);
        player.setAllowFlight(false);
    }

    private void toggleVanish(Player target) {
        boolean enabled = !vanished.contains(target.getUniqueId());
        setVanished(target, enabled);
        target.sendMessage(enabled ? "You are hidden from players without staff visibility." : "Staff vanish disabled.");
    }

    private void setVanished(Player target, boolean enabled) {
        if (enabled) vanished.add(target.getUniqueId());
        else vanished.remove(target.getUniqueId());
        for (Player viewer : getServer().getOnlinePlayers()) updateVisibility(viewer, target);
    }

    private void refreshPermissions() {
        for (UUID id : Set.copyOf(flight)) {
            Player player = getServer().getPlayer(id);
            if (player == null) flight.remove(id);
            else if (!player.hasPermission(FLY)) releaseFlight(player);
        }
        for (UUID id : Set.copyOf(vanished)) {
            Player target = getServer().getPlayer(id);
            if (target == null) vanished.remove(id);
            else if (!target.hasPermission(VANISH)) setVanished(target, false);
            else for (Player viewer : getServer().getOnlinePlayers()) updateVisibility(viewer, target);
        }
    }

    private void updateVisibility(Player viewer, Player target) {
        if (viewer.equals(target)) return;
        if (vanished.contains(target.getUniqueId()) && !viewer.hasPermission(SEE_VANISHED))
            viewer.hidePlayer(this, target);
        else viewer.showPlayer(this, target);
    }

    @EventHandler(priority = EventPriority.LOWEST) public void join(PlayerJoinEvent event) {
        Player viewer = event.getPlayer();
        for (UUID id : vanished) {
            Player target = getServer().getPlayer(id);
            if (target != null) updateVisibility(viewer, target);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void mode(PlayerGameModeChangeEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        if (!flight.contains(id)) return;
        // MCGUI 0.8.6 temporarily enters Adventure while a view owns the camera.
        String action = StackWalker.getInstance().walk(frames -> frames
                .filter(f -> f.getClassName().equals("ai.resourcepack.ui.framework.world.Views"))
                .map(StackWalker.StackFrame::getMethodName).filter(n -> n.equals("open") || n.equals("restore"))
                .findFirst().orElse(""));
        if ("open".equals(action) && event.getNewGameMode() == GameMode.ADVENTURE) return;
        if ("restore".equals(action) && !nativeFlight(event.getNewGameMode())) {
            GameMode restored = event.getNewGameMode();
            getServer().getScheduler().runTask(this, () -> {
                if (flight.contains(id)) restoreStaffFlight(player, restored);
            });
            return;
        }
        flight.remove(id);
    }

    static void restoreStaffFlight(Player player, GameMode restored) {
        if (player.isOnline() && player.getGameMode() == restored && !nativeFlight(restored)
                && player.hasPermission(FLY)) player.setAllowFlight(true);
    }

    @EventHandler public void world(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        if (!player.hasPermission(FLY)) releaseFlight(player);
        if (!player.hasPermission(VANISH) && vanished.contains(player.getUniqueId())) setVanished(player, false);
        for (UUID id : vanished) {
            Player target = getServer().getPlayer(id);
            if (target != null) updateVisibility(player, target);
        }
    }

    @EventHandler public void quit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        releaseFlight(player);
        if (vanished.contains(player.getUniqueId())) setVanished(player, false);
    }

    @Override public void onDisable() {
        if (moderation != null) moderation.stop();
        if (builder != null) builder.stop();
        var commands = getServer().getCommandMap().getKnownCommands();
        LEGACY_COMMANDS.forEach((name, command) -> commands.remove(name, getCommand(command)));
        for (Player player : getServer().getOnlinePlayers()) releaseFlight(player);
        for (UUID id : Set.copyOf(vanished)) {
            Player target = getServer().getPlayer(id);
            if (target != null) setVanished(target, false);
        }
        vanished.clear();
    }
}
