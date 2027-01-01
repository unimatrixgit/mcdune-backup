package com.dunerealms.jarvis;
import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ImperialRaidDeliveryTest {
 @TempDir Path dir;
 @Test void immediateCommanderDeathStillDeliversActualStartBeforeOutcomeAcrossRestart()throws Exception{
  Path file=dir.resolve("raids.json");var j=new ImperialRaidJournal(file);UUID id=UUID.randomUUID();j.accept(id,new JsonObject());j.unit(id,UUID.randomUUID());j.start(id,1000);j.terminal(id,ImperialRaidResolution.Outcome.FAILURE,1001,900000);
  var events=ImperialRaidDelivery.events(new ImperialRaidJournal(file).get(id));
  assertEquals(List.of("warning","started","failed"),events.stream().map(ImperialRaidDelivery.Event::expectedState).toList());
  assertEquals(1000,events.get(1).body().get("occurredAt").getAsLong());assertEquals(1,events.get(2).body().get("activeMillis").getAsLong());
  assertEquals(events,ImperialRaidDelivery.events(new ImperialRaidJournal(file).get(id)));
 }
 @Test void prestartInterruptionHasNoFabricatedStartAndGenericSuccessCannotClearReceipt()throws Exception{
  var j=new ImperialRaidJournal(dir.resolve("raids.json"));UUID order=UUID.randomUUID();j.accept(order,new JsonObject());j.terminal(order,ImperialRaidResolution.Outcome.INTERRUPTED,2000,900000);
  var events=ImperialRaidDelivery.events(j.get(order));assertEquals(1,events.size());assertEquals("neutral",events.getFirst().expectedState());assertEquals(0,events.getFirst().body().get("startedAt").getAsLong());
  UUID event=events.getFirst().id();JsonObject response=new JsonObject();response.addProperty("ok",true);
  assertThrows(IllegalStateException.class,()->ImperialRaidWorker.verifyAck(response,order,event,"neutral"));
  response.addProperty("orderId",order.toString());response.addProperty("eventId",event.toString());response.addProperty("state","completed");
  assertThrows(IllegalStateException.class,()->ImperialRaidWorker.verifyAck(response,order,event,"neutral"));
  response.addProperty("state","neutral");assertDoesNotThrow(()->ImperialRaidWorker.verifyAck(response,order,event,"neutral"));
 }
 @Test void twentyBlockedRecordsDoNotStarveTheNextDelivery(){
  List<Integer> entries=java.util.stream.IntStream.range(0,21).boxed().toList();List<Integer> delivered=new ArrayList<>();
  var failures=ImperialRaidDelivery.independently(entries,index->{if(index<20)throw new java.io.IOException("blocked");delivered.add(index);});
  assertEquals(20,failures.size());assertEquals(List.of(20),delivered);
 }
}
