package com.example.dunechest;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class QuarryTierTest {
    @Test void minesEveryCellOncePerLayer() {
        for (var tier : QuarryTier.values()) {
            int area = 256 * tier.chunks;
            var seen = new java.util.HashSet<Integer>();
            for (int i = 0; i < area; i++) {
                int row = tier.forward(i), col = tier.right(i);
                assertTrue(row >= 0 && row < Math.max(1, tier.chunks / 2));
                assertTrue(col >= 0 && col < Math.min(2, tier.chunks));
                assertTrue(seen.add((row * 2 + col) * 256 + (i & 255)));
                assertEquals(0, tier.layer(i));
                assertEquals(1, tier.layer(area+i));
                assertEquals(row, tier.forward(area+i));
                assertEquals(col, tier.right(area+i));
            }
        }
    }

    @Test void oldMachinesAndInvalidTagsKeepSingleChunk() {
        for (int n : new int[]{-1,0,1,4,99}) assertEquals(1, QuarryTier.from(n).chunks);
        assertEquals(4, QuarryTier.from(2).chunks);
        assertEquals(8, QuarryTier.from(3).chunks);
    }
}
