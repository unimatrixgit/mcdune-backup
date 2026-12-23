package com.dunerealms.jarvis;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Expiring server-owned roster projection; no membership or permission writes. */
final class WarCombatPolicy {
 private static volatile OrganisationDirectory groups=OrganisationDirectory.EMPTY;
 static void publish(OrganisationDirectory next){groups=next;}
 static synchronized void refresh(com.google.gson.JsonObject state){publish(groups.next(state));}
 static boolean allied(OrganisationDirectory state,UUID a,UUID b){
  if(a.equals(b))return false;
  for(var group:state.clans())if(group.members().containsKey(a)&&group.members().containsKey(b))return true;
  for(var group:state.companies())if(group.members().containsKey(a)&&group.members().containsKey(b))return true;
  return false;
 }
 enum Decision { DEFAULT, DENY, ALLOW }
 record Member(UUID campaign,String side,long leaseUntil,Set<UUID> worlds) {
  Member { worlds=Set.copyOf(worlds); }
 }
 private static Member active(Map<UUID,Member> members,UUID player,long now){
  Member member=members.get(player);return member!=null&&member.leaseUntil()>now?member:null;
 }
 static Decision decide(Map<UUID,Member> members,UUID attacker,UUID victim,UUID world,long now){
  if(allied(groups,attacker,victim))return Decision.DENY;
  Member a=active(members,attacker,now),v=active(members,victim,now);
  if(a==null&&v==null)return Decision.DEFAULT;
  if(a==null||v==null||!a.campaign().equals(v.campaign())||a.side().equals(v.side())||!a.worlds().contains(world)||!v.worlds().contains(world))return Decision.DENY;
  return Decision.ALLOW;
 }
}
