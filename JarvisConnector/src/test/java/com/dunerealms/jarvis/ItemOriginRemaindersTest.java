package com.dunerealms.jarvis;

import org.bukkit.Material;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class ItemOriginRemaindersTest {
    @Test void onlyAcceptedConsumingBurnsQualify() {
        var event = new FurnaceBurnEvent(null, null, 20_000);
        assertTrue(ItemOriginRemainders.consumes(event));
        event.setCancelled(true);
        assertFalse(ItemOriginRemainders.consumes(event));
        event.setCancelled(false);
        event.setConsumeFuel(false);
        assertFalse(ItemOriginRemainders.consumes(event));
        event.setConsumeFuel(true);
        event.setBurning(false);
        assertFalse(ItemOriginRemainders.consumes(event));
        event.setBurning(true);
        event.setBurnTime(0);
        assertFalse(ItemOriginRemainders.consumes(event));
    }

    @Test void provenanceOnlyAppliesToASingleCleanEmptyBucket() {
        assertTrue(ItemOriginRemainders.plainRemainder(Material.BUCKET, 1, false));
        assertFalse(ItemOriginRemainders.plainRemainder(Material.BUCKET, 2, false));
        assertFalse(ItemOriginRemainders.plainRemainder(Material.BUCKET, 1, true));
        assertFalse(ItemOriginRemainders.plainRemainder(Material.WATER_BUCKET, 1, false));
        assertFalse(ItemOriginRemainders.plainRemainder(Material.LAVA_BUCKET, 1, false));
    }
}
