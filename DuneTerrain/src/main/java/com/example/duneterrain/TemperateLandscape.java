package com.example.duneterrain;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Biome;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.generator.ChunkGenerator.ChunkData;
import org.bukkit.generator.WorldInfo;

/** Seeded world profiles. Existing planet-specific ore placement runs afterwards. */
public final class TemperateLandscape {
 public static final int SEA=64;
 public static boolean enabled(String planet){return Set.of("caladan","kaitain","giedi_prime","sigma_draconis_iv").contains(planet);}
 private static long mix(long v){v=(v^(v>>>30))*0xbf58476d1ce4e5b9L;v=(v^(v>>>27))*0x94d049bb133111ebL;return v^(v>>>31);}
 private static double point(long seed,long x,long z){return (mix(seed^x*0x9e3779b97f4a7c15L^z*0xc2b2ae3d27d4eb4fL)>>>11)*0x1.0p-52-1;}
 private static double lerp(double a,double b,double t){return a+(b-a)*t;}
 private static double smooth(double t){return t*t*t*(t*(t*6-15)+10);}
 static double noise(long seed,int x,int z,int size){long cx=Math.floorDiv(x,size),cz=Math.floorDiv(z,size);double tx=smooth(Math.floorMod(x,size)/(double)size),tz=smooth(Math.floorMod(z,size)/(double)size);return lerp(lerp(point(seed,cx,cz),point(seed,cx+1,cz),tx),lerp(point(seed,cx,cz+1),point(seed,cx+1,cz+1),tx),tz);}
 // Multi-scale continuous terrain with broad, domain-warped climate regions.
 private static double layered(long seed,int x,int z,int size){return .58*noise(seed,x,z,size)+.27*noise(seed^0x641L,x,z,Math.max(24,size/2))+.11*noise(seed^0x182L,x,z,Math.max(16,size/4))+.04*noise(seed^0x93L,x,z,Math.max(12,size/8));}
 private static double climate(long seed,int x,int z,int size){int wx=(int)Math.round(x+noise(seed^91,x,z,size*2)*size*.24),wz=(int)Math.round(z+noise(seed^172,x,z,size*2)*size*.24);return .85*noise(seed,wx,wz,size)+.15*noise(seed^421,wx,wz,Math.max(48,size/3));}
 private static double ridge(double n){return Math.sqrt(n*n+.012)-Math.sqrt(.012);}
 private static double clamp(double n){return Math.max(0,Math.min(1,n));}
 private static double beachWidth(long seed,int x,int z){return 4+noise(seed^623,x,z,96)*2;}
 private static double riverDistance(long seed,int x,int z){return Math.abs(climate(seed^0x5249564552L,x,z,620));}
 private static double riverHeight(long seed,int x,int z,double height){if(height<=SEA-4||height>=SEA+45)return height;double bank=1-smooth(clamp((riverDistance(seed,x,z)-.014)/.065));double highland=1-smooth(clamp((height-SEA-25)/20));return lerp(height,SEA-3,bank*highland);}
 private static double mountains(long seed,int x,int z){double spine=1-smooth(clamp((Math.abs(climate(seed^0x4d4f554e5441494eL,x,z,1400))-.025)/.24));return spine*(75+layered(seed^5231,x,z,500)*30);}
 private static Biome frozenDesert(){var biome=Registry.BIOME.get(NamespacedKey.fromString("dunerealms:frozen_desert"));return biome==null?Biome.SNOWY_PLAINS:biome;}
 static boolean ordosBadlands(long seed,int x,int z){int h=height(seed,x,z,"sigma_draconis_iv");return h>SEA+4&&h<150&&islandDistance(seed,x,z)>=240&&climate(seed^0x5445525241434f54L,x,z,1500)>.60;}
 private static Biome sulfurBiome(){return Registry.BIOME.get(NamespacedKey.minecraft("sulfur_caves"));}
 static boolean sulfurPocket(long seed,int x,int y,int z){return y<35&&y> -45&&OrdosSulfurRange.near(islandDistance(seed,x,z))&&climate(seed^0x53554c465552L,x,z,900)>.24;}
 public static int height(long seed,int x,int z,String planet){
  int raw=terrainHeight(seed,x,z,planet);
  if(!planet.equals("kaitain"))return raw;
  double d=atollDistance(seed,x,z);
  if(d>=104)return raw;
  return Math.max(raw,SEA+10-(int)Math.round(18*Math.pow(d/104,3)));
 }
 static double atollDistance(long seed,int x,int z){
  long key=mix(seed^Math.floorDiv(x,1024)*341873128712L^Math.floorDiv(z,1024)*132897987541L);
  int a=x-Math.floorMod(x,1024)+256+(int)((key>>>8)&511);
  int b=z-Math.floorMod(z,1024)+256+(int)((key>>>20)&511);
  double d=Math.hypot(x-a,z-b);
  if(d>116||Math.hypot(a,b)<550)return Double.POSITIVE_INFINITY;
  if(terrainHeight(seed,a,b,"kaitain")>SEA-6)return Double.POSITIVE_INFINITY;
  for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)
   if(terrainHeight(seed,a+dx*110,b+dz*110,"kaitain")>=SEA-2)return Double.POSITIVE_INFINITY;
  return d+noise(seed^719,x,z,38)*10;
 }
 private static int terrainHeight(long seed,int x,int z,String planet){
  double fade=smooth(clamp((Math.hypot((double)x,z)-192)/256));
  if(planet.equals("sigma_draconis_iv")){
   double distance=islandDistance(seed,x,z);
   double field=Math.max(0,Math.min(1,(layered(seed^31,x,z,600)+.3)*3)),continent=layered(seed,x,z,1100);double h=78+continent*30+field*ridge(layered(seed^19,x,z,260))*64+noise(seed^927,x,z,70)*1.5+mountains(seed,x,z)*field*.85;
   double ocean=smooth(Math.max(0,Math.min(1,(-continent-.15)/.3)));h=lerp(h,62+(continent+.3)*75+field*ridge(layered(seed^19,x,z,260))*18,ocean);if(distance>=240&&h>SEA+4&&h<120&&climate(seed^974,x,z,1200)<-.18)h+=ridge(layered(seed^163,x,z,90))*9;
   // Raise the inland spruce belt without shifting coastlines or sulfur islands.
   h+=fade*smooth(clamp((distance-240)/160))*smooth(clamp((h-78)/38))*(12+16*field);
   // Glacial cirques with steep frozen rims, fading out before sulfur islands.
   double ice=Math.abs(noise(seed^81123,x,z,300));
   h+=fade*smooth(clamp((distance-240)/120))*smooth(clamp((h-65)/24))
       *(26*(1-smooth(clamp(Math.abs(ice-.38)/.18)))-13*(1-smooth(clamp(ice/.3))));
   if(distance<240){
    double islandHeight=volcanicHeight(seed,x,z,distance);
    if(distance>95)islandHeight=lerp(islandHeight,SEA-12,smooth(clamp((distance-95)/65)));h=lerp(h,islandHeight,1-smooth(clamp((distance-130)/110)));}return (int)Math.round(Math.max(16,h));
  }
  if(planet.equals("giedi_prime")){
   // Benched, open-cast depressions with bands of exposed ash.
   double cut=32*smooth(clamp((noise(seed^48293,x,z,275)-.32)/.54));
   double bench=4*Math.floor(cut/4)+4*smooth(clamp((cut%4-1)/2));
   return (int)Math.round(Math.max(24,giediGround(seed,x,z)-fade*bench));}
  boolean island=planet.equals("caladan");double continent=layered(seed,x,z,island?600:950)+.3*layered(seed^19,x,z,island?210:420)+(island?-.16:.4);
  double spawn=Math.max(0,1-Math.hypot((double)x,z)/220);if(spawn>0)continent=Math.max(continent,spawn*spawn*.85);
  double hills=layered(seed^734,x,z,island?220:260),detail=layered(seed^927,x,z,70);
  double h=island?SEA-18+continent*90+ridge(hills)*48*Math.max(0,Math.min(1,(continent+.2)*3))+detail*4:SEA+continent*30+hills*8+detail*2;
  if(island)h+=mountains(seed,x,z)*smooth(clamp((continent+.06)/.5));
  if(island){
   // Cut winding sea inlets through raised rocky headlands.
   double coast=smooth(clamp((h-44)/30))*(1-smooth(clamp((h-92)/40)));
   double inlet=1-smooth(clamp((Math.abs(climate(seed^4712,x,z,480))-.018)/.13));
   h+=fade*coast*(14-53*inlet);
  }else if(planet.equals("kaitain")){
   // Low rolling flower terraces above the beaches.
   h+=fade*smooth(clamp((h-70)/14))*7*noise(seed^71802,x,z,145);
  }
  h=riverHeight(seed,x,z,h);return (int)Math.round(Math.max(12,Math.min(245,h)));
 }
 private static double giediGround(long seed,int x,int z){double spawn=Math.max(0,1-Math.hypot((double)x,z)/220),terrain=layered(seed,x,z,1100);if(spawn>0)terrain=Math.max(terrain,spawn*.6);double h=66+terrain*40+layered(seed^19,x,z,300)*7+mountains(seed,x,z);double canyon=1-smooth(clamp((Math.abs(climate(seed^0x43414e594f4eL,x,z,900))-.012)/.07));return h-canyon*(26+ridge(layered(seed^812,x,z,320))*20);}
 // Shared warped contours keep the basalt, sulfur and crater lake aligned across chunk edges.
 static double contour(long seed,int x,int z,double d){
  return d+smooth(clamp(d/24))*(noise(seed^841,x,z,23)*8+noise(seed^842,x,z,8)*3)
          +smooth(clamp(d/6))*noise(seed^843,x,z,5)*1.25;
 }
 static double volcanicHeight(long seed,int x,int z,double d){
  double base=SEA+5+clamp(1-d/112)*5;
  if(d>=72)return base;
  double r=contour(seed,x,z,d);
  if(r<=6)return SEA+27;
  double ridge=SEA+36+noise(seed^844,x,z,10)*4+noise(seed^845,x,z,4)*2;
  if(r<12)return lerp(SEA+27,ridge,smooth((r-6)/6));
  double flank=Math.pow(clamp((57-r)/45),1.45);
  return lerp(base,ridge,flank)+4*noise(seed^846,x,z,12)*flank*(1-flank);
 }
 static boolean sulfurVein(long seed,int x,int z,double r){
  return r>7 && r<59 && noise(seed^847,x,z,9)+.45*noise(seed^848,x,z,3)>.02+(r/59)*.32;
 }
 private static class Minerals {
  static final Material SULFUR=Material.matchMaterial("SULFUR");
 }
 public static boolean lavaSurface(long seed,int x,int z){return false;}
 public static double islandDistance(long seed,int x,int z){long cx=Math.floorDiv(x,1024),cz=Math.floorDiv(z,1024),key=mix(seed^cx*0x9e3779b97f4a7c15L^cz*0xc2b2ae3d27d4eb4fL^0x4d555348524f4f4dL);if((key&127)!=0)return Double.POSITIVE_INFINITY;long centerX=cx*1024+384+Math.floorMod(key>>>8,256),centerZ=cz*1024+384+Math.floorMod(key>>>24,256);return Math.hypot(x-(double)centerX,z-(double)centerZ);}
 static boolean kaitainMushrooms(long seed,int x,int z,int height){
  if(height>SEA && atollDistance(seed,x,z)<88)return true;
  return height>SEA+8&&height<120&&Math.hypot((double)x,z)>384
   && climate(seed^0x4b41495441494eL,x,z,980)>.63;
 }
 private static Biome kaitainBiome(WorldInfo world,int x,int z,String planet){
  if(!planet.equals("kaitain"))return null;
  long seed=world.getSeed();int top=height(seed,x,z,planet);
  return top>SEA&&kaitainMushrooms(seed,x,z,top)?Biome.MUSHROOM_FIELDS:null;
 }
 private static List<Biome> addKaitainBiome(List<Biome> biomes,String planet){
  if(!planet.equals("kaitain")||biomes.contains(Biome.MUSHROOM_FIELDS))return biomes;
  var result=new ArrayList<>(biomes);result.add(Biome.MUSHROOM_FIELDS);return List.copyOf(result);
 }
 private static void kaitainMushroomSurface(WorldInfo world,int chunkX,int chunkZ,ChunkData data,String planet){
  if(!planet.equals("kaitain"))return;
  long seed=world.getSeed();
  for(int x=0;x<16;x++)for(int z=0;z<16;z++){
   int wx=(chunkX<<4)+x,wz=(chunkZ<<4)+z,top=height(seed,wx,wz,planet);
   if(top>SEA+beachWidth(seed,wx,wz)&&kaitainMushrooms(seed,wx,wz,top)){
    data.setBlock(x,top,z,Material.MYCELIUM);
    for(int y=top-3;y<top;y++)data.setBlock(x,y,z,Material.DIRT);
   }
  }
 }
 public static Biome biome(WorldInfo world,int x,int y,int z,String planet){long seed=world.getSeed();int h=height(seed,x,z,planet);double region=climate(seed^321,x,z,420);
  if(planet.equals("sigma_draconis_iv")){if(y<35&&sulfurPocket(seed,x,y,z)&&sulfurBiome()!=null)return sulfurBiome();if(islandDistance(seed,x,z)<OrdosSulfurRange.MUSHROOM_FIELDS_RADIUS)return Biome.MUSHROOM_FIELDS;if(ordosBadlands(seed,x,z))return region>.2?Biome.ERODED_BADLANDS:Biome.BADLANDS;double cold=climate(seed^974,x,z,1200);if(h<SEA-14)return cold>.3?Biome.DEEP_COLD_OCEAN:Biome.DEEP_FROZEN_OCEAN;if(h<SEA-2)return h>SEA-8&&region>.2?Biome.FROZEN_RIVER:cold>.3?Biome.COLD_OCEAN:Biome.FROZEN_OCEAN;if(h<=SEA+2)return Biome.SNOWY_BEACH;if(h>155)return region>0?Biome.JAGGED_PEAKS:Biome.FROZEN_PEAKS;if(h>119)return region>-.28?Biome.GROVE:Biome.SNOWY_SLOPES;if(cold<-.22)return frozenDesert();double forest=climate(seed^32171,x,z,1800);if(forest>.14)return Biome.OLD_GROWTH_SPRUCE_TAIGA;if(forest>.02)return Biome.OLD_GROWTH_PINE_TAIGA;if(forest>-.18)return Biome.SNOWY_TAIGA;if(region<-.4)return Biome.ICE_SPIKES;if(region>.3)return Biome.SNOWY_TAIGA;return h>105?(region>0?Biome.WINDSWEPT_HILLS:Biome.WINDSWEPT_GRAVELLY_HILLS):Biome.SNOWY_PLAINS;}
  if(planet.equals("giedi_prime")){region=climate(seed^321,x,z,1100);double zone=climate(seed^791,x,z,850);if(y< -16&&zone>.1)return Biome.DEEP_DARK;if(y<25&&zone<-.22)return Biome.DRIPSTONE_CAVES;if(h>140)return Biome.STONY_PEAKS;if(Math.abs(region)<.32&&zone<.25)return Biome.WINDSWEPT_GRAVELLY_HILLS;if(zone<-.4||region<-.55||region>.55)return Biome.WINDSWEPT_GRAVELLY_HILLS;if(zone>.25)return region>.1?Biome.ERODED_BADLANDS:region<-.1?Biome.WOODED_BADLANDS:Biome.BADLANDS;return Biome.PALE_GARDEN;}
  if(planet.equals("caladan")){if(planet.equals("kaitain")&&h>SEA&&atollDistance(seed,x,z)<88)return Biome.MUSHROOM_FIELDS;if(h>=SEA-4&&h<=SEA+1&&riverDistance(seed,x,z)<.018)return Biome.RIVER;if(y<35+layered(seed^431,x,z,140)*14&&h>SEA+4)return Biome.LUSH_CAVES;double wet=climate(seed^873,x,z,520),forest=climate(seed^681,x,z,640);if(h<40)return wet<-.15?Biome.DEEP_OCEAN:Biome.DEEP_LUKEWARM_OCEAN;if(h<SEA-2)return wet<-.15?Biome.LUKEWARM_OCEAN:Biome.WARM_OCEAN;if(h<=SEA+10&&wet>.18)return wet>.34?Biome.MANGROVE_SWAMP:Biome.SWAMP;if(h<=SEA+2)return Biome.STONY_SHORE;if(h>155)return Biome.STONY_PEAKS;if(h>115&&forest>.1)return Biome.WINDSWEPT_FOREST;if(forest<-.38)return Biome.OLD_GROWTH_BIRCH_FOREST;if(wet<.2||forest<-.12&&region<0)return Biome.FOREST;return region<-.4?Biome.CHERRY_GROVE:region>.35?Biome.BAMBOO_JUNGLE:forest>.3?Biome.SPARSE_JUNGLE:Biome.JUNGLE;}
  if(planet.equals("kaitain")&&h>SEA&&atollDistance(seed,x,z)<88)return Biome.MUSHROOM_FIELDS;if(h>=SEA-4&&h<=SEA+1&&riverDistance(seed,x,z)<.018)return Biome.RIVER;if(h<SEA-2)return Biome.OCEAN;if(h<=SEA+beachWidth(seed,x,z))return Biome.BEACH;if(planet.equals("kaitain")&&kaitainMushrooms(seed,x,z,h))return Biome.MUSHROOM_FIELDS;double meadow=climate(seed^912,x,z,620);if(meadow>.61)return h>88?Biome.WINDSWEPT_SAVANNA:h>78?Biome.SAVANNA_PLATEAU:Biome.SAVANNA;if(region>.59)return Biome.DARK_FOREST;if(region<-.66)return Biome.TAIGA;if(region<-.22)return Biome.CHERRY_GROVE;if(meadow<-.22)return Biome.FLOWER_FOREST;if(meadow<-.15)return Biome.BIRCH_FOREST;if(h>87)return Biome.MEADOW;return meadow>.08?Biome.SUNFLOWER_PLAINS:Biome.PLAINS;
 }
 public static List<Biome> biomes(String planet){return switch(planet){case "caladan"->List.of(Biome.SWAMP,Biome.MANGROVE_SWAMP,Biome.SPARSE_JUNGLE,Biome.FOREST,Biome.OLD_GROWTH_BIRCH_FOREST,Biome.STONY_PEAKS,Biome.WINDSWEPT_FOREST,Biome.LUKEWARM_OCEAN,Biome.DEEP_OCEAN,Biome.RIVER,Biome.WARM_OCEAN,Biome.DEEP_LUKEWARM_OCEAN,Biome.STONY_SHORE,Biome.JUNGLE,Biome.BAMBOO_JUNGLE,Biome.CHERRY_GROVE,Biome.LUSH_CAVES);case "kaitain"->List.of(Biome.FLOWER_FOREST,Biome.MEADOW,Biome.SUNFLOWER_PLAINS,Biome.BIRCH_FOREST,Biome.SAVANNA,Biome.SAVANNA_PLATEAU,Biome.WINDSWEPT_SAVANNA,Biome.RIVER,Biome.OCEAN,Biome.BEACH,Biome.PLAINS,Biome.DARK_FOREST,Biome.CHERRY_GROVE,Biome.TAIGA,Biome.MUSHROOM_FIELDS);case "giedi_prime"->List.of(Biome.STONY_PEAKS,Biome.WINDSWEPT_GRAVELLY_HILLS,Biome.DEEP_DARK,Biome.DRIPSTONE_CAVES,Biome.BADLANDS,Biome.ERODED_BADLANDS,Biome.WOODED_BADLANDS,Biome.PALE_GARDEN);default->ordosBiomes();};}
 private static List<Biome> ordosBiomes(){var result=new ArrayList<>(List.of(frozenDesert(),Biome.COLD_OCEAN,Biome.DEEP_COLD_OCEAN,Biome.OLD_GROWTH_PINE_TAIGA,Biome.OLD_GROWTH_SPRUCE_TAIGA,Biome.WINDSWEPT_HILLS,Biome.WINDSWEPT_GRAVELLY_HILLS,Biome.SNOWY_PLAINS,Biome.SNOWY_SLOPES,Biome.FROZEN_RIVER,Biome.MUSHROOM_FIELDS,Biome.ICE_SPIKES,Biome.SNOWY_TAIGA,Biome.SNOWY_BEACH,Biome.FROZEN_PEAKS,Biome.JAGGED_PEAKS,Biome.FROZEN_OCEAN,Biome.DEEP_FROZEN_OCEAN,Biome.GROVE,Biome.BADLANDS,Biome.ERODED_BADLANDS));var sulfur=sulfurBiome();if(sulfur!=null)result.add(sulfur);return List.copyOf(result);}
 public static void generate(WorldInfo world,Random random,int chunkX,int chunkZ,ChunkData data,String planet){
  boolean island=planet.equals("caladan");int min=world.getMinHeight(),max=world.getMaxHeight()-1;int[][] tops=new int[16][16];long seed=world.getSeed();
  for(int x=0;x<16;x++)for(int z=0;z<16;z++){
   int gx=chunkX*16+x,gz=chunkZ*16+z,h=Math.max(min+8,Math.min(max-20,height(seed,gx,gz,planet)));tops[x][z]=h;
   double slope=Math.max(Math.abs(height(seed,gx+2,gz,planet)-height(seed,gx-2,gz,planet)),Math.abs(height(seed,gx,gz+2,planet)-height(seed,gx,gz-2,planet)))/4.0;
   boolean rock=island&&(slope>1.1||h>132&&noise(seed^32,gx,gz,48)>.05);
   boolean snow=planet.equals("sigma_draconis_iv"),ash=planet.equals("giedi_prime");double distance=snow?islandDistance(seed,gx,gz):Double.POSITIVE_INFINITY;
   Biome surfaceBiome=ash||snow?biome(world,gx,h,gz,planet):null;boolean rocky=ash&&(surfaceBiome==Biome.STONY_PEAKS||surfaceBiome==Biome.WINDSWEPT_GRAVELLY_HILLS),basalt=ash&&surfaceBiome==Biome.BASALT_DELTAS,soul=ash&&surfaceBiome==Biome.SOUL_SAND_VALLEY,badlands=(ash||snow)&&(surfaceBiome==Biome.BADLANDS||surfaceBiome==Biome.ERODED_BADLANDS||surfaceBiome==Biome.WOODED_BADLANDS);
   double ashBiome=climate(seed^321,gx,gz,1100),soil=noise(seed^741,gx,gz,64);
   boolean snowForest=snow&&Set.of(Biome.SNOWY_TAIGA,Biome.OLD_GROWTH_PINE_TAIGA,Biome.OLD_GROWTH_SPRUCE_TAIGA,Biome.GROVE).contains(biome(world,gx,h,gz,planet));
   boolean mangrove=island&&h>=SEA-2&&h<=SEA+10&&climate(seed^873,gx,gz,520)>.34;
   Material surface=rocky?(soil>.35?Material.GRAVEL:soil<-.45?Material.COARSE_DIRT:Material.STONE):basalt?Material.BASALT:soul?(soil>0?Material.SOUL_SAND:Material.SOUL_SOIL):badlands?(surfaceBiome==Biome.WOODED_BADLANDS?Material.COARSE_DIRT:Material.RED_SAND):mangrove?Material.MUD:snow?(distance<30?Material.BASALT:distance<112?Material.MYCELIUM:snowForest?Material.GRASS_BLOCK:Material.SNOW_BLOCK):ash?(h<=SEA+2||slope>1?soil>0?Material.STONE:Material.DEEPSLATE:soil<-.2?Material.COARSE_DIRT:Material.DIRT):h<SEA-2?Material.SAND:planet.equals("kaitain")&&kaitainMushrooms(seed,gx,gz,h)?Material.MYCELIUM:planet.equals("kaitain")&&h<=SEA+beachWidth(seed,gx,gz)?Material.SAND:h<=SEA+2||rock?Material.STONE:Material.GRASS_BLOCK;
   if(rocky&&soil>.08)surface=soil>.4?Material.BASALT:Material.TUFF;
   double rim=distance<72?contour(seed,gx,gz,distance):distance;
   if(rim<59){
    if(rim<41)surface=soil>.35?Material.TUFF:soil<-.32?Material.SMOOTH_BASALT:Material.BASALT;
    if(sulfurVein(seed,gx,gz,rim) && Minerals.SULFUR!=null)surface=Minerals.SULFUR;
   }
   data.setBlock(x,min,z,Material.BEDROCK);
   for(int y=min+1;y<h-3;y++)data.setBlock(x,y,z,badlands&&y>h-28?(Math.floorMod(y,12)<4?Material.BROWN_TERRACOTTA:Math.floorMod(y,12)<8?Material.GRAY_TERRACOTTA:Material.RED_TERRACOTTA):y<0?Material.DEEPSLATE:Material.STONE);
   for(int y=h-3;y<h;y++)data.setBlock(x,y,z,surface==Material.GRASS_BLOCK||surface==Material.COARSE_DIRT||planet.equals("kaitain")&&surface==Material.MYCELIUM?Material.DIRT:surface==Material.CRIMSON_NYLIUM||surface==Material.WARPED_NYLIUM?Material.NETHERRACK:surface);
   data.setBlock(x,h,z,surface);if(snowForest&&h>SEA+2)data.setBlock(x,h+1,z,Material.SNOW);if(!ash)for(int y=h+1;y<=SEA;y++)data.setBlock(x,y,z,ash?Material.LAVA:Material.WATER);
   if(snow&&h<SEA&&distance>=145)data.setBlock(x,SEA,z,Material.ICE);
   if(rim<=6)data.setBlock(x,h,z,Material.LAVA);
   if(distance>58&&distance<69&&noise(seed^849,gx,gz,6)>.62){data.setBlock(x,h-2,z,Material.MAGMA_BLOCK);data.setBlock(x,h-1,z,Material.WATER);data.setBlock(x,h,z,Material.BUBBLE_COLUMN);}
  }
  Material[] flowers={Material.POPPY,Material.DANDELION,Material.CORNFLOWER,Material.AZURE_BLUET,Material.OXEYE_DAISY};
  for(int x=0;x<16;x++)for(int z=0;z<16;z++){
   int h=tops[x][z],gx=chunkX*16+x,gz=chunkZ*16+z;boolean ash=planet.equals("giedi_prime");if(h<=SEA+2||planet.equals("sigma_draconis_iv")||(!ash&&data.getType(x,h,z)!=Material.GRASS_BLOCK)||Math.hypot((double)gx,gz)<16)continue;
   if(planet.equals("kaitain")&&random.nextDouble()<.17)data.setBlock(x,h+1,z,flowers[random.nextInt(flowers.length)]);
   if(x<3||x>12||z<3||z>12||random.nextDouble()>(island?.055:ash?.012:.022))continue;
   int roll=random.nextInt(100);Biome treeBiome=ash?biome(world,gx,h,gz,planet):null;if(ash&&!Set.of(Biome.PALE_GARDEN,Biome.CRIMSON_FOREST,Biome.WARPED_FOREST,Biome.WOODED_BADLANDS).contains(treeBiome))continue;Material log=ash?(treeBiome==Biome.CRIMSON_FOREST?Material.CRIMSON_STEM:treeBiome==Biome.WARPED_FOREST?Material.WARPED_STEM:Material.PALE_OAK_LOG):island?(roll<20?Material.JUNGLE_LOG:roll<45?Material.SPRUCE_LOG:roll<68?Material.OAK_LOG:roll<90?Material.BIRCH_LOG:Material.CHERRY_LOG):roll<25?Material.OAK_LOG:roll<54?Material.BIRCH_LOG:roll<61?Material.DARK_OAK_LOG:roll<68?Material.SPRUCE_LOG:roll<95?Material.CHERRY_LOG:Material.ACACIA_LOG;
   Material leaf=switch(log){case PALE_OAK_LOG->Material.PALE_OAK_LEAVES;case CRIMSON_STEM->Material.NETHER_WART_BLOCK;case WARPED_STEM->Material.WARPED_WART_BLOCK;case CHERRY_LOG->Material.CHERRY_LEAVES;case ACACIA_LOG->Material.ACACIA_LEAVES;case JUNGLE_LOG->Material.JUNGLE_LEAVES;case SPRUCE_LOG->Material.SPRUCE_LEAVES;case BIRCH_LOG->Material.BIRCH_LEAVES;case DARK_OAK_LOG->Material.DARK_OAK_LEAVES;default->Material.OAK_LEAVES;};
   int tall=(island?7:5)+random.nextInt(island?6:4);if(h+tall+3>=max||!data.getType(x,h+2,z).isAir())continue;
   for(int dy=1;dy<=tall;dy++)data.setBlock(x,h+dy,z,log);
   if (treeBiome == Biome.PALE_GARDEN && log == Material.PALE_OAK_LOG
       && mix(seed ^ gx * 0x9e3779b97f4a7c15L ^ gz * 0xc2b2ae3d27d4eb4fL) % 4 == 0) {
    var heart = (org.bukkit.block.data.type.CreakingHeart) Material.CREAKING_HEART.createBlockData();
    heart.setAxis(Axis.Y);
    heart.setNatural(true);
    data.setBlock(x,h+2,z,heart);
   }
   for(int dy=log==Material.SPRUCE_LOG?2:tall-2;dy<=tall+1;dy++){
    int radius=log==Material.SPRUCE_LOG?Math.min(3,1+(tall-dy)/2):(dy>=tall?2:3);radius=Math.max(0,radius);
    for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++)if(Math.abs(dx)+Math.abs(dz)<=radius*2-1||radius==0){int lx=x+dx,lz=z+dz,ly=h+dy;if(lx<0||lx>=16||lz<0||lz>=16||!data.getType(lx,ly,lz).isAir())continue;var foliage=Bukkit.createBlockData(leaf);if(foliage instanceof Leaves leaves){leaves.setPersistent(false);leaves.setDistance(Math.max(1,Math.min(7,Math.abs(dx)+Math.abs(dz)+Math.max(0,dy-tall))));}data.setBlock(lx,ly,lz,foliage);}
   }
  }
 }
}
