package com.example.duneterrain;
import java.util.*;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockFertilizeEvent;
import org.bukkit.event.world.StructureGrowEvent;
/** Adds a native-plant restriction without bypassing existing WorldGuard build decisions. */
public final class NativePlants implements Listener {
 private static final Map<String,Set<String>> PLANTS=Map.of("arrakis",Set.of("OAK_SAPLING"),"caladan",Set.of("OAK_SAPLING","BIRCH_SAPLING","MANGROVE_PROPAGULE","AZALEA","FLOWERING_AZALEA","JUNGLE_SAPLING","SPRUCE_SAPLING","CHERRY_SAPLING","BAMBOO","BAMBOO_SAPLING"),"kaitain",Set.of("OAK_SAPLING","BIRCH_SAPLING","DARK_OAK_SAPLING","SPRUCE_SAPLING","CHERRY_SAPLING","ACACIA_SAPLING"),"giedi_prime",Set.of("PALE_OAK_SAPLING"),"sigma_draconis_iv",Set.of("SPRUCE_SAPLING"));
 private static final Set<String> CROPS=Set.of("WHEAT","CARROTS","POTATOES","BEETROOTS","TORCHFLOWER_CROP","PITCHER_CROP","MELON","MELON_STEM","ATTACHED_MELON_STEM","PUMPKIN","PUMPKIN_STEM","ATTACHED_PUMPKIN_STEM","COCOA","SWEET_BERRY_BUSH","CAVE_VINES","CAVE_VINES_PLANT","SUGAR_CANE","NETHER_WART","BROWN_MUSHROOM","RED_MUSHROOM","KELP","KELP_PLANT");
 public static boolean frozenCrop(String world,String material,int cropY,int highestY){return world.equals("sigma_draconis_iv")&&CROPS.contains(material)&&!material.equals("SWEET_BERRY_BUSH")&&highestY<=cropY;}
 public static boolean allowed(String world,String material){
  if(!PLANTS.containsKey(world))return true;
  if((material.equals("MELON")||material.contains("MELON_STEM"))&&!world.equals("caladan"))return false;
  if((material.equals("PUMPKIN")||material.contains("PUMPKIN_STEM"))&&!Set.of("caladan","kaitain").contains(world))return false;
  if(material.equals("SWEET_BERRY_BUSH") || (world.equals("giedi_prime") && material.equals("POTATOES")))return true;
  if(world.equals("arrakis") && material.equals("WHEAT"))return true;
  if((world.equals("arrakis")||world.equals("giedi_prime"))&&CROPS.contains(material))return false;
  return !(material.endsWith("_SAPLING")||Set.of("MANGROVE_PROPAGULE","AZALEA","FLOWERING_AZALEA","BAMBOO","CRIMSON_FUNGUS","WARPED_FUNGUS").contains(material))||PLANTS.get(world).contains(material);
 }

 // Populate once during native generation. Revisiting a harvested chunk must not regenerate crops.
 @EventHandler public void wildTruffles(org.bukkit.event.world.ChunkPopulateEvent event) {
  var world=event.getWorld();
  if(!world.getName().equals("giedi_prime") || world.getEnvironment()!=org.bukkit.World.Environment.NORMAL)return;
  var chunk=event.getChunk();
  var random=new Random(world.getSeed() ^ 0x74727566666c65L ^ (chunk.getX()*341873128712L) ^ (chunk.getZ()*132897987541L));
  if(random.nextInt(5)!=0)return;
  for(int attempt=0;attempt<8;attempt++) {
   int x=1+random.nextInt(14), z=1+random.nextInt(14);
   int y=world.getHighestBlockYAt((chunk.getX()<<4)+x,(chunk.getZ()<<4)+z,org.bukkit.HeightMap.WORLD_SURFACE);
   if(y<=world.getMinHeight() || y+1>=world.getMaxHeight())continue;
   var soil=chunk.getBlock(x,y,z).getType();
   if(soil!=org.bukkit.Material.COARSE_DIRT && soil!=org.bukkit.Material.DIRT)continue;
   var bush=chunk.getBlock(x,y+1,z);
   if(bush.getType()!=org.bukkit.Material.AIR)continue;
   var key=new org.bukkit.NamespacedKey("dunerealms","custom_crop_"+x+"_"+(y+1)+"_"+z);
   var tags=chunk.getPersistentDataContainer();
   if(tags.has(key))continue;
   bush.setType(org.bukkit.Material.DEAD_BUSH,false);
   // No compact age tag denotes a ripe crop in Jarvis.
   tags.set(key,org.bukkit.persistence.PersistentDataType.STRING,"truffle");
   return;
  }
 }
 private static boolean allowedAt(org.bukkit.block.Block at,String material){
  var world=at.getWorld();
  if(allowed(world.getName(),material))return true;
  if(world.getEnvironment()!=org.bukkit.World.Environment.NORMAL||!world.isChunkLoaded(at.getX()>>4,at.getZ()>>4))return false;
  String suffix=(at.getX()&15)+"_"+at.getY()+"_"+(at.getZ()&15);
  var tags=at.getChunk().getPersistentDataContainer();
  if(world.getName().equals("arrakis") && material.equals("COCOA")
     && at.getBlockData() instanceof org.bukkit.block.data.type.Cocoa pod
     && at.getRelative(pod.getFacing()).getType()==org.bukkit.Material.OAK_LOG
     && tags.has(new org.bukkit.NamespacedKey("dunerealms","date_pod/"+suffix.replace('_','/')),org.bukkit.persistence.PersistentDataType.BYTE))return true;
  String id=tags.get(new org.bukkit.NamespacedKey("dunerealms","custom_crop_"+suffix),org.bukkit.persistence.PersistentDataType.STRING);
  if(material.equals("MANGROVE_PROPAGULE")&&"white_grapes".equals(id)
     &&Set.of("caladan","kaitain","sigma_draconis_iv").contains(world.getName()))return true;
  if(world.getName().equals("caladan")&&material.equals("MANGROVE_PROPAGULE")&&"witloof".equals(id))return true;
  if(world.getName().equals("sigma_draconis_iv")&&material.equals("ACACIA_SAPLING")&&"cabbage".equals(id))return true;
  if(!world.getName().equals("giedi_prime"))return false;
  if(material.equals("WHEAT")&&"corrupted_wheat".equals(id))return true;
  if(material.equals("TORCHFLOWER_CROP")&&"lettuce".equals(id))return true;
  return material.equals("BEETROOTS")&&"lettuce".equals(tags.get(new org.bukkit.NamespacedKey("dunerealms","regional_crop_"+suffix),org.bukkit.persistence.PersistentDataType.STRING));
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void place(BlockPlaceEvent event){if(!allowedAt(event.getBlock(),event.getBlock().getType().name())){event.setCancelled(true);event.getPlayer().sendMessage("That plant is not native to this world.");}}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void crop(BlockGrowEvent event){var at=event.getBlock();var world=at.getWorld();var material=event.getNewState().getType().name();if(!allowedAt(at,material)||frozenCrop(world.getName(),material,at.getY(),world.getHighestBlockYAt(at.getLocation())))event.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void fertilize(BlockFertilizeEvent event){for(var state:event.getBlocks()){var world=state.getWorld();if(!allowedAt(state.getBlock(),state.getType().name())||frozenCrop(world.getName(),state.getType().name(),state.getY(),world.getHighestBlockYAt(state.getLocation()))){event.setCancelled(true);return;}}}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void grow(StructureGrowEvent event){var at=event.getLocation();if(!allowed(at.getWorld().getName(),at.getBlock().getType().name()))event.setCancelled(true);}
}
