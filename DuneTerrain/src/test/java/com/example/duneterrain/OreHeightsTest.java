package com.example.duneterrain;

import static org.junit.jupiter.api.Assertions.*;

import java.util.stream.IntStream;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class OreHeightsTest {
    @Test void arrakisStoneBands() {
        var config = new org.bukkit.configuration.MemoryConfiguration();
        var ores = config.createSection("planets.arrakis.ores");
        var chunk = org.mockito.Mockito.mock(org.bukkit.generator.ChunkGenerator.ChunkData.class);
        org.mockito.Mockito.when(chunk.getType(org.mockito.ArgumentMatchers.anyInt(),
            org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt()))
            .thenReturn(Material.STONE);
        OreHeights.place(ores,chunk,new java.util.Random(1),"planets.arrakis.","arrakis",-64,320);
        for (Material m : new Material[]{Material.TUFF, Material.GRANITE, Material.DIORITE, Material.ANDESITE})
            org.mockito.Mockito.verify(chunk,org.mockito.Mockito.atLeastOnce()).setBlock(
                org.mockito.ArgumentMatchers.anyInt(),org.mockito.ArgumentMatchers.intThat(y -> (y < 0) == (m == Material.TUFF)),
                org.mockito.ArgumentMatchers.anyInt(),org.mockito.ArgumentMatchers.eq(m));
    }
    @Test void spiceTracksDiamondAndIronKeepsVanillaPeaks() {
        for(int i=0;i<1000;i++){
            double roll=(i+.5)/1000;
            assertEquals(OreHeights.choose(Material.DIAMOND_ORE,-63,100,roll),DeepSpice.height(-64,roll));
        }
        assertTrue(mean(Material.IRON_ORE,-63,70)<16);
    }
    @Test void caladanDeepOresUseStoneAndCanBeDisabled() {
        var config = new org.bukkit.configuration.MemoryConfiguration();
        var ores = config.createSection("planets.caladan.ores");
        var chunk = org.mockito.Mockito.mock(org.bukkit.generator.ChunkGenerator.ChunkData.class);
        org.mockito.Mockito.when(chunk.getType(org.mockito.ArgumentMatchers.anyInt(),
            org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt())).thenReturn(Material.STONE);
        OreHeights.place(ores, chunk, new java.util.Random(1), "planets.caladan.", "caladan", -64, 320);
        org.mockito.Mockito.verify(chunk, org.mockito.Mockito.times(10)).setBlock(
            org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.intThat(y -> y > -48 && y < 0),
            org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.eq(Material.DEEPSLATE_GOLD_ORE));
        org.mockito.Mockito.verify(chunk, org.mockito.Mockito.atLeastOnce()).setBlock(
            org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.intThat(y -> y >= -58 && y <= -48),
            org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.eq(Material.DEEPSLATE_GOLD_ORE));
        org.mockito.Mockito.verify(chunk, org.mockito.Mockito.times(60)).setBlock(
            org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt(),
            org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.eq(Material.REDSTONE_ORE));
        org.mockito.Mockito.verify(chunk, org.mockito.Mockito.atLeastOnce()).setBlock(
            org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.intThat(y -> y >= -58 && y <= -48),
            org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.eq(Material.DEEPSLATE_IRON_ORE));
        org.mockito.Mockito.verify(chunk, org.mockito.Mockito.never()).setBlock(
            org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.intThat(y -> y < -58 || y > -48),
            org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.eq(Material.DEEPSLATE_IRON_ORE));
        org.mockito.Mockito.clearInvocations(chunk);
        OreHeights.place(ores, chunk, new java.util.Random(1), "planets.kaitain.", "kaitain", -64, 320);
        ores.set("DEEPSLATE_GOLD_ORE", 0);
        ores.set("DEEPSLATE_IRON_ORE", 0);
        ores.set("REDSTONE_ORE", 0);
        OreHeights.place(ores, chunk, new java.util.Random(1), "planets.caladan.", "caladan", -64, 320);
        org.mockito.Mockito.verifyNoInteractions(chunk);
    }
    @Test void vanillaDepthTrendsSurviveClippingToPlanetBedrockAndSurface() {
        assertTrue(mean(Material.DIAMOND_ORE, -63, 70) < -30);
        assertTrue(mean(Material.REDSTONE_ORE, -63, 70) < -32);
        assertTrue(mean(Material.GOLD_ORE, -63, 70) < -12);
        assertTrue(mean(Material.COAL_ORE, -63, 70) > 40);
        assertTrue(mean(Material.EMERALD_ORE, -63, 70) > 35);
        assertTrue(mean(Material.COPPER_ORE, -63, 100) > 35);
        assertTrue(mean(Material.IRON_ORE, -63, 70) > -10);
        assertTrue(Math.abs(mean(Material.LAPIS_ORE, -63, 70)) < 3);
        assertEquals(Integer.MIN_VALUE, OreHeights.choose(Material.COAL_ORE, -63, -1, .5));
        assertEquals(Integer.MIN_VALUE, OreHeights.choose(Material.DIAMOND_ORE, 17, 100, .5));
        assertEquals(42, OreHeights.choose(Material.COPPER_ORE, 42, 42, .5));
    }

    @Test void highPeaksKeepVanillaUpperIronAndCoalBands() {
        assertTrue(OreHeights.choose(Material.IRON_ORE, -63, 250, .85) > 170);
        assertTrue(OreHeights.choose(Material.COAL_ORE, -63, 250, .85) > 175);
    }

    @Test void deepslateHostChangesTheBlockVariantOnly() {
        assertEquals(Material.DIAMOND_ORE, OreHeights.variant(Material.DIAMOND_ORE, Material.STONE));
        assertEquals(Material.DEEPSLATE_DIAMOND_ORE, OreHeights.variant(Material.DIAMOND_ORE, Material.DEEPSLATE));
        assertEquals(Material.DEEPSLATE_LAPIS_ORE, OreHeights.variant(Material.LAPIS_ORE, Material.TUFF));
        assertEquals(Material.ANCIENT_DEBRIS, OreHeights.variant(Material.ANCIENT_DEBRIS, Material.DEEPSLATE));
    }

    @Test void tinFollowsTheDiamondCurveInDeepslateOnly() {
        assertTrue(mean(Material.INFESTED_DEEPSLATE, -63, 70) < -30);
        assertEquals(Integer.MIN_VALUE, OreHeights.choose(Material.INFESTED_DEEPSLATE, 17, 100, .5));
        assertEquals(Material.INFESTED_DEEPSLATE, OreHeights.variant(Material.INFESTED_DEEPSLATE, Material.DEEPSLATE));
        assertEquals(Material.INFESTED_DEEPSLATE, OreHeights.variant(Material.INFESTED_DEEPSLATE, Material.STONE));
        assertTrue(OreHeights.tin(Material.INFESTED_DEEPSLATE));
        assertFalse(OreHeights.tin(Material.GILDED_BLACKSTONE));
    }

    private static double mean(Material ore, int minY, int maxY) {
        return IntStream.range(0, 1000).map(i -> OreHeights.choose(ore, minY, maxY, (i + .5) / 1000))
            .average().orElseThrow();
    }
}
