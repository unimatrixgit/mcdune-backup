package com.dunerealms.jarvis;

import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OrdosDeerTest {
    @Test
    void onlyFarmAnimalSpawnsGiveWayAndOnlyBelowTheChance() {
        assertTrue(OrdosDeer.replaces(EntityType.COW, 0.0));
        assertTrue(OrdosDeer.replaces(EntityType.SHEEP, OrdosDeer.REPLACE_CHANCE - 0.01));
        assertFalse(OrdosDeer.replaces(EntityType.PIG, OrdosDeer.REPLACE_CHANCE));
        assertFalse(OrdosDeer.replaces(EntityType.WOLF, 0.0));
        assertFalse(OrdosDeer.replaces(EntityType.HORSE, 0.0));
    }

    @Test
    void cutsStayBetweenOneAndThreeWithoutLootingAndGrowWithIt() {
        for (int roll = 0; roll < 3; roll++) {
            assertTrue(OrdosDeer.cuts(roll, 0) >= 1 && OrdosDeer.cuts(roll, 0) <= 3);
            assertTrue(OrdosDeer.cuts(roll, 3) > OrdosDeer.cuts(roll, 0));
        }
        assertEquals(1, OrdosDeer.cuts(0, -4));
    }
}
