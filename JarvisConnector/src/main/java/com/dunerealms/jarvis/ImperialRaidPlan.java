package com.dunerealms.jarvis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Pure rules for an Imperial raid: no Bukkit types, so it is unit-testable without a server. */
final class ImperialRaidPlan {
 /** All durations are milliseconds. */
 record Settings(long noticeMs,long durationMs,long ordererCooldownMs,long targetCooldownMs,int minDefendersOnline,int baseRaiders,int perDefender,int maxRaiders,long baseFee,long feeStep){
  Settings(long noticeMs,long durationMs,long ordererCooldownMs,long targetCooldownMs,int minDefendersOnline,int baseRaiders,int perDefender,int maxRaiders){this(noticeMs,durationMs,ordererCooldownMs,targetCooldownMs,minDefendersOnline,baseRaiders,perDefender,maxRaiders,25_000L,5_000L);}
  static Settings defaults(){return new Settings(10*60_000L,15*60_000L,24*3_600_000L,6*3_600_000L,0,4,1,14);}
 }
 enum Verdict{OK,SAME_CLAN,NO_TARGET_HOME,RAID_ALREADY_ACTIVE,ORDERER_COOLDOWN,TARGET_PROTECTED,TOO_FEW_DEFENDERS}
 /** One member of the party; the captain is always first. */
 record Slot(boolean captain,boolean ranged){}

