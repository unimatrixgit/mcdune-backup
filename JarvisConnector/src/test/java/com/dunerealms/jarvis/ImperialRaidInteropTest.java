package com.dunerealms.jarvis;
import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/** Synthetic cross-language bridge fixture. No HTTP, server, account or payment is used. */
class ImperialRaidInteropTest {
 @TempDir Path dir;
 @Test void exportActualNativeIntentsAndOutboxForTheCentralStrictValidator()throws Exception{
  JsonObject response=ImperialRaidPermitTest.response(false),order=response.getAsJsonObject("order");
  UUID actor=UUID.fromString(order.get("actorUuid").getAsString()),clan=UUID.fromString(order.get("orderingClanId").getAsString()),target=UUID.fromString(order.get("targetClanId").getAsString());
  var requests=new ImperialRaidRequests(dir.resolve("requests.json"));JsonObject prepare=requests.begin(actor,clan,target,"42","arrakis");UUID id=UUID.fromString(prepare.get("requestId").getAsString());
  order.addProperty("id",id.toString());order.addProperty("requestId",id.toString());order.addProperty("inputHash",ImperialRaidRequests.intentHash(prepare));
  var permit=ImperialRaidPermit.parse(response,"arrakis",1_000_000);assertThrows(IllegalStateException.class,permit::execution);
  JsonArray payloads=new JsonArray();payloads.add(prepare);payloads.add(requests.query(actor,false));payloads.add(requests.query(actor,true));
  JsonObject accept=new JsonObject();accept.addProperty("action","accept");accept.addProperty("server","arrakis");accept.addProperty("orderId",id.toString());accept.addProperty("eventId",ImperialRaidDelivery.id(id,"accept").toString());accept.addProperty("inputHash",permit.inputHash());accept.addProperty("preflightNonce",permit.nonce().toString());
  JsonObject preflight=new JsonObject();preflight.addProperty("worldUuid",permit.world().toString());preflight.add("position",order.getAsJsonObject("home").getAsJsonObject("position").deepCopy());preflight.addProperty("claimRevision",permit.claimRevision());preflight.addProperty("defendersOnline",0);preflight.addProperty("spawnable",true);preflight.addProperty("protected",false);preflight.addProperty("observedAt",1_000_000);accept.add("preflight",preflight);
  payloads.add(requests.acceptance(actor,id,accept));
  var journal=new ImperialRaidJournal(dir.resolve("raids.json"),()->1_000_000L);journal.accept(id,order);journal.unit(id,UUID.randomUUID());journal.start(id,1_600_000);journal.terminal(id,ImperialRaidResolution.Outcome.FAILURE,1_600_001,900_000);
  for(var event:ImperialRaidDelivery.events(journal.get(id))){JsonObject q=event.body();q.addProperty("server","arrakis");payloads.add(q);}
  JsonObject fixture=new JsonObject();fixture.addProperty("synthetic",true);fixture.addProperty("intentHash",permit.inputHash());fixture.add("requests",payloads);
  Path file=Path.of("build/test-fixtures/imperial-raids-native.json");Files.createDirectories(file.getParent());Files.writeString(file,new GsonBuilder().setPrettyPrinting().create().toJson(fixture));
 }
}
