package com.dunerealms.gui;

import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import org.bukkit.event.Listener;

import org.bukkit.plugin.Plugin;

/** Removes retired ecology layers in lobby; artwork is now one network bundle. */
final class EcologyArtwork implements Listener {
 private static final UUID ITEMS=UUID.fromString("d41ca73d-9fa0-51f1-8a71-74b2cf3ea001"),CREATURES=UUID.fromString("d41ca73d-9fa0-51f1-8a71-74b2cf3ea002");
 private final Plugin plugin;
 EcologyArtwork(Plugin plugin){this.plugin=plugin;Bukkit.getPluginManager().registerEvents(this,plugin);Bukkit.getScheduler().runTaskLater(plugin,()->Bukkit.getOnlinePlayers().forEach(this::offer),40L);}
 void offer(Player player){
  if(!player.isOnline()||BedrockForms.isBedrock(player)||!player.getWorld().getName().equals("guild_lobby"))return;
  player.removeResourcePack(ITEMS);player.removeResourcePack(CREATURES);
 }

}
