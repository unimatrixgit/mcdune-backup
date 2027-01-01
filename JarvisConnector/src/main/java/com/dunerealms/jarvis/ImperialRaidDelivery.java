package com.dunerealms.jarvis;
import com.google.gson.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Pure native outbox projection; timestamps and identities always come from durable receipts. */
final class ImperialRaidDelivery {
 record Event(UUID id,String expectedState,boolean terminal,JsonObject body){
  Event{body=body.deepCopy();}@Override public JsonObject body(){return body.deepCopy();}
 }
 static UUID id(UUID order,String kind){return UUID.nameUUIDFromBytes(("imperial-raid:"+order+":"+kind).getBytes(StandardCharsets.UTF_8));}
 private static Event ack(ImperialRaidJournal.Entry entry,String phase,long time){
  UUID event=id(entry.id(),phase);JsonObject q=new JsonObject();q.addProperty("action","ack");q.addProperty("orderId",entry.id().toString());q.addProperty("eventId",event.toString());q.addProperty("phase",phase);q.addProperty("occurredAt",time);return new Event(event,phase,false,q);
 }
 static List<Event> events(ImperialRaidJournal.Entry entry){
  if(entry.phase()==ImperialRaidJournal.Phase.ACKNOWLEDGED)return List.of();
  List<Event> events=new ArrayList<>();
  if(entry.phase()!=ImperialRaidJournal.Phase.TERMINAL||entry.startedAt()>0)events.add(ack(entry,"warning",entry.warningAt()));
  if(entry.startedAt()>0)events.add(ack(entry,"started",entry.startedAt()));
  if(entry.phase()==ImperialRaidJournal.Phase.TERMINAL){
   JsonObject q=new JsonObject();q.addProperty("action","outcome");q.addProperty("orderId",entry.id().toString());q.addProperty("eventId",entry.eventId().toString());
   q.addProperty("outcome",switch(entry.outcome()){case SUCCESS->"survived";case FAILURE->"commander_defeated";case CANCELLED->"cancelled";case INTERRUPTED->"interrupted";case SPAWN_FAILED->"spawn_failed";});
   q.addProperty("startedAt",entry.startedAt());q.addProperty("occurredAt",entry.occurredAt());q.addProperty("activeMillis",entry.startedAt()==0?0:Math.max(0,Math.min(900_000,entry.occurredAt()-entry.startedAt())));
   events.add(new Event(entry.eventId(),switch(entry.outcome()){case SUCCESS->"completed";case FAILURE->"failed";default->"neutral";},true,q));
  }return List.copyOf(events);
 }
 @FunctionalInterface interface Attempt<T>{void run(T entry)throws Exception;}
 static <T> List<Exception> independently(Collection<T> entries,Attempt<T> delivery){
  List<Exception> failures=new ArrayList<>();for(T entry:entries)try{delivery.run(entry);}catch(Exception failure){failures.add(failure);}return List.copyOf(failures);
 }
}
