package com.dunerealms.jarvis;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
class IndustrialUpgradeTest {
 @Test void timing(){
  for(int ticks:new int[]{1,5,10,25,50,100,200}){
   assertEquals(ticks,IndustrialUpgrade.speed(ticks,false));
   assertEquals((ticks+1)/2,IndustrialUpgrade.speed(ticks,true));
  }
 }
}
