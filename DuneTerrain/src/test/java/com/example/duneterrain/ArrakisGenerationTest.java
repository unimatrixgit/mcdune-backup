package com.example.duneterrain;
import java.util.*;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class ArrakisGenerationTest {
 @Test void regularDunesKeepFourSandLayersAndSpiceDepositsStillGenerate()throws Exception{
  var config=new YamlConfiguration();
  config.set("planets.arrakis.terrain.base-height",8);config.set("planets.arrakis.terrain.height-variation",0);
  config.set("planets.arrakis.surface","SAND");config.set("planets.arrakis.filler","RED_SAND"); // Actual retained config must migrate without silently retaining red sand.
  for(String flag:List.of("planets.arrakis.oasis-trees.enabled","planets.arrakis.darkstone-islands.enabled","planets.arrakis.highlands.enabled","spice-deposits.patches.enabled","dense-spice.enabled"))config.set(flag,false);
  config.set("spice-deposits.per-chunk",0);
  var plugin=mock(DuneTerrain.class);when(plugin.getConfig()).thenReturn(config);
  var type=Class.forName(DuneTerrain.class.getName()+"$PlanetChunkGenerator");var constructor=type.getDeclaredConstructor(DuneTerrain.class,String.class);constructor.setAccessible(true);
  var generator=(ChunkGenerator)constructor.newInstance(plugin,"arrakis");
  var world=mock(WorldInfo.class);when(world.getName()).thenReturn("arrakis");when(world.getMinHeight()).thenReturn(0);when(world.getMaxHeight()).thenReturn(32);when(world.getSeed()).thenReturn(42L);
  var blocks=new HashMap<List<Integer>,Material>();var data=mock(ChunkGenerator.ChunkData.class);
  doAnswer(c->{blocks.put(List.of(c.getArgument(0),c.getArgument(1),c.getArgument(2)),c.getArgument(3));return null;}).when(data).setBlock(anyInt(),anyInt(),anyInt(),any(Material.class));
  when(data.getType(anyInt(),anyInt(),anyInt())).thenAnswer(c->blocks.getOrDefault(List.of(c.getArgument(0),c.getArgument(1),c.getArgument(2)),Material.AIR));
  var random=mock(Random.class);when(random.nextInt(anyInt())).thenReturn(0);
  generator.generateNoise(world,random,0,0,data);
  for(int x=0;x<16;x++)for(int z=0;z<16;z++)for(int depth=0;depth<4;depth++)assertEquals(Material.SAND,data.getType(x,8-depth,z));
  for(int depth=4;depth<7;depth++)assertEquals(Material.SANDSTONE,data.getType(15,8-depth,15));
  assertEquals(Material.STONE,data.getType(15,1,15));assertEquals(Material.BEDROCK,data.getType(15,0,15));
  assertFalse(blocks.containsValue(Material.RED_SAND));assertEquals(Material.DRIED_KELP_BLOCK,data.getType(3,3,3));
 }
 @Test void newBloomAnchorsAreDeterministicWithinTheirChunkAndSeedBound(){
  for(int cx:new int[]{-100,-1,0,1,100})for(int cz:new int[]{-100,-1,0,1,100}){
   var anchor=ArrakisBlooms.anchor(42,cx,cz,1);assertEquals(cx,Math.floorDiv(anchor.x(),16));assertEquals(cz,Math.floorDiv(anchor.z(),16));
   assertEquals(anchor,ArrakisBlooms.anchor(42,cx,cz,1));assertTrue(ArrakisBlooms.matches(42,anchor.x(),anchor.z(),1));
  }
  assertThrows(IllegalArgumentException.class,()->ArrakisBlooms.anchor(0,0,0,0));
 }
 @Test void attemptDensityMatchesDesertWellRarityWithoutClaimingTerrainSuccess(){
  int candidates=0;for(int x=0;x<1000;x++)for(int z=0;z<1000;z++)if(ArrakisBlooms.anchor(42,x,z,1000)!=null)candidates++;
  assertTrue(candidates>=850&&candidates<=1150,"candidate attempts: "+candidates);
 }
 @Test void historicalCellAnchorProofStillRecognizesPreviouslyGeneratedBlooms(){
  int spacing=2000;long salt=0x5350494345424c4fL;
  int x=(int)(8+Math.floorMod(ArrakisBlooms.mix(salt),spacing-16));int z=(int)(8+Math.floorMod(ArrakisBlooms.mix(~salt),spacing-16));
  assertTrue(DuneTerrain.generatedSpiceBlow(x,z,spacing));assertFalse(DuneTerrain.generatedSpiceBlow(x+1,z,spacing));
 }
}
