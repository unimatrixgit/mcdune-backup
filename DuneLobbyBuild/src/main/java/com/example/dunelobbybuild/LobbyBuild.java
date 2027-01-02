package com.example.dunelobbybuild;

import org.bukkit.GameMode;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class LobbyBuild extends JavaPlugin {
    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Run this in the Guild lobby as a player.");
            return true;
        }
        if (args.length != 0) return false;
        if (!p.getWorld().getName().equals("guild_lobby") ||
            !p.hasPermission("dunelobby.staffbuild") || !p.hasPermission("dunelobby.build")) {
            p.sendMessage("Only Guild lobby builders can use this here.");
            return true;
        }
        p.setGameMode(GameMode.SURVIVAL);
        p.sendMessage(p.getGameMode() == GameMode.SURVIVAL ?
            "Lobby build mode: Survival." : "Survival mode was blocked.");
        return true;
    }
}
