package com.dunerealms.gui;

import java.io.File;
import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;

/** A vanilla-texture-only layer offered after the verified proxy-owned foundation. */
final class LobbyMaterialLayer implements Listener {
 static final UUID ID=UUID.fromString("d8fa1af0-8391-5a12-bcff-fd7e84597483");
 private final JavaPlugin plugin;
 private final String url;
 private final byte[] hash;
 private final Set<UUID> offered=new HashSet<>(),failed=new HashSet<>();
 static boolean valid(String url,String sha1,String sha256,String source){
  return source!=null&&source.matches("[a-f0-9]{40}")&&sha1!=null&&sha1.matches("[a-f0-9]{40}")&&sha256!=null&&sha256.matches("[a-f0-9]{64}")
   &&("https://www.dunerealms.com/downloads/DuneRealms-Building-Materials-"+source+".zip").equals(url);
 }
 static void start(JavaPlugin plugin){
  File file=new File(plugin.getDataFolder(),"building-materials.yml");if(!file.isFile())return;
  var c=YamlConfiguration.loadConfiguration(file);if(!c.getBoolean("enabled",false))return;
  String url=c.getString("url"),sha1=c.getString("sha1");
  if(Bukkit.getWorld("lobby_base")==null||!valid(url,sha1,c.getString("sha256"),c.getString("source-commit"))){plugin.getLogger().warning("Building material layer unavailable: invalid Lobby publication pin");return;}
  new LobbyMaterialLayer(plugin,url,sha1);
 }
 private LobbyMaterialLayer(JavaPlugin plugin,String url,String sha1){
  this.plugin=plugin;this.url=url;hash=HexFormat.of().parseHex(sha1);
  Bukkit.getPluginManager().registerEvents(this,plugin);
  Bukkit.getScheduler().runTaskTimer(plugin,()->Bukkit.getOnlinePlayers().forEach(this::offer),40L,20L);
  plugin.getLogger().info("Lobby building material layer ready; proxy pack retained");
 }
 private void offer(Player player){
  UUID id=player.getUniqueId();
  if(!player.isOnline()||offered.contains(id)||failed.contains(id)||BedrockForms.isBedrock(player)||!MCGUIMenus.assetsLoaded(player))return;
  // Distinct ID: never replace, remove or impersonate the proxy's signed GUI pack.
  player.addResourcePack(ID,url,hash,"DuneRealms realistic building materials",false);
  offered.add(id);
  plugin.getLogger().info("Building material layer offered to "+player.getName());
 }
 @EventHandler public void quit(PlayerQuitEvent e){offered.remove(e.getPlayer().getUniqueId());failed.remove(e.getPlayer().getUniqueId());}
 @EventHandler public void status(PlayerResourcePackStatusEvent e){
  if(!ID.equals(e.getID()))return;
  var status=e.getStatus();
  if(status==PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED)plugin.getLogger().info("Building material layer loaded for "+e.getPlayer().getName());
  else if(status!=PlayerResourcePackStatusEvent.Status.ACCEPTED&&status!=PlayerResourcePackStatusEvent.Status.DOWNLOADED){failed.add(e.getPlayer().getUniqueId());plugin.getLogger().warning("Building material layer "+status+" for "+e.getPlayer().getName());}
 }
}
