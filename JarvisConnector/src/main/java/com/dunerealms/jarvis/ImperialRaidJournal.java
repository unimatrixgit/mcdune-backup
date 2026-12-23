package com.dunerealms.jarvis;

import com.google.gson.*;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.*;

/** Write-ahead native execution receipts. This journal never authorises or charges an order. */
final class ImperialRaidJournal {
 enum Phase { ACCEPTED, STARTED, TERMINAL, ACKNOWLEDGED }
 record Entry(UUID id,JsonObject permit,Phase phase,long warningAt,long startedAt,long occurredAt,
              ImperialRaidResolution.Outcome outcome,Set<UUID> units,Set<UUID> paidDeaths){
  Entry { permit=permit.deepCopy();units=Set.copyOf(units);paidDeaths=Set.copyOf(paidDeaths); }
  @Override public JsonObject permit(){return permit.deepCopy();}
  UUID eventId(){return UUID.nameUUIDFromBytes(("imperial-raid:"+id+":"+(phase==Phase.ACKNOWLEDGED?Phase.TERMINAL:phase)).getBytes(StandardCharsets.UTF_8));}
 }
 private final Path path;
 private final java.util.function.LongSupplier clock;
 private final LinkedHashMap<UUID,Entry> entries=new LinkedHashMap<>();
 ImperialRaidJournal(Path path)throws IOException{
  this(path,System::currentTimeMillis);
 }
 ImperialRaidJournal(Path path,java.util.function.LongSupplier clock)throws IOException{
  this.path=path;this.clock=clock;
  if(Files.exists(path)){
   if(Files.isSymbolicLink(path)||Files.size(path)>8_000_000)throw new IOException("Invalid raid journal");
   try{
    JsonObject root=JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    if(root.get("schema").getAsInt()!=1)throw new IllegalArgumentException();
    for(JsonElement element:root.getAsJsonArray("entries")){
     JsonObject row=element.getAsJsonObject();UUID id=UUID.fromString(row.get("id").getAsString());
     Phase phase=Phase.valueOf(row.get("phase").getAsString());
     long started=row.get("startedAt").getAsLong(),occurred=row.get("occurredAt").getAsLong();
     var outcome=row.has("outcome")?ImperialRaidResolution.Outcome.valueOf(row.get("outcome").getAsString()):null;
     if(started<0||occurred<0||(phase==Phase.TERMINAL||phase==Phase.ACKNOWLEDGED)!=(outcome!=null))throw new IllegalArgumentException();
     Entry entry=new Entry(id,row.getAsJsonObject("permit"),phase,row.has("warningAt")?row.get("warningAt").getAsLong():occurred,started,occurred,outcome,ids(row,"units"),ids(row,"paidDeaths"));
     if(entries.putIfAbsent(id,entry)!=null)throw new IllegalArgumentException();
    }
   }catch(RuntimeException invalid){throw new IOException("Invalid raid journal",invalid);}
  }
 }
 private static Set<UUID> ids(JsonObject row,String key){
  Set<UUID> out=new HashSet<>();for(JsonElement e:row.getAsJsonArray(key))if(!out.add(UUID.fromString(e.getAsString())))throw new IllegalArgumentException();return out;
 }
 synchronized List<Entry> entries(){return List.copyOf(entries.values());}
 synchronized Entry get(UUID id){return entries.get(id);}
 synchronized Entry accept(UUID id,JsonObject verifiedPermit)throws IOException{
  Objects.requireNonNull(id);Objects.requireNonNull(verifiedPermit);
  Entry previous=entries.get(id);
  if(previous!=null){if(!previous.permit().equals(verifiedPermit))throw new IllegalStateException("Raid receipt changed");return previous;}
  if(entries.size()>=10_000)throw new IOException("Raid journal requires archival");
  return persist(new Entry(id,verifiedPermit,Phase.ACCEPTED,clock.getAsLong(),0,0,null,Set.of(),Set.of()));
 }
 /** Persist each entity identity before it can be rewarded. */
 synchronized Entry unit(UUID id,UUID unit)throws IOException{
  Entry e=required(id);if(e.phase()!=Phase.ACCEPTED)throw new IllegalStateException("Raid party is already fixed");
  Set<UUID> units=new HashSet<>(e.units());units.add(unit);
  if(units.size()>14)throw new IllegalStateException("Raid party exceeds its accepted policy");
  return persist(new Entry(e.id(),e.permit(),e.phase(),e.warningAt(),e.startedAt(),e.occurredAt(),e.outcome(),units,e.paidDeaths()));
 }
 synchronized Entry start(UUID id,long now)throws IOException{
  Entry e=required(id);if(e.phase()==Phase.STARTED)return e;
  if(e.phase()!=Phase.ACCEPTED||e.units().isEmpty()||now<=0)throw new IllegalStateException("Party must exist before starting");
  return persist(new Entry(id,e.permit(),Phase.STARTED,e.warningAt(),now,now,null,e.units(),e.paidDeaths()));
 }
 synchronized Entry terminal(UUID id,ImperialRaidResolution.Outcome outcome,long now,long duration)throws IOException{
  Entry e=required(id);Objects.requireNonNull(outcome);
  if(e.outcome()!=null)return e;
  if(now<0||duration<=0)throw new IllegalArgumentException("Invalid raid clock");
  if(outcome==ImperialRaidResolution.Outcome.SUCCESS&&(e.phase()!=Phase.STARTED||now-e.startedAt()<duration))throw new IllegalStateException("Raid duration incomplete");
  if(outcome==ImperialRaidResolution.Outcome.FAILURE&&e.phase()!=Phase.STARTED)throw new IllegalStateException("Raid never started");
  return persist(new Entry(id,e.permit(),Phase.TERMINAL,e.warningAt(),e.startedAt(),now,outcome,e.units(),e.paidDeaths()));
 }
 /** Mark before native drops: a crash can lose a drop, but cannot duplicate one. */
 synchronized boolean claimDeath(UUID id,UUID unit)throws IOException{
  Entry e=required(id);
  if(!(e.phase()==Phase.STARTED||(e.phase()==Phase.TERMINAL||e.phase()==Phase.ACKNOWLEDGED)&&e.outcome()==ImperialRaidResolution.Outcome.FAILURE)||!e.units().contains(unit)||e.paidDeaths().contains(unit))return false;
  Set<UUID> paid=new HashSet<>(e.paidDeaths());paid.add(unit);
  persist(new Entry(id,e.permit(),e.phase(),e.warningAt(),e.startedAt(),e.occurredAt(),e.outcome(),e.units(),paid));return true;
 }
 /** Persist commander result and its loot claim in one write before any native drops. */
 synchronized boolean commanderDeath(UUID id,UUID unit,long now,long duration)throws IOException{
  Entry e=required(id);if(e.phase()!=Phase.STARTED||!e.units().contains(unit)||e.paidDeaths().contains(unit))return false;
  if(now<e.startedAt()||duration<=0)throw new IllegalArgumentException("Invalid raid death clock");
  Set<UUID> paid=new HashSet<>(e.paidDeaths());paid.add(unit);
  var outcome=now-e.startedAt()>=duration?ImperialRaidResolution.Outcome.SUCCESS:ImperialRaidResolution.Outcome.FAILURE;
  persist(new Entry(id,e.permit(),Phase.TERMINAL,e.warningAt(),e.startedAt(),now,outcome,e.units(),paid));return true;
 }
 synchronized Entry acknowledge(UUID id,UUID expectedEvent)throws IOException{
  Entry e=required(id);if(e.phase()==Phase.ACKNOWLEDGED){if(!e.eventId().equals(expectedEvent))throw new IllegalStateException("Terminal acknowledgement mismatch");return e;}
  if(e.phase()!=Phase.TERMINAL||!e.eventId().equals(expectedEvent))throw new IllegalStateException("Terminal acknowledgement mismatch");
  return persist(new Entry(id,e.permit(),Phase.ACKNOWLEDGED,e.warningAt(),e.startedAt(),e.occurredAt(),e.outcome(),e.units(),e.paidDeaths()));
 }
 private Entry required(UUID id){Entry e=entries.get(id);if(e==null)throw new IllegalStateException("No accepted raid receipt");return e;}
 private Entry persist(Entry next)throws IOException{
  LinkedHashMap<UUID,Entry> updated=new LinkedHashMap<>(entries);updated.put(next.id(),next);
  JsonObject root=new JsonObject();root.addProperty("schema",1);JsonArray rows=new JsonArray();
  for(Entry e:updated.values()){
   JsonObject row=new JsonObject();row.addProperty("id",e.id().toString());row.add("permit",e.permit());row.addProperty("phase",e.phase().name());
   row.addProperty("warningAt",e.warningAt());row.addProperty("startedAt",e.startedAt());row.addProperty("occurredAt",e.occurredAt());if(e.outcome()!=null)row.addProperty("outcome",e.outcome().name());
   JsonArray units=new JsonArray();e.units().stream().sorted().forEach(u->units.add(u.toString()));row.add("units",units);
   JsonArray paid=new JsonArray();e.paidDeaths().stream().sorted().forEach(u->paid.add(u.toString()));row.add("paidDeaths",paid);rows.add(row);
  }root.add("entries",rows);
  Files.createDirectories(path.toAbsolutePath().getParent());Path tmp=path.resolveSibling(path.getFileName()+".tmp");
  if(Files.isSymbolicLink(path)||Files.isSymbolicLink(tmp))throw new IOException("Unsafe raid journal path");
  try{
   byte[] bytes=root.toString().getBytes(StandardCharsets.UTF_8);
   try(FileChannel channel=FileChannel.open(tmp,StandardOpenOption.CREATE,StandardOpenOption.TRUNCATE_EXISTING,StandardOpenOption.WRITE)){
    try{Files.setPosixFilePermissions(tmp,PosixFilePermissions.fromString("rw-------"));}catch(UnsupportedOperationException ignored){}
    ByteBuffer buffer=ByteBuffer.wrap(bytes);while(buffer.hasRemaining())channel.write(buffer);channel.force(true);
   }
   Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
   entries.clear();entries.putAll(updated);return next;
  }finally{Files.deleteIfExists(tmp);}
 }
}
