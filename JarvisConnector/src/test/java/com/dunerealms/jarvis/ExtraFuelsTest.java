package com.dunerealms.jarvis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class ExtraFuelsTest {
    @Test
    void redstoneBurnsThreeQuartersOfALavaBucket() {
        assertEquals(20000, ExtraFuels.LAVA_BUCKET_TICKS);
        assertEquals(15000, ExtraFuels.REDSTONE_TICKS);
        assertEquals(75, ExtraFuels.REDSTONE_TICKS * 100 / ExtraFuels.LAVA_BUCKET_TICKS);
        assertTrue(ExtraFuels.REDSTONE_TICKS <= Short.MAX_VALUE);
    }

    @Test
    void infusedCharcoalSmeltsExactlyOneHundredFiftyItemsInAnyCooker() {
        assertEquals(30000, ExtraFuels.ticksFor(ExtraFuels.INFUSED_SMELTS, Material.FURNACE, false));
        assertEquals(15000, ExtraFuels.ticksFor(ExtraFuels.INFUSED_SMELTS, Material.BLAST_FURNACE, false));
        assertEquals(15000, ExtraFuels.ticksFor(ExtraFuels.INFUSED_SMELTS, Material.FURNACE, true));
        assertTrue(ExtraFuels.ticksFor(ExtraFuels.INFUSED_SMELTS, Material.FURNACE, false) <= Short.MAX_VALUE);
    }

    @Test
    void alchemicalCoalSmeltsExactlyFiveHundredItemsPaidInSegments() {
        int furnace = ExtraFuels.ticksFor(ExtraFuels.ALCHEMICAL_SMELTS, Material.FURNACE, false);
        assertEquals(100000, furnace);
        assertEquals(50000, ExtraFuels.ticksFor(ExtraFuels.ALCHEMICAL_SMELTS, Material.BLAST_FURNACE, false));
        assertTrue(ExtraFuels.SEGMENT_TICKS <= Short.MAX_VALUE);
        int paid = 0;
        for (int left = furnace; left > 0; left -= Math.min(left, ExtraFuels.SEGMENT_TICKS)) paid += Math.min(left, ExtraFuels.SEGMENT_TICKS);
        assertEquals(furnace, paid);
    }

    @Test
    void nothingIsFuelWithoutAnItem() {
        assertEquals(0, ExtraFuels.smelts(null));
        assertEquals(0, ExtraFuels.burnTicks(null, Material.FURNACE, false));
    }
}
