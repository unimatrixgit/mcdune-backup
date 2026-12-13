package com.dunerealms.jarvis;
import org.bukkit.*;
import org.bukkit.event.*;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.plugin.Plugin;
/** Network defaults, including worlds loaded after startup. */
final class WorldDefaults implements Listener {
 private final int radius;
 private WorldDefaults(Plugin plugin) {
  radius=plugin.getConfig().getInt("fire-spread-radius-around-player",32);
 }
 static void start(Plugin plugin){
  var defaults=new WorldDefaults(plugin);
  Bukkit.getPluginManager().registerEvents(defaults,plugin);
  Bukkit.getWorlds().forEach(defaults::apply);
 }
 private void apply(World world){
  var rule=GameRule.getByName("fire_spread_radius_around_player");
  if(rule!=null && rule.getType()==Integer.class) {
   @SuppressWarnings("unchecked") var numeric=(GameRule<Integer>)rule;
   if(!Integer.valueOf(radius).equals(world.getGameRuleValue(numeric))) world.setGameRule(numeric,radius);
  } else if(!Boolean.valueOf(radius!=0).equals(world.getGameRuleValue(GameRule.DO_FIRE_TICK))) {
   world.setGameRule(GameRule.DO_FIRE_TICK,radius!=0);
  }
  boolean infiniteWater=world.getEnvironment()==World.Environment.NORMAL
   && (world.getName().equals("caladan")||world.getName().equals("kaitain"));
  world.setGameRule(GameRule.WATER_SOURCE_CONVERSION,infiniteWater);
 }
 @EventHandler public void world(WorldLoadEvent event){apply(event.getWorld());}
 @EventHandler public void server(ServerLoadEvent event){Bukkit.getWorlds().forEach(this::apply);}
}
