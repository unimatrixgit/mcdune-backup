package com.dunerealms.jarvis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ExtraFuelsTest {
    @Test
    void redstoneBurnsThreeQuartersOfALavaBucket() {
        assertEquals(20000, ExtraFuels.LAVA_BUCKET_TICKS);
        assertEquals(15000, ExtraFuels.REDSTONE_TICKS);
        assertEquals(75, ExtraFuels.REDSTONE_TICKS * 100 / ExtraFuels.LAVA_BUCKET_TICKS);
    }

    @Test
    void infusedCharcoalSmeltsExactlyOneHundredFiftyItems() {
        assertEquals(30000, ExtraFuels.INFUSED_TICKS);
        assertEquals(150, ExtraFuels.INFUSED_TICKS / ExtraFuels.SMELT_TICKS);
        assertEquals(150, ExtraFuels.INFUSED_TICKS * 100 / ExtraFuels.LAVA_BUCKET_TICKS);
    }

    @Test
    void alchemicalCoalSmeltsExactlyFiveHundredItems() {
        assertEquals(100000, ExtraFuels.ALCHEMICAL_TICKS);
        assertEquals(500, ExtraFuels.ALCHEMICAL_TICKS / ExtraFuels.SMELT_TICKS);
    }

    @Test
    void redstoneAndInfusedBurnTimesFitTheFurnaceTimerField() {
        assertTrue(ExtraFuels.INFUSED_TICKS <= Short.MAX_VALUE);
        assertTrue(ExtraFuels.REDSTONE_TICKS <= Short.MAX_VALUE);
    }

    @Test
    void nothingIsFuelWithoutAnItem() {
        assertEquals(0, ExtraFuels.burnTicks(null));
    }
}
