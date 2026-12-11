package com.example.duneterrain;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.plugin.Plugin;
/** World-specific wildlife. NPC/custom-plugin spawns and existing pets keep their own owners. */
public final class PlanetMobs implements Listener {
 private static final Set<String> NETHER=Set.of("BLAZE","GHAST","HOGLIN","MAGMA_CUBE","PIGLIN","PIGLIN_BRUTE","STRIDER","WITHER_SKELETON","ZOGLIN","ZOMBIFIED_PIGLIN","SKELETON","ENDERMAN");
 private static final Set<String> PASSIVE=Set.of("ALLAY","ARMADILLO","AXOLOTL","BAT","BEE","CAMEL","CAT","CHICKEN","COD","COW","DONKEY","FROG","GLOW_SQUID","HORSE","MUSHROOM_COW","MOOSHROOM","MULE","OCELOT","PARROT","PIG","PUFFERFISH","RABBIT","SALMON","SHEEP","SNIFFER","SNOWMAN","SNOW_GOLEM","SQUID","STRIDER","TADPOLE","TROPICAL_FISH","TURTLE","VILLAGER","WANDERING_TRADER");
 public static boolean allowed(String planet,String mob,boolean island){if("sigma_draconis_iv".equals(planet)&&"GOAT".equals(mob)||allowedColdPig(planet,mob))return true;return switch(planet){case "caladan"->!mob.equals("CREEPER");case "kaitain"->PASSIVE.contains(mob);case "giedi_prime"->NETHER.contains(mob)||mob.equals("ZOMBIE")||mob.equals("CREAKING")||mob.equals("COW");case "sigma_draconis_iv"->Set.of("SKELETON","STRAY","WITHER_SKELETON","BOGGED").contains(mob)||island&&Set.of("MUSHROOM_COW","MOOSHROOM","SULFUR_CUBE").contains(mob);default->true;};}
 public static boolean allowedSpawn(String planet,String mob,boolean island,String reason){return allowed(planet,mob,island)||planet.equals("giedi_prime")&&(reason.equals("SPAWNER")&&Set.of("SKELETON","ZOMBIE","SPIDER","CAVE_SPIDER").contains(mob)||mob.equals("WARDEN"));}
 public static void start(Plugin plugin){Bukkit.getPluginManager().registerEvents(new PlanetMobs(),plugin);Bukkit.getPluginManager().registerEvents(new KaitainLivestock(plugin),plugin);Bukkit.getPluginManager().registerEvents(new NativePlants(),plugin);PlanetSoil.start(plugin);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void spawning(CreatureSpawnEvent event){if(sigmaColdPig(event))return;var e=event.getEntity();String planet=e.getWorld().getName();if(!TemperateLandscape.enabled(planet))return;
  if(e instanceof PiglinAbstract piglin&&planet.equals("giedi_prime"))piglin.setImmuneToZombification(true);if(e instanceof Hoglin hoglin&&planet.equals("giedi_prime"))hoglin.setImmuneToZombification(true);
  if(event.getSpawnReason()==CreatureSpawnEvent.SpawnReason.CUSTOM||e.hasMetadata("NPC")||e instanceof Tameable pet&&pet.isTamed())return;
  if (e instanceof Cow cow && planet.equals("giedi_prime")) {
   cow.setVariant(Cow.Variant.COLD);
   cow.customName(net.kyori.adventure.text.Component.text("Mutated Cow"));
  }
  var at=e.getLocation();if(planet.equals("sigma_draconis_iv")&&e.getType().name().equals("SULFUR_CUBE")&&at.getBlock().getBiome().getKey().getKey().equals("sulfur_caves"))return;if(!allowedSpawn(planet,e.getType().name(),TemperateLandscape.islandDistance(e.getWorld().getSeed(),at.getBlockX(),at.getBlockZ())<112,event.getSpawnReason().name()))event.setCancelled(true);
 }
 private static boolean allowedColdPig(String world,String type){return "sigma_draconis_iv".equals(world)&&"PIG".equals(type);}
 private static boolean sigmaColdPig(CreatureSpawnEvent event){
  if(!(event.getEntity() instanceof Pig pig)||!allowedColdPig(pig.getWorld().getName(),"PIG")
      ||event.getSpawnReason()==CreatureSpawnEvent.SpawnReason.CUSTOM||pig.hasMetadata("NPC"))return false;
  pig.setVariant(Pig.Variant.COLD);
  return true;
 }
 @EventHandler public void loaded(ServerLoadEvent event){var world=Bukkit.getWorld("giedi_prime");if(world!=null){world.setTime(18000);world.setStorm(false);world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE,false);world.setGameRule(GameRule.DO_WEATHER_CYCLE,false);}var arrakis=Bukkit.getWorld("arrakis");if(arrakis!=null)arrakis.setGameRule(GameRule.WATER_SOURCE_CONVERSION,false);}
}
