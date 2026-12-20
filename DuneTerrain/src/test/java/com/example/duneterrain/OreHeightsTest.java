package com.example.duneterrain;

import static org.junit.jupiter.api.Assertions.*;

import java.util.stream.IntStream;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class OreHeightsTest {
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
        assertTrue(mean(Material.GILDED_BLACKSTONE, -63, 70) < -30);
        assertEquals(Integer.MIN_VALUE, OreHeights.choose(Material.GILDED_BLACKSTONE, 17, 100, .5));
        assertEquals(Material.GILDED_BLACKSTONE, OreHeights.variant(Material.GILDED_BLACKSTONE, Material.DEEPSLATE));
        assertEquals(Material.GILDED_BLACKSTONE, OreHeights.variant(Material.GILDED_BLACKSTONE, Material.STONE));
        assertTrue(OreHeights.tin(Material.GILDED_BLACKSTONE));
        assertFalse(OreHeights.tin(Material.DIAMOND_ORE));
    }

    private static double mean(Material ore, int minY, int maxY) {
        return IntStream.range(0, 1000).map(i -> OreHeights.choose(ore, minY, maxY, (i + .5) / 1000))
            .average().orElseThrow();
    }
}
