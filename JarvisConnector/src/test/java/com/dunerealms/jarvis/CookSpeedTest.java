package com.dunerealms.jarvis;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class CookSpeedTest {
 @Test void halvesVanillaCookTimes(){assertEquals(100,CookSpeed.doubled(200));assertEquals(50,CookSpeed.doubled(100));assertEquals(300,CookSpeed.doubled(600));}
 @Test void neverBelowOneTick(){assertEquals(1,CookSpeed.doubled(1));assertEquals(1,CookSpeed.doubled(0));assertEquals(1,CookSpeed.doubled(-5));}
 @Test void oddTimesRoundDown(){assertEquals(2,CookSpeed.doubled(5));}
 @Test void spiceCoalSmeltsFiftyItemsInEveryCooker(){
  assertEquals(10000,CookSpeed.burnTicks(200,false,50));assertEquals(5000,CookSpeed.burnTicks(100,false,50));
  assertEquals(5000,CookSpeed.burnTicks(200,true,50));assertEquals(2500,CookSpeed.burnTicks(100,true,50));
 }
 @Test void burnTimeFitsTheShortLimitOfTheEvent(){assertEquals(32767,CookSpeed.burnTicks(200,false,500));}
}
