package com.example.duneterrain;

import org.junit.jupiter.api.Test;
import org.bukkit.Material;
import static org.junit.jupiter.api.Assertions.*;

class DesertLionsTest {
    @Test void exactNamesOnly() {
        assertTrue(DesertLions.quarry("SandCat","sandcat","Leader"));
        assertFalse(DesertLions.quarry("Sand","SandCat","Leader"));
        assertFalse(DesertLions.quarry("Leader","leader","Leader"));
        assertFalse(DesertLions.quarry(null,"sandcat","Leader"));
    }
    @Test void onlyNativeRawMeat() {
        assertTrue(DesertLions.food("jerboa_raw_meat"));
        assertFalse(DesertLions.food(null));
        assertFalse(DesertLions.food("jerboa_cooked_meat"));
        assertFalse(DesertLions.food("rabbit"));
    }
    @Test void openDesertOnly() {
        assertTrue(DesertLions.habitat("arrakis", Material.SAND,15));
        assertTrue(DesertLions.habitat("Arrakis", Material.RED_SAND,15));
        assertFalse(DesertLions.habitat("caladan", Material.SAND,15));
        assertFalse(DesertLions.habitat("arrakis", Material.SAND,11));
        assertFalse(DesertLions.habitat("arrakis", Material.STONE,15));
    }
}
