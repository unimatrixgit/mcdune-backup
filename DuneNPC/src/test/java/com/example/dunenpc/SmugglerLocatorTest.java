package com.example.dunenpc;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class SmugglerLocatorTest {
    @Test void eightPointsFollowMinecraftAxes() {
        assertEquals("north", SmugglerLocator.direction(0, -10));
        assertEquals("east", SmugglerLocator.direction(10, 0));
        assertEquals("south", SmugglerLocator.direction(0, 10));
        assertEquals("west", SmugglerLocator.direction(-10, 0));
        assertEquals("north-east", SmugglerLocator.direction(10, -10));
        assertEquals("south-west", SmugglerLocator.direction(-10, 10));
        assertEquals("north-west", SmugglerLocator.direction(-10, -10));
    }
    @Test void descriptionNamesDistanceAndDirection() {
        assertEquals("100 blocks east", SmugglerLocator.describe(100, 0));
        assertEquals("right beside you", SmugglerLocator.describe(2, 3));
    }
    @Test void nearestPicksTheClosestAndHandlesNone() {
        double[] xs = {100, 10, -50}, zs = {0, 10, 0};
        assertEquals(1, SmugglerLocator.nearest(xs, zs, 0, 0));
        assertEquals(-1, SmugglerLocator.nearest(new double[0], new double[0], 0, 0));
    }
    @Test void coverageUsesTheRadius() {
        double[] xs = {90}, zs = {0};
        assertTrue(SmugglerLocator.within(xs, zs, 0, 0, 96));
        assertFalse(SmugglerLocator.within(xs, zs, 0, 0, 80));
        assertFalse(SmugglerLocator.within(new double[0], new double[0], 0, 0, 96));
    }
}
