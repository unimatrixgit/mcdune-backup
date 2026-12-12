package com.example.duneterrain;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.event.world.ChunkPopulateEvent;
import org.bukkit.persistence.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NativePlantsTruffleTest {
 @Test void wildCropsAreMarkedAtChunkLocalCoordinatesAndNeverReplaceOtherPlants(){
  var event=mock(ChunkPopulateEvent.class);
  var world=mock(World.class);
  var chunk=mock(Chunk.class);
  var soil=mock(Block.class);
  var site=mock(Block.class);
  var tags=mock(PersistentDataContainer.class);
  when(event.getWorld()).thenReturn(world);
  when(event.getChunk()).thenReturn(chunk);
  when(world.getEnvironment()).thenReturn(World.Environment.NORMAL);
  when(world.getMaxHeight()).thenReturn(320);
  when(world.getHighestBlockYAt(anyInt(),anyInt(),eq(HeightMap.WORLD_SURFACE))).thenReturn(72);
  when(chunk.getX()).thenReturn(-3);
  when(chunk.getZ()).thenReturn(17);
  when(chunk.getBlock(anyInt(),eq(72),anyInt())).thenReturn(soil);
  when(chunk.getBlock(anyInt(),eq(73),anyInt())).thenReturn(site);
  when(chunk.getPersistentDataContainer()).thenReturn(tags);
  when(soil.getType()).thenReturn(Material.COARSE_DIRT);
  when(site.getType()).thenReturn(Material.AIR);
  var plants=new NativePlants();
  when(world.getName()).thenReturn("caladan");
  plants.wildTruffles(event);
  verify(event,never()).getChunk();
  when(world.getName()).thenReturn("giedi_prime");
  long seed=0;
  while(new java.util.Random(seed ^ 0x74727566666c65L ^ (-3*341873128712L) ^ (17*132897987541L)).nextInt(5)!=0)seed++;
  when(world.getSeed()).thenReturn(seed);
  plants.wildTruffles(event);
  verify(site).setType(Material.DEAD_BUSH,false);
  var x=org.mockito.ArgumentCaptor.forClass(Integer.class);
  var z=org.mockito.ArgumentCaptor.forClass(Integer.class);
  verify(chunk).getBlock(x.capture(),eq(73),z.capture());
  verify(tags).set(new NamespacedKey("dunerealms","custom_crop_"+x.getValue()+"_73_"+z.getValue()),PersistentDataType.STRING,"truffle");
  when(site.getType()).thenReturn(Material.DEAD_BUSH);
  plants.wildTruffles(event);
  verify(site,times(1)).setType(any(),anyBoolean());
 }
 @Test void berryBushesCanGrowOnAllRecipeWorlds(){
  for(String world:new String[]{"caladan","kaitain","salusa_secundus","arrakis","giedi_prime","sigma_draconis_iv"})
   assertTrue(NativePlants.allowed(world,"SWEET_BERRY_BUSH"));
  assertTrue(NativePlants.allowed("giedi_prime","DEAD_BUSH"));
 }
}
