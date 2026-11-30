package com.dunerealms.jarvis;
import com.google.gson.*;
import java.util.*;

/** Resource guard for authenticated central projections, never a local war declaration. */
final class WarRosterBound {
 static int limit(JsonObject campaign){
  if(!campaign.has("raidEscalation"))return 86;
  JsonObject marker=campaign.getAsJsonObject("raidEscalation");
  if(marker==null||!marker.keySet().equals(Set.of("orderId","chainId","receiptKeyId")))throw new IllegalStateException("Invalid raid war authority marker");
  for(String key:marker.keySet()){
   JsonElement value=marker.get(key);if(!value.isJsonPrimitive()||!value.getAsJsonPrimitive().isString())throw new IllegalStateException("Invalid raid war identity");
   String text=value.getAsString();UUID id=UUID.fromString(text);if(!id.toString().equals(text.toLowerCase(Locale.ROOT)))throw new IllegalStateException("Invalid raid war identity");
  }
  return 5000;
 }
 static void validate(JsonObject campaign,JsonArray roster){if(roster==null||roster.size()>limit(campaign))throw new IllegalStateException("War roster exceeds its verified projection bound");}
}
