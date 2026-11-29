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
 @Test void threeRetaliationsEscalateFeesAndEndTheRevengeLoop(){
  var l=new ImperialRaidPlan.Ledger();long now=T;
  assertEquals(25_000,l.fee(s,"a","b",now));l.accept(s,"a","b",now,3);l.finish("b");
  assertEquals(1,l.level("b","a",++now));assertEquals(30_000,l.fee(s,"b","a",now));
  l.accept(s,"b","a",now,3);l.finish("a");
  assertEquals(2,l.level("a","b",++now));assertEquals(35_000,l.fee(s,"a","b",now));
  l.accept(s,"a","b",now,3);l.finish("b");
  assertEquals(3,l.level("b","a",++now));assertEquals(40_000,l.fee(s,"b","a",now));
  l.accept(s,"b","a",now,3);l.finish("a");
  assertFalse(l.hasRevenge("a","b",now+1));assertFalse(l.hasRevenge("b","a",now+1));
  assertEquals(ImperialRaidPlan.Verdict.ORDERER_COOLDOWN,l.check(s,"a","b",true,3,now+1));
 }
 @Test void restoredJournalRetainsActiveTargetRightsAndNextFee(){
  var l=new ImperialRaidPlan.Ledger();l.accept(s,"a","b",T,3);
  var copy=new ImperialRaidPlan.Ledger();copy.restore(l.durableSnapshot());
  assertEquals(ImperialRaidPlan.Verdict.RAID_ALREADY_ACTIVE,copy.check(s,"c","b",true,3,T+1));
  assertTrue(copy.hasRevenge("b","a",T+1));assertEquals(30_000,copy.fee(s,"b","a",T+1));
  copy.finish("b");copy.accept(s,"b","a",T+2,3);
  var again=new ImperialRaidPlan.Ledger();again.restore(copy.durableSnapshot());
  assertFalse(again.hasRevenge("b","a",T+3));assertEquals(2,again.level("a","b",T+3));
  assertEquals(35_000,again.fee(s,"a","b",T+3));
 }
 @Test void revengeExpiresAndSnapshotsCannotBeMutated(){
  var l=new ImperialRaidPlan.Ledger();l.accept(s,"a","b",T,3);var saved=l.durableSnapshot();
  assertThrows(UnsupportedOperationException.class,()->saved.revengeLevel().put("b",99));
  l.accept(s,"b","a",T+1,3);assertEquals(0,saved.revengeLevel().get("b"));
  var copy=new ImperialRaidPlan.Ledger();copy.restore(saved);
  assertFalse(copy.hasRevenge("b","a",T+ImperialRaidPlan.Ledger.REVENGE_MS));
  assertEquals(25_000,copy.fee(s,"b","a",T+ImperialRaidPlan.Ledger.REVENGE_MS));
 }
}
