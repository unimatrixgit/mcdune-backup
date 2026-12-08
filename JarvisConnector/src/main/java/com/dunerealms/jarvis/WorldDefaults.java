package com.dunerealms.jarvis;
import org.bukkit.*;
import org.bukkit.event.*;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.plugin.Plugin;
/** Network defaults, including worlds loaded after startup. */
final class WorldDefaults implements Listener {
 static void start(Plugin plugin){Bukkit.getPluginManager().registerEvents(new WorldDefaults(),plugin);Bukkit.getWorlds().forEach(WorldDefaults::apply);}
 private static void apply(World world){
  world.setGameRule(GameRule.DO_FIRE_TICK,false);
  boolean infiniteWater=world.getEnvironment()==World.Environment.NORMAL
   && (world.getName().equals("caladan")||world.getName().equals("kaitain"));
  world.setGameRule(GameRule.WATER_SOURCE_CONVERSION,infiniteWater);
 }
 @EventHandler public void world(WorldLoadEvent event){apply(event.getWorld());}
 @EventHandler public void server(ServerLoadEvent event){Bukkit.getWorlds().forEach(WorldDefaults::apply);}
}
