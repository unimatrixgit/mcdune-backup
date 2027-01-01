package com.example.duneterrain;
import org.bukkit.Material;
import org.bukkit.generator.*;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
class OceanAquifersTest {
 private WorldInfo world(){var w=mock(WorldInfo.class);when(w.getName()).thenReturn("caladan");when(w.getSeed()).thenReturn(884711L);when(w.getMinHeight()).thenReturn(-64);return w;}
 @Test void cavesBelowOceanColumnsBecomeWaterAfterNativeCarving(){for(String planet:new String[]{"caladan","kaitain"}){var w=world();var data=mock(ChunkGenerator.ChunkData.class);when(data.getMinHeight()).thenReturn(-64);when(data.getMaxHeight()).thenReturn(320);int cx=0,cz=0;search:for(int x=-32;x<=32;x++)for(int z=-32;z<=32;z++)if(TemperateLandscape.height(884711,x*16+1,z*16+1,planet)<60){cx=x;cz=z;break search;}when(data.getType(anyInt(),anyInt(),anyInt())).thenReturn(Material.STONE);when(data.getType(1,20,1)).thenReturn(Material.CAVE_AIR);OceanAquifers.flood(w,cx,cz,data,planet);verify(data).setBlock(1,20,1,Material.WATER);}}
 @Test void dryLandCavesAndOtherWorldsAreNotFlooded(){var data=mock(ChunkGenerator.ChunkData.class);var w=world();OceanAquifers.flood(w,0,0,data,"caladan");verifyNoInteractions(data);OceanAquifers.flood(w,100,100,data,"sigma_draconis_iv");verifyNoInteractions(data);}
}
