package com.dunerealms.gui;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class BearingTest {
 @Test void pointsFollowMinecraftAxes(){assertEquals("north",Bearing.direction(0,-10));assertEquals("east",Bearing.direction(10,0));assertEquals("south",Bearing.direction(0,10));assertEquals("west",Bearing.direction(-10,0));assertEquals("south-east",Bearing.direction(10,10));}
 @Test void describesDistanceAndDirection(){assertEquals("100 blocks east",Bearing.describe(100,0));assertEquals("right beside you",Bearing.describe(1,2));}
}
