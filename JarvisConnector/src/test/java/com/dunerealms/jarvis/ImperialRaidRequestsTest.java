package com.dunerealms.jarvis;
import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
class ImperialRaidRequestsTest {
 @TempDir Path dir;
 @Test void originalRequestSurvivesRestartAndCannotBeSilentlyRetargeted()throws Exception{
  Path file=dir.resolve("requests.json");UUID actor=UUID.randomUUID(),clan=UUID.randomUUID(),target=UUID.randomUUID();
  var j=new ImperialRaidRequests(file);var first=j.begin(actor,clan,target,"42","arrakis");
  var recovered=new ImperialRaidRequests(file);assertEquals(first,recovered.begin(actor,clan,target,"42","arrakis"));
  assertThrows(IllegalStateException.class,()->recovered.begin(actor,clan,UUID.randomUUID(),"42","arrakis"));
  assertThrows(IllegalStateException.class,()->recovered.begin(actor,clan,target,"43","arrakis"));
  assertThrows(IllegalStateException.class,()->recovered.complete(actor,UUID.randomUUID()));
  recovered.complete(actor,UUID.fromString(first.get("requestId").getAsString()));assertNull(new ImperialRaidRequests(file).current(actor));
 }
 @Test void uncertainAcceptanceReplaysTheExactOriginalPreflightAndEvent()throws Exception{
  Path file=dir.resolve("requests.json");var j=new ImperialRaidRequests(file);UUID actor=UUID.randomUUID(),clan=UUID.randomUUID(),target=UUID.randomUUID();
  JsonObject intent=j.begin(actor,clan,target,"42","arrakis");UUID request=UUID.fromString(intent.get("requestId").getAsString());
  JsonObject body=new JsonObject();for(String key:List.of("orderId","eventId","preflightNonce"))body.addProperty(key,UUID.randomUUID().toString());body.addProperty("inputHash","a".repeat(64));JsonObject preflight=new JsonObject();preflight.addProperty("observedAt",123);body.add("preflight",preflight);
  JsonObject original=j.acceptance(actor,request,body);body.getAsJsonObject("preflight").addProperty("observedAt",999);
  var restored=new ImperialRaidRequests(file);assertEquals(original,restored.acceptance(actor,request,body));
  assertFalse(restored.begin(actor,clan,target,"42","arrakis").has("acceptIntent"));
  body.addProperty("inputHash","b".repeat(64));assertThrows(IllegalStateException.class,()->restored.acceptance(actor,request,body));
 }
 @Test void onlyMatchedDefinitiveUnpaidResponseCanUnlockTheOriginalIntent()throws Exception{
  var j=new ImperialRaidRequests(dir.resolve("requests.json"));UUID actor=UUID.randomUUID();var intent=j.begin(actor,UUID.randomUUID(),UUID.randomUUID(),"42","arrakis");
  JsonObject result=new JsonObject();result.addProperty("ok",true);result.addProperty("schema",1);assertFalse(j.definitive(actor,result));
  result.addProperty("orderId",intent.get("requestId").getAsString());result.addProperty("requestId",intent.get("requestId").getAsString());result.addProperty("inputHash",ImperialRaidRequests.intentHash(intent));result.addProperty("state","accepted");result.addProperty("definitive",true);result.addProperty("charged",true);
  assertFalse(j.definitive(actor,result));result.addProperty("state","cancelled");result.addProperty("charged","false");assertFalse(j.definitive(actor,result));
  result.addProperty("charged",false);result.addProperty("inputHash","0".repeat(64));assertFalse(j.definitive(actor,result));assertNotNull(j.current(actor));
  result.addProperty("inputHash",ImperialRaidRequests.intentHash(intent));assertTrue(j.definitive(actor,result));assertNull(j.current(actor));
 }
}
