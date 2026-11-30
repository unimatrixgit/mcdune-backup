package com.dunerealms.jarvis;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Expiring server-owned roster projection; no membership or permission writes. */
final class WarCombatPolicy {
 enum Decision { DEFAULT, DENY, ALLOW }
 record Member(UUID campaign,String side,long leaseUntil,Set<UUID> worlds) {
  Member { worlds=Set.copyOf(worlds); }
 }
 private static Member active(Map<UUID,Member> members,UUID player,long now){
  Member member=members.get(player);return member!=null&&member.leaseUntil()>now?member:null;
 }
 static Decision decide(Map<UUID,Member> members,UUID attacker,UUID victim,UUID world,long now){
  Member a=active(members,attacker,now),v=active(members,victim,now);
  if(a==null&&v==null)return Decision.DEFAULT;
  if(a==null||v==null||!a.campaign().equals(v.campaign())||a.side().equals(v.side())||!a.worlds().contains(world)||!v.worlds().contains(world))return Decision.DENY;
  return Decision.ALLOW;
 }
}
