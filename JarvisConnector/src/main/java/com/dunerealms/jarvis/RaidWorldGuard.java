package com.dunerealms.jarvis;
import java.lang.reflect.Array;
import org.bukkit.*;
import org.bukkit.block.Block;
import static com.dunerealms.jarvis.NativeReflection.*;

/** Read-only queries against the reviewed installed WorldGuard API. Missing protection fails closed. */
final class RaidWorldGuard {
 private final ClassLoader loader;private final Object container,query,mobFlags,miningFlags;
 RaidWorldGuard()throws ReflectiveOperationException{
  var plugin=Bukkit.getPluginManager().getPlugin("WorldGuard");if(plugin==null||!plugin.isEnabled())throw new IllegalStateException("WorldGuard protection unavailable");loader=plugin.getClass().getClassLoader();
  container=call(call(callStatic(loader.loadClass("com.sk89q.worldguard.WorldGuard"),"getInstance"),"getPlatform"),"getRegionContainer");
  query=call(container,"createQuery");mobFlags=flags("MOB_SPAWNING");miningFlags=flags("BLOCK_BREAK");
 }
 private Object flags(String...names)throws ReflectiveOperationException{
  Object values=Array.newInstance(loader.loadClass("com.sk89q.worldguard.protection.flags.StateFlag"),names.length);Class<?> flags=loader.loadClass("com.sk89q.worldguard.protection.flags.Flags");
  for(int i=0;i<names.length;i++)Array.set(values,i,flags.getField(names[i]).get(null));return values;
 }
 private Object regions(Block b)throws ReflectiveOperationException{
  Object manager=call(container,"get",callStatic(loader.loadClass("com.sk89q.worldedit.bukkit.BukkitAdapter"),"adapt",b.getWorld()));if(manager==null)throw new IllegalStateException("Region storage unavailable");
  return call(manager,"getApplicableRegions",callStatic(loader.loadClass("com.sk89q.worldedit.math.BlockVector3"),"at",b.getX(),b.getY(),b.getZ()));
 }
 boolean wilderness(Block b){try{
  Object r=regions(b);if(((Number)call(r,"size")).intValue()!=0)return false;
  // WorldGuard's build query merges BUILD with BLOCK_BREAK; treating both raw flags as an AND would wrongly deny unset wilderness flags.
  var method=query.getClass().getMethod("testBuild",loader.loadClass("com.sk89q.worldedit.util.Location"),loader.loadClass("com.sk89q.worldguard.protection.association.RegionAssociable"),miningFlags.getClass());
  return RaidProtectionPolicy.mining(0,Boolean.TRUE.equals(method.invoke(query,callStatic(loader.loadClass("com.sk89q.worldedit.bukkit.BukkitAdapter"),"adapt",b.getLocation()),null,miningFlags)));
 }catch(Exception unavailable){return false;}}
 boolean harvest(org.bukkit.entity.Player player,Block block){
  try{
   var plugin=Bukkit.getPluginManager().getPlugin("WorldGuard");
   if(plugin==null||!plugin.isEnabled())return false;
   Object actor=call(plugin,"wrapPlayer",player);
   var method=query.getClass().getMethod("testBuild",loader.loadClass("com.sk89q.worldedit.util.Location"),
       loader.loadClass("com.sk89q.worldguard.protection.association.RegionAssociable"),miningFlags.getClass());
   return Boolean.TRUE.equals(method.invoke(query,callStatic(loader.loadClass("com.sk89q.worldedit.bukkit.BukkitAdapter"),
       "adapt",block.getLocation()),actor,miningFlags));
  }catch(Exception unavailable){return false;}
 }
 boolean spawn(Block b,String targetClan){
  try{Object r=regions(b);if(!Boolean.TRUE.equals(call(r,"testState",(Object)null,mobFlags)))return false;
   java.util.List<String> ids=new java.util.ArrayList<>();for(Object region:(Iterable<?>)call(r,"getRegions"))ids.add(String.valueOf(call(region,"getId")));
   return RaidProtectionPolicy.spawn(ids,targetClan,true,b.getWorld().getDifficulty()==Difficulty.PEACEFUL);
  }catch(Exception unavailable){return false;}
 }
}
