package com.dunerealms.jarvis;
/** v1: one current Reputation level contributes one fixed native power point.
 * Native time/death regeneration cannot change fixed power. Personal XP is never read. */
final class ReputationPower {
 static double fromLevel(Integer level){
  if(level==null)return 0; // Missing reputation grants no inferred native power.
  if(level<1||level>1000000)throw new IllegalArgumentException("Invalid current Reputation level");
  return level.doubleValue();
 }
 private ReputationPower(){}
}
