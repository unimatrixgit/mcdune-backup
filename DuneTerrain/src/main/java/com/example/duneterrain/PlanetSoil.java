package com.example.duneterrain;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Snowable;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.plugin.Plugin;

/** Bounded native soil weathering; never loads a chunk or regenerates terrain. */
public final class PlanetSoil {
 private static final Set<String> PLANETS=Set.of("arrakis","giedi_prime","sigma_draconis_iv");
 private static final Set<Plugin> STARTED=Collections.newSetFromMap(new WeakHashMap<>());
 private final Plugin owner;
 private int round;
 private PlanetSoil(Plugin owner){this.owner=owner;}
 public static void start(Plugin owner){if(!STARTED.add(owner))return;SigmaHeat.start(owner);var feature=new PlanetSoil(owner);Bukkit.getScheduler().runTaskTimer(owner,feature::tick,100,20);owner.getLogger().info("Planet soil weathering active; loaded chunks only, roofs and nearby water preserved");}
 static boolean source(Material material){return material==Material.GRASS_BLOCK||material==Material.DIRT;}
 static boolean exposed(Block soil){return soil.getWorld().getHighestBlockYAt(soil.getX(),soil.getZ(),HeightMap.WORLD_SURFACE)==soil.getY();}
 /** Unknown adjacent chunks retain soil. Waterlogged blocks hydrate like water. */
 static boolean hydrated(Block soil){
  World world=soil.getWorld();
  for(int x=soil.getX()-4;x<=soil.getX()+4;x++)for(int z=soil.getZ()-4;z<=soil.getZ()+4;z++){
   if(!world.isChunkLoaded(x>>4,z>>4))return true;
   for(int y=soil.getY();y<=soil.getY()+1&&y<world.getMaxHeight();y++){
    Block at=world.getBlockAt(x,y,z);if(at.getType()==Material.WATER||at.getBlockData() instanceof Waterlogged water&&water.isWaterlogged())return true;
   }
  }
  return false;
 }
 static Material target(String planet){return switch(planet){case "arrakis"->Material.SAND;case "giedi_prime"->Material.COARSE_DIRT;case "sigma_draconis_iv"->Material.GRASS_BLOCK;default->null;};}
 static boolean weatheringActive(World world){
  String name=world.getName();
  return PLANETS.contains(name)&&(!name.equals("sigma_draconis_iv")||world.hasStorm());
 }
 private void tick(){
  int current=round++;
  for(World world:Bukkit.getWorlds()){
   if(!weatheringActive(world))continue;
   Chunk[] chunks=world.getLoadedChunks();if(chunks.length==0)continue;
   for(int i=0;i<Math.min(8,chunks.length);i++){
    Chunk chunk=chunks[Math.floorMod(current*8+i,chunks.length)];
    for(int j=0;j<2;j++){
     int x=(chunk.getX()<<4)+ThreadLocalRandom.current().nextInt(16),z=(chunk.getZ()<<4)+ThreadLocalRandom.current().nextInt(16);
     int y=world.getHighestBlockYAt(x,z,HeightMap.WORLD_SURFACE);if(y<world.getMinHeight()||y>=world.getMaxHeight()-1)continue;
     Block block=world.getBlockAt(x,y,z);if(source(block.getType())&&exposed(block)&&!hydrated(block))weather(block);
    }
   }
  }
 }
 private void weather(Block block){
  Material material=target(block.getWorld().getName());if(material==null)return;
  BlockData before=block.getBlockData();BlockData next=material.createBlockData();
  if(block.getWorld().getName().equals("sigma_draconis_iv")){
   // Native snowy grass plus a thin snow layer is the frozen-ground representation.
   if(!block.getRelative(0,1,0).getType().isAir())return;
   ((Snowable)next).setSnowy(true);
   Block cover=block.getRelative(0,1,0);if(SigmaHeat.heated(cover))return;BlockData air=cover.getBlockData();cover.setType(Material.SNOW,false);log(cover,air,cover.getBlockData());
  }
  block.setBlockData(next,true);log(block,before,next);
 }
 private void log(Block block,BlockData before,BlockData after){
  Plugin core=Bukkit.getPluginManager().getPlugin("CoreProtect");if(core==null||!core.isEnabled())return;
  try{Object api=core.getClass().getMethod("getAPI").invoke(core);api.getClass().getMethod("logRemoval",String.class,Location.class,Material.class,BlockData.class).invoke(api,"#DuneClimate",block.getLocation(),before.getMaterial(),before);api.getClass().getMethod("logPlacement",String.class,Location.class,Material.class,BlockData.class).invoke(api,"#DuneClimate",block.getLocation(),after.getMaterial(),after);}catch(ReflectiveOperationException failure){owner.getLogger().warning("Soil weathering CoreProtect logging unavailable: "+failure.getClass().getSimpleName());}
 }
}
