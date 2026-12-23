package com.example.duneterrain;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.persistence.*;
import org.bukkit.event.block.*;
import org.bukkit.entity.Player;
import java.util.*;

class ArrakisFeaturesTest {
    @Test void densePatchesAreExactlyThirtyByThirtyIncludingNegativeCoordinates() {
        for(long seed:new long[]{-90,0,123456})for(int cx=-3;cx<=3;cx++)for(int cz=-3;cz<=3;cz++) {
            int[] a=DenseSpice.anchor(seed,cx*512,cz*512,512);
            int count=0;
            for(int x=a[0]-1;x<=a[0]+30;x++)for(int z=a[1]-1;z<=a[1]+30;z++)
                if(DenseSpice.contains(seed,x,z,512))count++;
            assertEquals(900,count);
            assertFalse(DenseSpice.contains(seed,a[0]-1,a[1],512));
            assertFalse(DenseSpice.contains(seed,a[0]+30,a[1],512));
        }
    }
    @Test void depositIdentitySurvivesListenerRestartAndCreativeMiningConsumesIt() {
        DuneTerrain plugin=mock(DuneTerrain.class);Chunk chunk=mock(Chunk.class);Block block=mock(Block.class);
        PersistentDataContainer pdc=mock(PersistentDataContainer.class);
        when(chunk.getPersistentDataContainer()).thenReturn(pdc);when(block.getChunk()).thenReturn(chunk);
        when(block.getX()).thenReturn(-17);when(block.getY()).thenReturn(80);when(block.getZ()).thenReturn(35);
        when(block.getType()).thenReturn(Material.ORANGE_TERRACOTTA);
        int[][] saved={new int[]{DenseSpice.encode(block)}};
        when(pdc.getOrDefault(any(),eq(PersistentDataType.INTEGER_ARRAY),any())).thenAnswer(i->saved[0]);
        doAnswer(i->{saved[0]=i.getArgument(2);return null;}).when(pdc).set(any(),eq(PersistentDataType.INTEGER_ARRAY),any());
        Player player=mock(Player.class);when(player.getGameMode()).thenReturn(GameMode.CREATIVE);
        BlockBreakEvent event=new BlockBreakEvent(block,player);
        new DenseSpice(plugin).harvest(event);assertFalse(event.isDropItems());
        new DenseSpice(plugin).reward(event);assertEquals(0,saved[0].length);
        BlockBreakEvent repeated=new BlockBreakEvent(block,player);new DenseSpice(plugin).harvest(repeated);
        assertTrue(repeated.isDropItems(),"ordinary replacement blocks have no spice identity");
        verify(block,never()).getWorld();
    }
    @Test void villageUsesVanillaHomesAndDesertResidents() {
        DuneTerrain plugin=mock(DuneTerrain.class);
        var config=new org.bukkit.configuration.file.YamlConfiguration();when(plugin.getConfig()).thenReturn(config);
        config.set("harkonnen-fortress.enabled",false);
        config.set("desert-villages.spacing",768);
        var world=mock(org.bukkit.generator.WorldInfo.class);when(world.getName()).thenReturn("arrakis");when(world.getMaxHeight()).thenReturn(320);
        var region=mock(org.bukkit.generator.LimitedRegion.class);
        when(region.isInRegion(anyInt(),anyInt(),anyInt())).thenReturn(true);
        when(region.getHighestBlockYAt(anyInt(),anyInt())).thenReturn(70);
        when(region.getType(anyInt(),anyInt(),anyInt())).thenReturn(Material.SAND);
        int x=DesertVillages.center(0,0,7500,true),z=DesertVillages.center(0,0,7500,false);
        assertEquals(7500,DesertVillages.MIN_SPACING);
        assertEquals(x+7500,DesertVillages.center(0,7500,7500,true));
        List<Material> palette=new ArrayList<>();
        doAnswer(call->{palette.add(call.getArgument(3));return null;}).when(region).setType(anyInt(),anyInt(),anyInt(),any(Material.class));
        try(var api=mockStatic(Bukkit.class)) {
            var manager=mock(org.bukkit.structure.StructureManager.class);
            api.when(Bukkit::getStructureManager).thenReturn(manager);
            var house=mock(org.bukkit.structure.Structure.class);
            var template=mock(org.bukkit.structure.Palette.class);
            var block=mock(org.bukkit.block.BlockState.class);
            when(block.getType()).thenReturn(Material.SANDSTONE);
            when(block.getBlockData()).thenReturn(mock(org.bukkit.block.data.BlockData.class));
            when(template.getBlocks()).thenReturn(List.of(block));
            when(house.getPalettes()).thenReturn(List.of(template));
            when(manager.loadStructure(any(NamespacedKey.class))).thenReturn(house);
            new DesertVillages(plugin).populate(world,new Random(0),Math.floorDiv(x,16),Math.floorDiv(z,16),region);
            for(int id:new int[]{3,4,5,8}) verify(manager).loadStructure(NamespacedKey.minecraft("village/desert/houses/desert_small_house_"+id));
        }
        verify(region,times(4)).setBlockData(anyInt(),anyInt(),anyInt(),any(org.bukkit.block.data.BlockData.class));

        assertFalse(palette.contains(Material.HAY_BLOCK));assertFalse(palette.contains(Material.FARMLAND));assertFalse(palette.contains(Material.WHEAT));
        verify(region,times(4)).spawn(any(Location.class),eq(org.bukkit.entity.Villager.class),
            eq(org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.CUSTOM),any());
    }
}
