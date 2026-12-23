package com.example.duneterrain;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.generator.*;
/** After vanilla carving, before structures/decorations: preserve their intentionally dry rooms. */
public final class OceanAquifers {
 public static void flood(WorldInfo world,int cx,int cz,ChunkGenerator.ChunkData data,String planet){
  if(planet.equals("arrakis")){for(int x=0;x<16;x++)for(int z=0;z<16;z++)for(int y=Math.max(world.getMinHeight()+1,data.getMinHeight());y<data.getMaxHeight();y++)if(data.getType(x,y,z)==Material.WATER)data.setBlock(x,y,z,Material.AIR);return;}
  if(planet.equals("giedi_prime")){for(int x=0;x<16;x++)for(int z=0;z<16;z++)for(int y=Math.max(world.getMinHeight()+1,data.getMinHeight());y<data.getMaxHeight();y++)if(data.getType(x,y,z)==Material.WATER||data.getType(x,y,z)==Material.LAVA)data.setBlock(x,y,z,Material.AIR);return;}
  if(!Set.of("caladan","kaitain").contains(planet))return;
  for(int x=0;x<16;x++)for(int z=0;z<16;z++){
   if(TemperateLandscape.height(world.getSeed(),cx*16+x,cz*16+z,planet)>=TemperateLandscape.SEA)continue;
   for(int y=Math.max(world.getMinHeight()+1,data.getMinHeight());y<=Math.min(TemperateLandscape.SEA,data.getMaxHeight()-1);y++){var type=data.getType(x,y,z);if(type==Material.AIR||type==Material.CAVE_AIR||type==Material.VOID_AIR)data.setBlock(x,y,z,Material.WATER);}
  }
 }
}
