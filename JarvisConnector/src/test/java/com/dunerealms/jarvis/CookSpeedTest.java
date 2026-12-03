package com.dunerealms.jarvis;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class CookSpeedTest {
 @Test void halvesVanillaCookTimes(){assertEquals(100,CookSpeed.doubled(200));assertEquals(50,CookSpeed.doubled(100));assertEquals(300,CookSpeed.doubled(600));}
 @Test void neverBelowOneTick(){assertEquals(1,CookSpeed.doubled(1));assertEquals(1,CookSpeed.doubled(0));assertEquals(1,CookSpeed.doubled(-5));}
 @Test void oddTimesRoundDown(){assertEquals(2,CookSpeed.doubled(5));}
}
