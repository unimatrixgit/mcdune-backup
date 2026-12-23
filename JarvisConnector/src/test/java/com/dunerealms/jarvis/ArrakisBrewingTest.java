package com.dunerealms.jarvis;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;

class ArrakisBrewingTest {
 @Test void outcomesAreExactlyFiftyFiveFortyFive(){
  Map<String,Integer> counts=new HashMap<>();
  for(int roll=0;roll<100;roll++)counts.merge(ArrakisBrewing.outcome(roll),1,Integer::sum);
  assertEquals(Map.of("jerboa_water_vial",50,"water_of_life",5,"",45),counts);
  assertThrows(IllegalArgumentException.class,()->ArrakisBrewing.outcome(100));
 }
 @Test void consumptionHasIndependentOnePercentFatalOutcome(){
  assertEquals(1,java.util.stream.IntStream.range(0,100).filter(ArrakisBrewing::fatal).count());
  assertThrows(IllegalArgumentException.class,()->ArrakisBrewing.fatal(-1));
 }
 @Test void boostRoundsToNearestVanillaAmplifier(){
  assertEquals(0,ArrakisBrewing.strongerAmplifier(0));assertEquals(2,ArrakisBrewing.strongerAmplifier(1));assertEquals(3,ArrakisBrewing.strongerAmplifier(2));assertEquals(4,ArrakisBrewing.strongerAmplifier(3));assertEquals(255,ArrakisBrewing.strongerAmplifier(255));
 }
}
