package com.example.dunechest;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BucketStationTest {
    @Test void fluidsFollowPlanetRules() {
        for (String world : new String[]{"arrakis","caladan","kaitain","sigma_draconis_iv","giedi_prime"}) {
            assertTrue(BucketStation.accepts(world, Material.LAVA));
            assertEquals(!world.equals("arrakis"), BucketStation.accepts(world, Material.WATER));
            assertFalse(BucketStation.accepts(world, Material.POWDER_SNOW));
            assertFalse(BucketStation.accepts(world, null));
        }
    }
    @Test void fieldStartsInFrontAndCoversEveryOrchardColumnOnce() {
        var seen=new java.util.HashSet<Integer>();
        assertEquals(0,BucketStation.side(0));
        assertEquals(1,BucketStation.ahead(0));
        for(int i=0;i<BucketStation.AREA;i++){
            int row=BucketStation.ahead(i),offset=BucketStation.side(i);
            assertTrue(row>=1 && row<=32 && Math.abs(offset)<=7);
            assertTrue(seen.add(row*15+offset));
        }
        assertEquals(480,seen.size());
    }
}
