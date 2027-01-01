package com.example.duneterrain;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PlanetProfilesTest {
 @Test void kaitainCoastalSurfaceIsSandRatherThanStone(){
  var world=org.mockito.Mockito.mock(org.bukkit.generator.WorldInfo.class);org.mockito.Mockito.when(world.getSeed()).thenReturn(884711L);org.mockito.Mockito.when(world.getMinHeight()).thenReturn(-64);org.mockito.Mockito.when(world.getMaxHeight()).thenReturn(320);
  int gx=0,gz=0,h=0;boolean found=false;outer:for(int x=-4000;x<4000;x+=17)for(int z=-4000;z<4000;z+=19){int at=TemperateLandscape.height(884711,x,z,"kaitain");if(at>=64&&at<=66){gx=x;gz=z;h=at;found=true;break outer;}}assertTrue(found);
  var data=org.mockito.Mockito.mock(org.bukkit.generator.ChunkGenerator.ChunkData.class);org.mockito.Mockito.when(data.getType(org.mockito.ArgumentMatchers.anyInt(),org.mockito.ArgumentMatchers.anyInt(),org.mockito.ArgumentMatchers.anyInt())).thenReturn(org.bukkit.Material.AIR);
  var random=org.mockito.Mockito.mock(java.util.Random.class);org.mockito.Mockito.when(random.nextDouble()).thenReturn(1.0);
  TemperateLandscape.generate(world,random,Math.floorDiv(gx,16),Math.floorDiv(gz,16),data,"kaitain");
  org.mockito.Mockito.verify(data).setBlock(Math.floorMod(gx,16),h,Math.floorMod(gz,16),org.bukkit.Material.SAND);
 }
 @Test void cropsFollowTheirNativePlanetsAndArrakisCannotFarm(){
  for(String world:new String[]{"arrakis","caladan","kaitain","giedi_prime","sigma_draconis_iv"}){
   assertEquals(world.equals("caladan"),NativePlants.allowed(world,"MELON_STEM"));
   assertEquals(java.util.Set.of("caladan","kaitain").contains(world),NativePlants.allowed(world,"PUMPKIN_STEM"));
  }
  assertTrue(NativePlants.allowed("arrakis","WHEAT"));
  assertFalse(NativePlants.allowed("arrakis","ACACIA_SAPLING"));
  for(String crop:new String[]{"COCOA","POTATOES","SUGAR_CANE","NETHER_WART","CAVE_VINES"})assertFalse(NativePlants.allowed("arrakis",crop));
  assertTrue(NativePlants.allowed("arrakis","OAK_SAPLING"));assertFalse(NativePlants.allowed("arrakis","AZALEA"));assertTrue(NativePlants.allowed("caladan","MANGROVE_PROPAGULE"));
 }
 @Test void giediAllowsNaturalZombiesAndKeepsSpidersSpawnerOnly(){
  assertTrue(PlanetMobs.allowedSpawn("giedi_prime","ZOMBIE",false,"NATURAL"));
  for(String mob:new String[]{"SPIDER","CAVE_SPIDER"}){assertTrue(PlanetMobs.allowedSpawn("giedi_prime",mob,false,"SPAWNER"));assertFalse(PlanetMobs.allowedSpawn("giedi_prime",mob,false,"NATURAL"));assertFalse(PlanetMobs.allowedSpawn("kaitain",mob,false,"SPAWNER"));}
  assertTrue(PlanetMobs.allowedSpawn("giedi_prime","WARDEN",false,"NATURAL"));assertFalse(PlanetMobs.allowedSpawn("kaitain","WARDEN",false,"NATURAL"));
 }
 @Test void giediPotatoesAreTheOnlyNewCrop(){
  assertTrue(NativePlants.allowed("giedi_prime","POTATOES"));
  for(String crop:new String[]{"CARROTS","WHEAT","BEETROOTS","COCOA","SUGAR_CANE"})assertFalse(NativePlants.allowed("giedi_prime",crop));
  assertTrue(NativePlants.allowed("giedi_prime_nether","NETHER_WART"));
 }
 @Test void kaitainAllowsLivestockButRejectsNativeHostilesRegardlessOfSpawnRoute(){
  for(String reason:new String[]{"NATURAL","CHUNK_GEN","PATROL","RAID","SPAWNER","TRIAL_SPAWNER","WARDEN"}){
   for(String mob:new String[]{"PILLAGER","RAVAGER","ZOMBIE","SKELETON","CREEPER","WARDEN","BREEZE","PHANTOM"})
    assertFalse(PlanetMobs.allowedSpawn("kaitain",mob,false,reason),mob+" via "+reason);
  }
  for(String animal:new String[]{"COW","MOOSHROOM","SHEEP","CHICKEN","PIG"})
   assertTrue(PlanetMobs.allowedSpawn("kaitain",animal,false,"NATURAL"),animal);
 }
 @Test void ordosCropsFreezeOnlyWhenTheirColumnIsExposed(){
  assertTrue(NativePlants.frozenCrop("sigma_draconis_iv","WHEAT",65,64));
  assertFalse(NativePlants.frozenCrop("sigma_draconis_iv","WHEAT",65,70));
  assertFalse(NativePlants.frozenCrop("sigma_draconis_iv","WHEAT",65,150));
  assertFalse(NativePlants.frozenCrop("caladan","WHEAT",65,64));
  assertFalse(NativePlants.frozenCrop("sigma_draconis_iv","SPRUCE_SAPLING",65,64));
 }
 @Test void eachWorldHasMultipleSubstantialLandmassesInTheCheckedSeed(){for(String planet:new String[]{"caladan","giedi_prime","kaitain","sigma_draconis_iv"}){int n=257,land=0;boolean[][] grid=new boolean[n][n];for(int x=0;x<n;x++)for(int z=0;z<n;z++){grid[x][z]=TemperateLandscape.height(884711,(x-128)*64,(z-128)*64,planet)>TemperateLandscape.SEA+2;if(grid[x][z])land++;}var sizes=new java.util.ArrayList<Integer>();for(int x=0;x<n;x++)for(int z=0;z<n;z++)if(grid[x][z]){var todo=new java.util.ArrayDeque<int[]>();todo.add(new int[]{x,z});grid[x][z]=false;int size=0;while(!todo.isEmpty()){var p=todo.remove();size++;for(var d:new int[][]{{1,0},{-1,0},{0,1},{0,-1}}){int a=p[0]+d[0],b=p[1]+d[1];if(a>=0&&a<n&&b>=0&&b<n&&grid[a][b]){grid[a][b]=false;todo.add(new int[]{a,b});}}}if(size>=12)sizes.add(size);}System.out.println("ISLAND_CHECK "+planet+" substantial="+sizes.size()+" landPercent="+(100*land/(n*n)));assertTrue(sizes.size()>1,planet+" should contain more than one substantial landmass in the checked 16km square");}}
 @Test void deepOceanMonumentCandidatesHaveEnoughUnbrokenOcean(){int found=0;for(int rx=-16;rx<=16;rx++)for(int rz=-16;rz<=16;rz++){var random=new java.util.Random(884711L+rx*341873128712L+rz*132897987541L+10387313L);int x=(rx*32+(random.nextInt(27)+random.nextInt(27))/2)*16+9,z=(rz*32+(random.nextInt(27)+random.nextInt(27))/2)*16+9;boolean deep=true;for(int dx=-32;dx<=32;dx+=8)for(int dz=-32;dz<=32;dz+=8)if(TemperateLandscape.height(884711,x+dx,z+dz,"caladan")>=40)deep=false;if(deep&&found++<3)System.out.println("MONUMENT_CANDIDATE "+x+" "+z);}assertTrue(found>0);}
 @Test void caladanHasLargerOceansAndHigherHillsThanKaitain(){for(long seed:new long[]{1,92817,123456789}){int islandOcean=0,plainOcean=0,islandMax=0,plainMax=0;for(int x=-8192;x<=8192;x+=96)for(int z=-8192;z<=8192;z+=96){int a=TemperateLandscape.height(seed,x,z,"caladan"),b=TemperateLandscape.height(seed,x,z,"kaitain");if(a<64)islandOcean++;if(b<64)plainOcean++;islandMax=Math.max(islandMax,a);plainMax=Math.max(plainMax,b);}assertTrue(islandOcean>plainOcean*1.5);assertTrue(islandMax>plainMax+20);assertTrue(TemperateLandscape.height(seed,0,0,"caladan")>65);assertTrue(TemperateLandscape.height(seed,0,0,"kaitain")>65);}}
 @Test void seededTerrainIsContinuousAcrossChunkAndNegativeCoordinateBoundaries(){for(String planet:new String[]{"caladan","kaitain","giedi_prime","sigma_draconis_iv"})for(int x=-1024;x<1024;x++){int a=TemperateLandscape.height(123,x,731,planet),b=TemperateLandscape.height(123,x+1,731,planet);assertTrue(Math.abs(a-b)<=7,planet+" at "+x);assertEquals(a,TemperateLandscape.height(123,x,731,planet));}}
 @Test void mooshroomsAreTheExplicitRareIslandExceptionAndNoFutureCubeIsMinted(){assertTrue(PlanetMobs.allowed("sigma_draconis_iv","STRAY",false));assertFalse(PlanetMobs.allowed("sigma_draconis_iv","COW",true));assertFalse(PlanetMobs.allowed("sigma_draconis_iv","MUSHROOM_COW",false));assertTrue(PlanetMobs.allowed("sigma_draconis_iv","MUSHROOM_COW",true));assertTrue(PlanetMobs.allowed("sigma_draconis_iv","SULFUR_CUBE",true));assertFalse(PlanetMobs.allowed("caladan","CREEPER",false));assertTrue(PlanetMobs.allowed("caladan","ZOMBIE",false));assertFalse(PlanetMobs.allowed("kaitain","ZOMBIE",false));assertTrue(PlanetMobs.allowed("kaitain","VILLAGER",false));assertTrue(PlanetMobs.allowed("giedi_prime","COW",false));assertTrue(PlanetMobs.allowed("giedi_prime","BLAZE",false));}
 @Test void nativePlantsCannotBeImportedFromOtherPlanets(){assertTrue(NativePlants.allowed("caladan","BAMBOO"));assertFalse(NativePlants.allowed("arrakis","BAMBOO"));assertTrue(NativePlants.allowed("kaitain","ACACIA_SAPLING"));assertFalse(NativePlants.allowed("caladan","ACACIA_SAPLING"));assertFalse(NativePlants.allowed("giedi_prime","WARPED_FUNGUS"));assertTrue(NativePlants.allowed("giedi_prime_nether","WARPED_FUNGUS"));assertTrue(NativePlants.allowed("giedi_prime","PALE_OAK_SAPLING"));assertFalse(NativePlants.allowed("kaitain","WARPED_FUNGUS"));assertFalse(NativePlants.allowed("sigma_draconis_iv","OAK_SAPLING"));assertTrue(NativePlants.allowed("kaitain","STONE"));}
}