 /** Remembers who ordered and who was raided; the caller persists {@link #snapshot()}. */
 static final class Ledger{
  private final Map<String,Long> ordered=new HashMap<>(),raided=new HashMap<>();
  private final Map<String,Long> activeUntil=new HashMap<>();
  /** Retaliation right: a raided clan may raid its raider back, once, without its own cooldown. */
  private final Map<String,String> revengeAgainst=new HashMap<>();private final Map<String,Long> revengeUntil=new HashMap<>();private final Map<String,Integer> revengeLevel=new HashMap<>();
  static final long REVENGE_MS=24*3_600_000L;
  boolean hasRevenge(String orderer,String target,long now){return target.equals(revengeAgainst.get(orderer))&&revengeUntil.getOrDefault(orderer,0L)>now;}
  /** Position in an unbroken tit-for-tat chain: 0 for a fresh raid, +1 for each retaliation. */
  int level(String orderer,String target,long now){return hasRevenge(orderer,target,now)?revengeLevel.getOrDefault(orderer,0)+1:0;}
  /** Fee in DM (major units) owed to taxes: base plus a step per sequential raid. The caller charges it. */
  long fee(Settings s,String orderer,String target,long now){return s.baseFee()+s.feeStep()*level(orderer,target,now);}
  Verdict check(Settings s,String orderer,String target,boolean targetHasHome,int defendersOnline,long now){
   if(orderer.equals(target))return Verdict.SAME_CLAN;
   if(!targetHasHome)return Verdict.NO_TARGET_HOME;
   if(activeUntil.getOrDefault(target,0L)>now)return Verdict.RAID_ALREADY_ACTIVE;
   if(!hasRevenge(orderer,target,now)&&now-ordered.getOrDefault(orderer,Long.MIN_VALUE/2)<s.ordererCooldownMs())return Verdict.ORDERER_COOLDOWN;
   if(!hasRevenge(orderer,target,now)&&now-raided.getOrDefault(target,Long.MIN_VALUE/2)<s.targetCooldownMs())return Verdict.TARGET_PROTECTED;
   if(defendersOnline<s.minDefendersOnline())return Verdict.TOO_FEW_DEFENDERS;
   return Verdict.OK;
  }
  /** Records an accepted order. The raid occupies the target from the order until it ends. */
  void accept(Settings s,String orderer,String target,long now){accept(s,orderer,target,now,0);}
  /** warAfter>0: the retaliation that reaches that level ends the loop (a war takes over), so no further right is granted. */
  void accept(Settings s,String orderer,String target,long now,int warAfter){
   int next=level(orderer,target,now);boolean retaliation=hasRevenge(orderer,target,now);
   if(retaliation){revengeAgainst.remove(orderer);revengeUntil.remove(orderer);revengeLevel.remove(orderer);}
   else ordered.put(orderer,now);
   // The clan just raided may now answer, so a chain can continue (each link costs more).
   if(warAfter>0&&next>=warAfter){revengeAgainst.remove(target);revengeUntil.remove(target);revengeLevel.remove(target);}
   else{revengeAgainst.put(target,orderer);revengeUntil.put(target,now+REVENGE_MS);revengeLevel.put(target,next);}
   raided.put(target,now);activeUntil.put(target,now+s.noticeMs()+s.durationMs());
  }
  void finish(String target){activeUntil.remove(target);}
  long ordererCooldownLeft(Settings s,String orderer,long now){return Math.max(0,s.ordererCooldownMs()-(now-ordered.getOrDefault(orderer,Long.MIN_VALUE/2)));}
  long targetCooldownLeft(Settings s,String target,long now){return Math.max(0,s.targetCooldownMs()-(now-raided.getOrDefault(target,Long.MIN_VALUE/2)));}
  /** Full advisory journal state. Central paid-order receipts remain authoritative. */
  record State(Map<String,Long> ordered,Map<String,Long> raided,Map<String,Long> activeUntil,
               Map<String,String> revengeAgainst,Map<String,Long> revengeUntil,Map<String,Integer> revengeLevel){
   State{ordered=Map.copyOf(ordered);raided=Map.copyOf(raided);activeUntil=Map.copyOf(activeUntil);
    revengeAgainst=Map.copyOf(revengeAgainst);revengeUntil=Map.copyOf(revengeUntil);revengeLevel=Map.copyOf(revengeLevel);}
  }
  State durableSnapshot(){return new State(ordered,raided,activeUntil,revengeAgainst,revengeUntil,revengeLevel);}
  void restore(State state){
   ordered.clear();ordered.putAll(state.ordered());raided.clear();raided.putAll(state.raided());
   activeUntil.clear();activeUntil.putAll(state.activeUntil());revengeAgainst.clear();revengeAgainst.putAll(state.revengeAgainst());
   revengeUntil.clear();revengeUntil.putAll(state.revengeUntil());revengeLevel.clear();revengeLevel.putAll(state.revengeLevel());
  }
  Map<String,Map<String,Long>> snapshot(){return Map.of("ordered",new HashMap<>(ordered),"raided",new HashMap<>(raided));}
  void restore(Map<String,Long> orderedRows,Map<String,Long> raidedRows){ordered.clear();raided.clear();ordered.putAll(orderedRows);raided.putAll(raidedRows);}
 }

 /** Party size scales with the defenders online and is always capped. */
 static int raiderCount(Settings s,int defendersOnline){
  int wanted=s.baseRaiders()+Math.max(0,defendersOnline)*s.perDefender();
  return Math.max(2,Math.min(s.maxRaiders(),wanted));
 }
 /** Captain first, then roughly one crossbow per three raiders, the rest melee. */
 static List<Slot> party(int count){
  var slots=new ArrayList<Slot>();slots.add(new Slot(true,false));
  for(int i=1;i<count;i++)slots.add(new Slot(false,i%3==0));
  return slots;
 }
 /** Milestones at which the target clan is told how long is left (ms before start). */
 static final long[] COUNTDOWN={5*60_000L,60_000L,10_000L};
 static boolean crossed(long previousLeft,long left,long milestone){return previousLeft>milestone&&left<=milestone;}

 static String format(long ms){
  long s=Math.max(0,ms/1000),h=s/3600,m=s%3600/60,sec=s%60;
  if(h>0)return h+"h "+m+"m";if(m>0)return m+"m "+sec+"s";return sec+"s";
 }
}
