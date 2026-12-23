package com.example.duneterrain;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.generator.*;
class SalusaDryTerrainTest {
 @Test void finalPopulationRemovesWaterButKeepsOreAndDryTerrain()throws Exception{
  Class<?> c=Class.forName("com.example.duneterrain.SalusaTerrain$DryTerrain");var ctor=c.getDeclaredConstructor(java.util.Set.class);ctor.setAccessible(true);var pass=(BlockPopulator)ctor.newInstance(java.util.Set.of(Material.IRON_ORE));
  var world=mock(WorldInfo.class);when(world.getMinHeight()).thenReturn(0);when(world.getMaxHeight()).thenReturn(1);
  var region=mock(LimitedRegion.class);when(region.getType(anyInt(),anyInt(),anyInt())).thenReturn(Material.STONE);when(region.getBlockData(anyInt(),anyInt(),anyInt())).thenReturn(mock(BlockData.class));
  when(region.getType(0,0,0)).thenReturn(Material.WATER);when(region.getType(0,0,1)).thenReturn(Material.BUBBLE_COLUMN);when(region.getType(0,0,2)).thenReturn(Material.IRON_ORE);when(region.getType(0,0,3)).thenReturn(Material.ICE);
  when(region.getType(2,0,2)).thenReturn(Material.COAL_ORE);
  var wet=mock(Waterlogged.class);when(wet.isWaterlogged()).thenReturn(true);when(region.getBlockData(1,0,1)).thenReturn(wet);
  pass.populate(world,new java.util.Random(1),0,0,region);
  verify(region).setType(0,0,0,Material.AIR);verify(region).setType(0,0,1,Material.AIR);verify(region).setType(0,0,3,Material.STONE);verify(region,never()).setType(eq(0),eq(0),eq(2),any());verify(region).setType(2,0,2,Material.STONE);verify(wet).setWaterlogged(false);verify(region).setBlockData(1,0,1,wet);
 }
}
