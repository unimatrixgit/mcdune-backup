package com.dunerealms.jarvis;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ImperialRaidPlanTest {
 private final ImperialRaidPlan.Settings s=ImperialRaidPlan.Settings.defaults();
 private static final long T=1_000_000_000L;

 @Test void acceptsAFreshOrder(){
  var l=new ImperialRaidPlan.Ledger();
  assertEquals(ImperialRaidPlan.Verdict.OK,l.check(s,"a","b",true,3,T));
 }
 @Test void refusesOwnClanAndMissingHome(){
  var l=new ImperialRaidPlan.Ledger();
  assertEquals(ImperialRaidPlan.Verdict.SAME_CLAN,l.check(s,"a","a",true,3,T));
  assertEquals(ImperialRaidPlan.Verdict.NO_TARGET_HOME,l.check(s,"a","b",false,3,T));
 }
 @Test void ordererCooldownAndTargetProtectionApplyThenExpire(){
  var l=new ImperialRaidPlan.Ledger();l.accept(s,"a","b",T);l.finish("b");
  assertEquals(ImperialRaidPlan.Verdict.ORDERER_COOLDOWN,l.check(s,"a","c",true,3,T+1000));
  assertEquals(ImperialRaidPlan.Verdict.TARGET_PROTECTED,l.check(s,"x","b",true,3,T+1000));
  assertEquals(ImperialRaidPlan.Verdict.OK,l.check(s,"x","c",true,3,T+1000));
  assertEquals(ImperialRaidPlan.Verdict.OK,l.check(s,"a","b",true,3,T+s.ordererCooldownMs()+1));
 }
 @Test void aTargetUnderRaidCannotBeRaidedAgainEvenWithNoCooldown(){
  var open=new ImperialRaidPlan.Settings(1000,1000,0,0,0,4,1,14);var l=new ImperialRaidPlan.Ledger();
  l.accept(open,"a","b",T);
  assertEquals(ImperialRaidPlan.Verdict.RAID_ALREADY_ACTIVE,l.check(open,"c","b",true,3,T+500));
  assertEquals(ImperialRaidPlan.Verdict.OK,l.check(open,"c","b",true,3,T+2500));
 }
 @Test void minimumDefendersIsEnforced(){
  var strict=new ImperialRaidPlan.Settings(1000,1000,0,0,2,4,1,14);
  assertEquals(ImperialRaidPlan.Verdict.TOO_FEW_DEFENDERS,new ImperialRaidPlan.Ledger().check(strict,"a","b",true,1,T));
 }
 @Test void partySizeScalesAndIsCapped(){
  assertEquals(4,ImperialRaidPlan.raiderCount(s,0));
  assertEquals(7,ImperialRaidPlan.raiderCount(s,3));
  assertEquals(14,ImperialRaidPlan.raiderCount(s,500));
  assertEquals(2,ImperialRaidPlan.raiderCount(new ImperialRaidPlan.Settings(1,1,0,0,0,0,0,14),0));
 }
 @Test void partyHasOneCaptainFirstAndSomeCrossbows(){
  var party=ImperialRaidPlan.party(9);
  assertEquals(9,party.size());assertTrue(party.get(0).captain());assertFalse(party.get(0).ranged());
  assertEquals(1,party.stream().filter(ImperialRaidPlan.Slot::captain).count());
  assertEquals(2,party.stream().filter(ImperialRaidPlan.Slot::ranged).count());
 }
 @Test void countdownMilestonesFireOnceWhenCrossed(){
  assertTrue(ImperialRaidPlan.crossed(61_000,60_000,60_000));
  assertFalse(ImperialRaidPlan.crossed(60_000,59_000,60_000));
  assertFalse(ImperialRaidPlan.crossed(120_000,100_000,60_000));
 }
 @Test void snapshotRoundTrips(){
  var l=new ImperialRaidPlan.Ledger();l.accept(s,"a","b",T);var snap=l.snapshot();
  var copy=new ImperialRaidPlan.Ledger();copy.restore(snap.get("ordered"),snap.get("raided"));
  assertEquals(ImperialRaidPlan.Verdict.ORDERER_COOLDOWN,copy.check(s,"a","c",true,3,T+10));
  assertEquals("1m 30s",ImperialRaidPlan.format(90_000));
 }
 @Test void retaliationChainsAndTheFeeClimbsByTheStepEachLink(){
  var l=new ImperialRaidPlan.Ledger();
  assertEquals(25_000,l.fee(s,"a","b",T));
  l.accept(s,"a","b",T);l.finish("b");
  assertEquals(30_000,l.fee(s,"b","a",T+1000));            // first answer
  assertEquals(ImperialRaidPlan.Verdict.OK,l.check(s,"b","a",true,3,T+1000));
  l.accept(s,"b","a",T+1000);l.finish("a");
  assertEquals(35_000,l.fee(s,"a","b",T+2000));            // and the answer to the answer
  assertEquals(ImperialRaidPlan.Verdict.OK,l.check(s,"a","b",true,3,T+2000)); // bypasses target protection too
  l.accept(s,"a","b",T+2000);l.finish("b");
  assertEquals(40_000,l.fee(s,"b","a",T+3000));
  assertEquals(25_000,l.fee(s,"b","c",T+3000));            // anyone else pays the base
 }
 @Test void aBrokenChainResetsTheFee(){
  var l=new ImperialRaidPlan.Ledger();l.accept(s,"a","b",T);l.finish("b");
  assertEquals(30_000,l.fee(s,"b","a",T+1000));
  assertEquals(25_000,l.fee(s,"b","a",T+ImperialRaidPlan.Ledger.REVENGE_MS+1)); // too slow: fresh raid
 }
 @Test void retaliationBypassesAnOrdererCooldownButExpires(){
  var l=new ImperialRaidPlan.Ledger();l.accept(s,"b","c",T+5000);l.finish("c");   // b is on cooldown
  l.accept(s,"a","b",T+10);l.finish("b");                                        // b is raided by a
  assertEquals(ImperialRaidPlan.Verdict.OK,l.check(s,"b","a",true,3,T+20));       // revenge skips b's cooldown
  assertEquals(ImperialRaidPlan.Verdict.ORDERER_COOLDOWN,l.check(s,"b","d",true,3,T+20)); // not against others
  assertEquals(ImperialRaidPlan.Verdict.ORDERER_COOLDOWN,l.check(s,"b","a",true,3,T+10+ImperialRaidPlan.Ledger.REVENGE_MS+1));
 }
 @Test void thirdRetaliationEndsTheLoop(){
  var l=new ImperialRaidPlan.Ledger();
  l.accept(s,"a","b",T,3);l.accept(s,"b","a",T+1,3);l.accept(s,"a","b",T+2,3);   // levels 0,1,2
  assertTrue(l.hasRevenge("b","a",T+3));
  assertEquals(3,l.level("b","a",T+3));
  l.accept(s,"b","a",T+3,3);                                                      // level 3 -> war takes over
  assertFalse(l.hasRevenge("a","b",T+4));assertFalse(l.hasRevenge("b","a",T+4));
 }
}
