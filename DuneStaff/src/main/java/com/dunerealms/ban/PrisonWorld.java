package com.dunerealms.ban;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.*;
import java.util.concurrent.*;

final class PrisonWorld implements Listener {
 private final Set<UUID> held=ConcurrentHashMap.newKeySet();
 private final Set<UUID> checking=ConcurrentHashMap.newKeySet();
 private final JavaPlugin plugin;
 PrisonWorld(JavaPlugin plugin,String server){
  this.plugin=plugin;
  if(!server.equals("kaitain"))return;
  Bukkit.getPluginManager().registerEvents(this,plugin);
  Bukkit.getScheduler().runTaskTimer(plugin,()->{
   for(Player p:Bukkit.getOnlinePlayers()){
    UUID id=p.getUniqueId();
    if(!checking.add(id))continue;
    Custody.query(id,null,null).whenComplete((s,e)->Bukkit.getScheduler().runTask(plugin,()->{
     checking.remove(id);
     if(!p.isOnline()||e!=null)return;
     if(s==Custody.PRISONER){held.add(id);if(!salusa(p.getWorld()))confine(p);}
     else held.remove(id);
    }));
   }
  },20,100);
 }
 private boolean salusa(World w){return w.getKey().toString().equals("minecraft:salusa_secundus");}
 private World world(){return Bukkit.getWorld(NamespacedKey.minecraft("salusa_secundus"));}
 private void confine(Player p){
  World w=world();
  if(w==null||!p.teleport(w.getSpawnLocation()))p.kickPlayer("Salusa Secundus unavailable. Please reconnect.");
 }
 @EventHandler public void login(AsyncPlayerPreLoginEvent e){
  try{
   if(Custody.query(e.getUniqueId(),null,null).get(6,TimeUnit.SECONDS)==Custody.PRISONER)held.add(e.getUniqueId());
   else held.remove(e.getUniqueId());
  }catch(Exception ex){e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER,"Unable to verify sentence.");}
 }
 @EventHandler public void join(PlayerJoinEvent e){if(held.contains(e.getPlayer().getUniqueId()))confine(e.getPlayer());}
 @EventHandler(priority=EventPriority.HIGHEST) public void travel(PlayerTeleportEvent e){
  if(held.contains(e.getPlayer().getUniqueId())&&!salusa(e.getTo().getWorld()))e.setCancelled(true);
 }
 @EventHandler(priority=EventPriority.HIGHEST) public void respawn(PlayerRespawnEvent e){
  if(held.contains(e.getPlayer().getUniqueId())&&world()!=null)e.setRespawnLocation(world().getSpawnLocation());
 }
 @EventHandler public void changed(PlayerChangedWorldEvent e){
  Player p=e.getPlayer();
  if(held.contains(p.getUniqueId())&&!salusa(p.getWorld()))confine(p);
 }
}
