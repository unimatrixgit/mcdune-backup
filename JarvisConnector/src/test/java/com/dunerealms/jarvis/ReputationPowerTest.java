package com.dunerealms.jarvis;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ReputationPowerTest {
 @Test void reputationLevelContributesPowerWithoutNativeTimeOrPopulationBonus(){
  assertEquals(0,ReputationPower.fromLevel(null));assertEquals(1,ReputationPower.fromLevel(1));assertEquals(25,ReputationPower.fromLevel(25));
  assertThrows(IllegalArgumentException.class,()->ReputationPower.fromLevel(0));assertThrows(IllegalArgumentException.class,()->ReputationPower.fromLevel(-1));
 }
}
