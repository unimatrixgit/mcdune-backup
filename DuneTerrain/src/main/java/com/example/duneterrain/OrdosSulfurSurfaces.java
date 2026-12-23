package com.example.duneterrain;

import java.util.Set;
import org.bukkit.Material;
import org.bukkit.generator.WorldInfo;
import org.bukkit.generator.ChunkGenerator.ChunkData;

/** Native sulfur/cinnabar cave lining, between vanilla carving and vanilla decoration. */
public final class OrdosSulfurSurfaces {
 private static final Material SULFUR=Material.matchMaterial("SULFUR"),CINNABAR=Material.matchMaterial("CINNABAR");
 private static final Set<Material> ROCK=Set.of(Material.STONE,Material.DEEPSLATE,Material.TUFF,Material.GRANITE,Material.DIORITE,Material.ANDESITE);
 private static final int[][] SIDES={{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
 public static void apply(WorldInfo world,int chunkX,int chunkZ,ChunkData data){
  if(!world.getName().equals("sigma_draconis_iv")||SULFUR==null||CINNABAR==null)return;
  int min=Math.max(data.getMinHeight()+1,-44),max=Math.min(data.getMaxHeight()-2,34);long seed=world.getSeed();
  for(int x=0;x<16;x++)for(int z=0;z<16;z++){
   int gx=chunkX*16+x,gz=chunkZ*16+z;
   if(!TemperateLandscape.sulfurPocket(seed,gx,0,gz))continue;
   for(int y=min;y<=max;y++){
    if(!ROCK.contains(data.getType(x,y,z)))continue;
    boolean exposed=false;
    for(int[] side:SIDES){int nx=x+side[0],ny=y+side[1],nz=z+side[2];if(nx>=0&&nx<16&&nz>=0&&nz<16&&data.getType(nx,ny,nz).isAir()){exposed=true;break;}}
    if(!exposed)continue;
    paint(data,seed,chunkX,chunkZ,x,y,z,min,max);
    for(int[] side:SIDES)paint(data,seed,chunkX,chunkZ,x+side[0],y+side[1],z+side[2],min,max);
   }
  }
 }
 private static void paint(ChunkData data,long seed,int cx,int cz,int x,int y,int z,int min,int max){
  if(x<0||x>=16||z<0||z>=16||y<min||y>max||!ROCK.contains(data.getType(x,y,z)))return;
  int gx=cx*16+x,gz=cz*16+z;if(!TemperateLandscape.sulfurPocket(seed,gx,y,gz))return;
  boolean red=TemperateLandscape.noise(seed^0x43494e4e41424152L,gx+y*2,gz-y,24)>.25;
  data.setBlock(x,y,z,red?CINNABAR:SULFUR);
 }
}
