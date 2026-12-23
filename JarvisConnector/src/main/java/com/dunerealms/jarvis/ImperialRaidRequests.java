package com.dunerealms.jarvis;
import com.google.gson.*;
import java.io.IOException;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.nio.channels.FileChannel;
import java.nio.ByteBuffer;
import java.util.*;

/** Durable client intent IDs, not payments. An uncertain request is never replaced by another UUID. */
final class ImperialRaidRequests {
 private final Path file;private final Map<UUID,JsonObject> pending=new HashMap<>();
 ImperialRaidRequests(Path file)throws IOException{
  this.file=file;if(Files.exists(file)){
   if(Files.isSymbolicLink(file)||Files.size(file)>1_000_000)throw new IOException("Invalid raid requests");
   try{JsonObject root=JsonParser.parseString(Files.readString(file)).getAsJsonObject();for(var e:root.entrySet()){UUID actor=UUID.fromString(e.getKey());JsonObject request=e.getValue().getAsJsonObject();UUID.fromString(request.get("requestId").getAsString());if(!actor.toString().equals(request.get("uuid").getAsString()))throw new IllegalArgumentException();pending.put(actor,request.deepCopy());}}
   catch(RuntimeException invalid){throw new IOException("Invalid raid requests",invalid);}
  }
 }
 synchronized JsonObject begin(UUID actor,UUID ordering,UUID target,String account,String server)throws IOException{
  JsonObject previous=pending.get(actor);
  if(previous!=null){if(!previous.get("orderingClanId").getAsString().equals(ordering.toString())||!previous.get("targetClanId").getAsString().equals(target.toString())||!previous.get("sourceAccountId").getAsString().equals(account)||!previous.get("server").getAsString().equals(server))throw new IllegalStateException("Resolve the existing raid reference before starting a different order");return preparePayload(previous);}
  JsonObject request=new JsonObject();request.addProperty("action","prepare");request.addProperty("uuid",actor.toString());request.addProperty("requestId",UUID.randomUUID().toString());request.addProperty("orderingClanId",ordering.toString());request.addProperty("targetClanId",target.toString());request.addProperty("sourceAccountId",account);request.addProperty("server",server);
  Map<UUID,JsonObject> updated=new HashMap<>(pending);updated.put(actor,request);save(updated);pending.put(actor,request.deepCopy());return request;
 }
 synchronized void complete(UUID actor,UUID requestId)throws IOException{
  JsonObject current=pending.get(actor);if(current==null)return;if(!current.get("requestId").getAsString().equals(requestId.toString()))throw new IllegalStateException("Raid request reference mismatch");
  Map<UUID,JsonObject> updated=new HashMap<>(pending);updated.remove(actor);save(updated);pending.remove(actor);
 }
 synchronized JsonObject current(UUID actor){JsonObject p=pending.get(actor);return p==null?null:p.deepCopy();}
 static String intentHash(JsonObject intent){
  JsonArray array=new JsonArray();for(String key:List.of("server","uuid","requestId","orderingClanId","targetClanId","sourceAccountId"))array.add(intent.get(key).getAsString());
  try{return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(array.toString().getBytes(StandardCharsets.UTF_8)));}catch(java.security.NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
 }
 synchronized JsonObject query(UUID actor,boolean cancel){JsonObject current=pending.get(actor);if(current==null)return null;JsonObject q=preparePayload(current);q.addProperty("action",cancel?"cancel_prepared":"status");return q;}
 synchronized boolean definitive(UUID actor,JsonObject response)throws IOException{
  JsonObject current=pending.get(actor);if(current==null)return false;
  try{
   for(String key:List.of("ok","definitive","charged"))if(!response.get(key).isJsonPrimitive()||!response.getAsJsonPrimitive(key).isBoolean())return false;
   if(!response.get("ok").getAsBoolean()||response.get("schema").getAsInt()!=1||!response.get("definitive").getAsBoolean()||response.get("charged").getAsBoolean()||!Set.of("cancelled","rejected","expired").contains(response.get("state").getAsString()))return false;
   String id=current.get("requestId").getAsString();if(!id.equals(response.get("orderId").getAsString())||!id.equals(response.get("requestId").getAsString())||!intentHash(current).equals(response.get("inputHash").getAsString()))return false;
   complete(actor,UUID.fromString(id));return true;
  }catch(RuntimeException invalid){return false;}
 }
 private static JsonObject preparePayload(JsonObject stored){JsonObject q=stored.deepCopy();q.remove("acceptIntent");return q;}
 synchronized JsonObject acceptance(UUID actor,UUID requestId,JsonObject body)throws IOException{
  JsonObject current=pending.get(actor);if(current==null||!requestId.toString().equals(current.get("requestId").getAsString()))throw new IllegalStateException("No matching pending raid intent");
  if(current.has("acceptIntent")){
   JsonObject previous=current.getAsJsonObject("acceptIntent");
   for(String field:List.of("orderId","eventId","inputHash","preflightNonce"))if(!previous.get(field).equals(body.get(field)))throw new IllegalStateException("Raid acceptance reference changed");
   return previous.deepCopy(); // Preserve original preflight timestamp and payload on an uncertain retry.
  }
  JsonObject updated=current.deepCopy();updated.add("acceptIntent",body.deepCopy());Map<UUID,JsonObject> rows=new HashMap<>(pending);rows.put(actor,updated);save(rows);pending.put(actor,updated);return body.deepCopy();
 }
 private void save(Map<UUID,JsonObject> rows)throws IOException{
  JsonObject root=new JsonObject();rows.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e->root.add(e.getKey().toString(),e.getValue()));
  Files.createDirectories(file.toAbsolutePath().getParent());Path temp=file.resolveSibling(file.getFileName()+".tmp");if(Files.isSymbolicLink(file)||Files.isSymbolicLink(temp))throw new IOException("Unsafe raid request path");
  try{try(FileChannel channel=FileChannel.open(temp,StandardOpenOption.CREATE,StandardOpenOption.TRUNCATE_EXISTING,StandardOpenOption.WRITE)){
   try{Files.setPosixFilePermissions(temp,java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));}catch(UnsupportedOperationException ignored){}
   ByteBuffer bytes=ByteBuffer.wrap(root.toString().getBytes(StandardCharsets.UTF_8));while(bytes.hasRemaining())channel.write(bytes);channel.force(true);
  }Files.move(temp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}finally{Files.deleteIfExists(temp);}
 }
}
