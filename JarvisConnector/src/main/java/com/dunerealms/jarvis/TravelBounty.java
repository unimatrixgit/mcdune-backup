package com.dunerealms.jarvis;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

/** Wording and identifiers for travel bounties. The amounts and payouts are decided by central JARVIS only. */
final class TravelBounty {
 private static final Map<String,String> WORLDS=Map.of("caladan","Kaladam","giedi_prime","Giedermark","kaitain","Kaiterhof","sigma_draconis_iv","Sigmadraken IV","arrakis","Arrakduin");
 private TravelBounty(){}

 static String dm(long minor){return BigDecimal.valueOf(minor,2).toPlainString()+" DM";}
 static String world(String server){return WORLDS.getOrDefault(server,"this world");}
 /** Only characters a Minecraft name can contain survive, so a crafted central value cannot add colour or markup. */
 static String safe(String name){String clean=name==null?"":name.replaceAll("[^A-Za-z0-9_.\\- ]","").strip();return clean.isEmpty()?"A traveller":clean.substring(0,Math.min(32,clean.length()));}

 static String announce(String traveller,String server,long amountMinor){
  return "UNSANCTIONED TRAVELLER: "+safe(traveller)+" arrived on "+world(server)+" without Imperial sanction. Bounty: "+dm(amountMinor)+" on their head!";
 }
 static String warnTraveller(String server,long amountMinor){
  return "J.A.R.V.I.S. · You are an unsanctioned traveller on "+world(server)+". A bounty of "+dm(amountMinor)+" has been placed on you.";
 }
 static String claimed(String hunter,String traveller,long amountMinor){
  return safe(hunter)+" claimed the "+dm(amountMinor)+" bounty on "+safe(traveller)+"!";
 }
 /** The same death always yields the same reference, so a repeated report can never pay twice. */
 static UUID claimReference(UUID victim,UUID killer,long deathMillis){
  return UUID.nameUUIDFromBytes(("travel-bounty-kill:"+victim+":"+killer+":"+deathMillis).getBytes(StandardCharsets.UTF_8));
 }
}
