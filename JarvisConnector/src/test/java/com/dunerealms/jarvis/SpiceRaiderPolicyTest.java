package com.dunerealms.jarvis;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class SpiceRaiderPolicyTest {
 @Test void unmarkedProtectedOrCancelledDepositsCannotBeConsumed(){
  assertTrue(SpiceRaiderPolicy.mine(true,false,false,0));
  assertFalse(SpiceRaiderPolicy.mine(false,false,false,0));
  assertFalse(SpiceRaiderPolicy.mine(true,true,false,0));
  assertFalse(SpiceRaiderPolicy.mine(true,false,true,0));
 }
 @Test void fullRaidersEscapeAndNeverMintMoreThanCarried(){
  assertTrue(SpiceRaiderPolicy.mine(true,false,false,5));assertFalse(SpiceRaiderPolicy.mine(true,false,false,6));
  assertFalse(SpiceRaiderPolicy.mine(true,false,false,-1));
  for(int carried=0;carried<=6;carried++)assertEquals(carried,SpiceRaiderPolicy.deathLoot(carried));
  assertEquals(0,SpiceRaiderPolicy.deathLoot(-3));assertEquals(6,SpiceRaiderPolicy.deathLoot(99));
 }
 @Test void nativeReachIncludesHeightAndScanCostIsBounded(){
  assertTrue(SpiceRaiderPolicy.inReach(1,1,1));assertFalse(SpiceRaiderPolicy.inReach(2,2,2));
  assertTrue(SpiceRaiderPolicy.SCAN_BUDGET<=128);assertTrue(SpiceRaiderPolicy.SCAN_RADIUS<=40);
 }
 @Test void goldmemberUsesExistingEighthMarkPolicyWithoutInventedStats()throws Exception{
  var policy=new ItemMetadataPolicy(getClass().getResourceAsStream("/item-templates.json"));
  var grade=policy.template(GoldmemberShovel.ID,"NETHERITE_SHOVEL");assertNotNull(grade);assertEquals("8",grade.mark());
  assertEquals("mining-tool",grade.itemClass());assertEquals(policy.template("dr_s1_spice_shovel_mk8","IRON_SHOVEL").quality(),grade.quality());
 }
}
