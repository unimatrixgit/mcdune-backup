package com.dunerealms.gui;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class DepartureWindowTest {
 @Test void fiveMinuteTravelWindowsHaveTwoMinuteLaunchAndThirteenMinuteWait(){
  for(long start:new long[]{0,1200,2400,3600}){
   assertTrue(DepartureWindow.open(start));assertTrue(DepartureWindow.open(start+299));assertFalse(DepartureWindow.open(start+300));
   assertEquals(DepartureWindow.Phase.LAUNCHING,DepartureWindow.phase(start+419));assertEquals(DepartureWindow.Phase.WAITING,DepartureWindow.phase(start+420));
   assertEquals(300,DepartureWindow.remaining(start));assertEquals(120,DepartureWindow.remaining(start+300));assertEquals(780,DepartureWindow.remaining(start+420));assertEquals(1,DepartureWindow.remaining(start+1199));
   assertEquals(start+119,DepartureWindow.nextBoarding(start+119));
   assertEquals(start+1200,DepartureWindow.nextBoarding(start+300));assertEquals(1.0,DepartureWindow.progress(start));
  }
 }
}
