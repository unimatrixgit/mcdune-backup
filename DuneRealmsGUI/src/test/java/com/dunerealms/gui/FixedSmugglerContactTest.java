package com.dunerealms.gui;

import org.bukkit.Location;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FixedSmugglerContactTest {
    @Test void contactsMustBeAtLeastSixtyFourBlocksApartHorizontally() {
        var origin = new Location(null, 10, 64, 10);
        assertFalse(PolQuestNpc.deliverySeparation(origin, new Location(null, 73, 180, 10)));
        assertTrue(PolQuestNpc.deliverySeparation(origin, new Location(null, 74, 64, 10)));
        assertTrue(PolQuestNpc.deliverySeparation(origin, new Location(null, 10, 64, -54)));
    }
}
