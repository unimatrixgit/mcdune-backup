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

    @Test void bucketPickupPreservesAnExistingOriginOrUsesTheActualWorld() {
        assertTrue(ItemOriginRemainders.bucketPickup(Material.BUCKET, Material.LAVA, Material.LAVA_BUCKET));
        assertTrue(ItemOriginRemainders.bucketPickup(Material.BUCKET, Material.LAVA_CAULDRON, Material.LAVA_BUCKET));
        assertTrue(ItemOriginRemainders.bucketPickup(Material.BUCKET, Material.WATER, Material.WATER_BUCKET));
        assertTrue(ItemOriginRemainders.bucketPickup(Material.BUCKET, Material.WATER_CAULDRON, Material.WATER_BUCKET));
        assertTrue(ItemOriginRemainders.bucketPickup(Material.BUCKET, Material.POWDER_SNOW, Material.POWDER_SNOW_BUCKET));
        assertTrue(ItemOriginRemainders.bucketPickup(Material.BUCKET, Material.POWDER_SNOW_CAULDRON, Material.POWDER_SNOW_BUCKET));
        assertFalse(ItemOriginRemainders.bucketPickup(Material.WATER_BUCKET, Material.WATER_CAULDRON, Material.WATER_BUCKET));
        assertFalse(ItemOriginRemainders.bucketPickup(Material.BUCKET, Material.WATER, Material.LAVA_BUCKET));
        assertEquals("arrakis", ItemOriginRemainders.pickupOrigin("arrakis", "giedi_prime_nether"));
        assertEquals("giedi_prime_nether", ItemOriginRemainders.pickupOrigin(null, "giedi_prime_nether"));
        assertNull(ItemOriginRemainders.pickupOrigin(null, "unknown-world"));
        for(String world:new String[]{"lobby_base","lobby_base_nether","lobby_base_the_end","lobby_arrakis","guild_lobby"})
            assertEquals(world,ItemOriginRemainders.pickupOrigin(null,world));
    }

    @Test void provenanceOnlyAppliesToASingleCleanEmptyBucket() {
        assertTrue(ItemOriginRemainders.plainRemainder(Material.BUCKET, 1, false));
        assertFalse(ItemOriginRemainders.plainRemainder(Material.BUCKET, 2, false));
        assertFalse(ItemOriginRemainders.plainRemainder(Material.BUCKET, 1, true));
        assertFalse(ItemOriginRemainders.plainRemainder(Material.WATER_BUCKET, 1, false));
        assertFalse(ItemOriginRemainders.plainRemainder(Material.LAVA_BUCKET, 1, false));
    }
}
