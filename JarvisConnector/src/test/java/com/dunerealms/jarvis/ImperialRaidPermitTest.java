package com.dunerealms.jarvis;
import com.google.gson.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ImperialRaidPermitTest {
 private static final long NOW=1_000_000;
 static JsonObject response(boolean accepted){
  JsonObject response=new JsonObject();response.addProperty("ok",true);response.addProperty("schema",1);response.addProperty("state",accepted?"accepted":"prepared");JsonObject o=new JsonObject();response.add("order",o);
  for(String key:new String[]{"id","requestId","preflightNonce","actorUuid","orderingClanId","targetClanId","chainId"})o.addProperty(key,UUID.randomUUID().toString());
  o.addProperty("inputHash","a".repeat(64));o.addProperty("preparedAt",NOW-100);o.addProperty("expiresAt",NOW+1000);
  o.addProperty("orderingClanName","Atreides");o.addProperty("targetClanName","Harkonnen");o.addProperty("sourceAccountId","42");o.addProperty("feeMinor","2500000");o.addProperty("currency","DM");o.addProperty("server","arrakis");o.addProperty("retaliationLevel",0);
  JsonObject home=new JsonObject();home.addProperty("worldUuid",UUID.randomUUID().toString());home.addProperty("claimRevision",1);JsonObject p=new JsonObject();p.addProperty("x",1.5);p.addProperty("y",70);p.addProperty("z",-3.5);home.add("position",p);o.add("home",home);
  JsonObject policy=new JsonObject();policy.addProperty("noticeMs",600000);policy.addProperty("durationMs",900000);policy.addProperty("baseRaiders",4);policy.addProperty("perDefender",1);policy.addProperty("maxRaiders",14);policy.addProperty("minDefendersOnline",0);o.add("policy",policy);
  if(accepted){o.addProperty("receiptKeyId",UUID.randomUUID().toString());o.addProperty("bankOrderId",UUID.randomUUID().toString());o.addProperty("acceptedAt",NOW);}
  o.addProperty("id",o.get("requestId").getAsString());JsonObject intent=new JsonObject();intent.addProperty("server","arrakis");intent.add("uuid",o.get("actorUuid"));for(String k:new String[]{"requestId","orderingClanId","targetClanId","sourceAccountId"})intent.add(k,o.get(k));o.addProperty("inputHash",ImperialRaidRequests.intentHash(intent));
  return response;
 }
 @Test void preparedCannotSpawnAndAcceptedRetainsAuthoritativeIdentity(){
  var prepared=ImperialRaidPermit.parse(response(false),"arrakis",NOW);assertThrows(IllegalStateException.class,prepared::execution);
  var paid=ImperialRaidPermit.parse(response(true),"arrakis",NOW);assertEquals(paid.id(),paid.execution().id());assertEquals(NOW+600000,paid.execution().startsAt());
 }
 @Test void changedServerExpiredQuoteAndUnknownPolicyAreRejected(){
  var q=response(false);assertThrows(IllegalArgumentException.class,()->ImperialRaidPermit.parse(q,"caladan",NOW));
  assertThrows(IllegalArgumentException.class,()->ImperialRaidPermit.parse(q,"arrakis",NOW+1001));
  q.getAsJsonObject("order").getAsJsonObject("policy").addProperty("minDefendersOnline",2);
  assertThrows(IllegalArgumentException.class,()->ImperialRaidPermit.parse(q,"arrakis",NOW));
 }
 @Test void eachRetaliationMustCarryTheExactCentralMinorUnitFee(){
  for(int level=0;level<=3;level++){var q=response(true);var o=q.getAsJsonObject("order");o.addProperty("retaliationLevel",level);o.addProperty("feeMinor",String.valueOf(2500000+500000*level));assertEquals(level,ImperialRaidPermit.parse(q,"arrakis",NOW).retaliation());
   o.addProperty("feeMinor","25000");assertThrows(IllegalArgumentException.class,()->ImperialRaidPermit.parse(q,"arrakis",NOW));}
 }
 @Test void missingReceiptAndInvalidHomeAreNotAccepted(){
  var missing=response(true);missing.getAsJsonObject("order").remove("receiptKeyId");assertThrows(RuntimeException.class,()->ImperialRaidPermit.parse(missing,"arrakis",NOW));
  JsonObject q;
  q=response(true);q.getAsJsonObject("order").getAsJsonObject("home").getAsJsonObject("position").addProperty("x",30_000_001);JsonObject invalid=q;
  assertThrows(IllegalArgumentException.class,()->ImperialRaidPermit.parse(invalid,"arrakis",NOW));
 }
 @Test void journalBindingIsDefensivelyCopied(){
  var q=response(true);var p=ImperialRaidPermit.parse(q,"arrakis",NOW);q.getAsJsonObject("order").addProperty("feeMinor","0");p.binding().addProperty("feeMinor","0");assertEquals("2500000",p.binding().get("feeMinor").getAsString());
 }
}
