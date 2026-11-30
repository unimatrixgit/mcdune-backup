package dev.nexusstorage;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class MenuLayoutTest {
    @Test void tilesAreCentredInANineWideRow() {
        assertArrayEquals(new int[]{4}, MenuBridge.centred(1));
        assertArrayEquals(new int[]{3, 5}, MenuBridge.centred(2));
        assertArrayEquals(new int[]{3, 4, 5}, MenuBridge.centred(3));
        assertArrayEquals(new int[]{1, 3, 5, 7}, MenuBridge.centred(4));
        assertArrayEquals(new int[]{2, 3, 4, 5, 6}, MenuBridge.centred(5));
        assertArrayEquals(new int[]{1, 2, 3, 4, 5, 6, 7}, MenuBridge.centred(7));
        assertEquals(0, MenuBridge.centred(0).length); assertEquals(0, MenuBridge.centred(10).length);
        for (int n = 1; n <= 9; n++) { int[] c = MenuBridge.centred(n); if (c.length == 0) continue; assertEquals(8, c[0] + c[c.length - 1], "symmetric for " + n); }
    }
}
