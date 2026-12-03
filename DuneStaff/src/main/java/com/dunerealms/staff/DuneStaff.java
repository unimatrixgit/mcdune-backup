package com.dunerealms.staff;

import java.util.HashSet;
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

    @Override public void onEnable() {
        Objects.requireNonNull(getCommand("fly")).setExecutor(this);
        Objects.requireNonNull(getCommand("vanish")).setExecutor(this);
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getScheduler().runTaskTimer(this, this::refreshPermissions, 20L, 20L);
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
        // Vanilla is about to set the new mode and its flight state.
        flight.remove(event.getPlayer().getUniqueId());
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
        for (Player player : getServer().getOnlinePlayers()) releaseFlight(player);
        for (UUID id : Set.copyOf(vanished)) {
            Player target = getServer().getPlayer(id);
            if (target != null) setVanished(target, false);
        }
        vanished.clear();
    }
}
