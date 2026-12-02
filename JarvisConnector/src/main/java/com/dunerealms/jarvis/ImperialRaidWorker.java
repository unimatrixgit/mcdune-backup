package com.dunerealms.jarvis;
import com.google.gson.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/** Existing bridge + native projection. All debits/authority/war/quest rules remain central. */
final class ImperialRaidWorker implements AutoCloseable {
 private final JavaPlugin plugin;private final SharedGameApi api;private final String server;private final ImperialRaid raid;
 private final ImperialRaidRequests requests;private final AtomicBoolean busy=new AtomicBoolean();private final Set<UUID> ordering=java.util.concurrent.ConcurrentHashMap.newKeySet(),acknowledged=java.util.concurrent.ConcurrentHashMap.newKeySet();
 private final BukkitTask poll;private volatile boolean closed;private String lastError="";private final long bootAt=System.currentTimeMillis();
 ImperialRaidWorker(JavaPlugin plugin,SharedGameApi api,String server,Consumer<ItemStack> stamp,ClanDirectory clans)throws Exception{
  this.plugin=plugin;this.api=api;this.server=server;if(server.equals("lobby"))throw new IllegalArgumentException("Travel to a planet to order a raid");
  requests=new ImperialRaidRequests(plugin.getDataFolder().toPath().resolve("imperial-raid-requests.json"));
  raid=new ImperialRaid(plugin,stamp,clans);raid.orderRequests(this::order);raid.pendingRequests(this::resolve);
  poll=Bukkit.getScheduler().runTaskTimerAsynchronously(plugin,this::refresh,40,100);
 }
 private static UUID event(UUID order,String kind){return UUID.nameUUIDFromBytes(("imperial-raid:"+order+":"+kind).getBytes(StandardCharsets.UTF_8));}
 private JsonObject base(String action){JsonObject q=new JsonObject();q.addProperty("action",action);q.addProperty("server",server);return q;}
 private JsonObject call(JsonObject q)throws Exception{
  JsonObject result=api.imperialRaids(q);
  if(result.has("rejectedStatus"))throw new IllegalStateException(result.has("message")?result.get("message").getAsString():"The raid request was rejected");
  if(!result.has("ok")||!result.get("ok").getAsBoolean()||!result.has("schema")||result.get("schema").getAsInt()!=1)throw new IllegalStateException("Invalid raid service response");
  return result;
 }
 private void main(Runnable work){if(!closed&&plugin.isEnabled())Bukkit.getScheduler().runTask(plugin,()->{if(!closed&&plugin.isEnabled())work.run();});}
 private void message(UUID player,String message){main(()->{Player p=Bukkit.getPlayer(player);if(p!=null&&p.isOnline())p.sendMessage(message);});}
 private void warn(Exception failure){String key=failure.getClass().getSimpleName();if(!key.equals(lastError)){lastError=key;plugin.getLogger().warning("Imperial raid bridge unavailable: "+key+"; durable references retained");}}
 private void order(Player player,String argument){
  UUID actor=player.getUniqueId();if(!ordering.add(actor)){player.sendMessage("Your existing raid request is being checked. No second order was started.");return;}
  try{
   String targetText=argument,account=null;int option=argument.lastIndexOf(" --account ");
   if(option>=0){targetText=argument.substring(0,option);account=argument.substring(option+11).trim();if(!account.matches("[0-9]{1,20}"))throw new IllegalArgumentException("Use --account followed by a listed clan account ID");}
   UUID orderingClan=raid.clanOf(player),target=raid.clanNamed(targetText.trim());
   if(orderingClan==null||target==null)throw new IllegalArgumentException("Choose your current clan and an existing target clan");
   String explicitAccount=account;UUID originalWorld=player.getWorld().getUID();
   Bukkit.getScheduler().runTaskAsynchronously(plugin,()->prepare(actor,orderingClan,target,explicitAccount,originalWorld));
  }catch(Exception invalid){ordering.remove(actor);player.sendMessage(invalid.getMessage()==null?"The native clan registry is unavailable":invalid.getMessage());}
 }
 private void prepare(UUID actor,UUID orderingClan,UUID target,String explicitAccount,UUID originalWorld){
  try{
   JsonObject query=base("context");query.addProperty("uuid",actor.toString());query.addProperty("orderingClanId",orderingClan.toString());query.addProperty("targetClanId",target.toString());
   JsonObject context=call(query).getAsJsonObject("context");
   if(context==null||!actor.toString().equals(context.get("actorUuid").getAsString())||!orderingClan.toString().equals(context.get("orderingClanId").getAsString())||!target.toString().equals(context.get("targetClanId").getAsString())||!server.equals(context.get("server").getAsString()))throw new IllegalStateException("Raid context changed");
   String chosen=explicitAccount;JsonObject previous=requests.current(actor);
   if(chosen==null&&previous!=null&&previous.get("orderingClanId").getAsString().equals(orderingClan.toString())&&previous.get("targetClanId").getAsString().equals(target.toString()))chosen=previous.get("sourceAccountId").getAsString();
   if(chosen==null&&context.getAsJsonArray("accounts").size()==1&&context.has("uniqueSourceAccountId")&&!context.get("uniqueSourceAccountId").isJsonNull())chosen=context.get("uniqueSourceAccountId").getAsString();
   Set<String> eligible=new HashSet<>();for(JsonElement row:context.getAsJsonArray("accounts"))eligible.add(row.getAsJsonObject().get("id").getAsString());
   if(eligible.isEmpty())throw new IllegalStateException("No currently eligible clan debit account is available");
   if(chosen==null){
    message(actor,"Choose a clan funding account with /clanraid order <clan> --account <ID>. No payment has been made.");
    for(JsonElement row:context.getAsJsonArray("accounts")){JsonObject a=row.getAsJsonObject();message(actor,a.get("id").getAsString()+" — "+a.get("name").getAsString());}
    ordering.remove(actor);return;
   }
   if(!eligible.contains(chosen))throw new IllegalStateException("Choose a currently eligible clan account; personal accounts are not accepted");
   JsonObject intent=requests.begin(actor,orderingClan,target,chosen,server);
   JsonObject prepared=call(intent);if(requests.definitive(actor,prepared)){message(actor,prepared.has("message")?prepared.get("message").getAsString():"The unpaid raid order is closed. No charge was made.");ordering.remove(actor);return;}
   ImperialRaidPermit permit=ImperialRaidPermit.parse(prepared,server,System.currentTimeMillis());
   if(!permit.actor().equals(actor)||!permit.requestId().toString().equals(intent.get("requestId").getAsString())||!permit.orderingClan().equals(orderingClan)||!permit.targetClan().equals(target)||!permit.sourceAccountId().equals(chosen))throw new IllegalStateException("Raid preparation identity changed");
   if(permit.accepted()){install(permit,actor);ordering.remove(actor);return;}
   main(()->{
    try{Player online=Bukkit.getPlayer(actor);if(online==null||!online.isOnline()||!online.getWorld().getUID().equals(originalWorld)||!originalWorld.equals(permit.world()))throw new IllegalStateException("Travel to the target's home world before ordering; no payment was accepted");
     JsonObject preflight=raid.preflightEvidence(permit);
     Bukkit.getScheduler().runTaskAsynchronously(plugin,()->accept(permit,preflight,actor));
    }catch(Exception unavailable){ordering.remove(actor);message(actor,unavailable.getMessage());}
   });
  }catch(Exception failure){ordering.remove(actor);message(actor,"Raid request not completed: "+safe(failure)+". Use /clanraid pending to check the original reference.");warn(failure);}
 }
 private void resolve(Player player,boolean cancel){
  UUID actor=player.getUniqueId();if(!ordering.add(actor)){player.sendMessage("Your current raid request is still being checked.");return;}
  JsonObject q=requests.query(actor,cancel);if(q==null){ordering.remove(actor);player.sendMessage("No unresolved raid order is recorded here.");return;}
  Bukkit.getScheduler().runTaskAsynchronously(plugin,()->{
   try{JsonObject response=call(q);
    if(requests.definitive(actor,response)){message(actor,"The original unpaid raid order is "+response.get("state").getAsString()+". You may start a new order.");return;}
    if(response.has("state")&&Set.of("accepted","prepared").contains(response.get("state").getAsString())){
     ImperialRaidPermit permit=ImperialRaidPermit.parse(response,server,System.currentTimeMillis());
     if(!permit.actor().equals(actor)||!permit.requestId().toString().equals(q.get("requestId").getAsString())||!permit.inputHash().equals(ImperialRaidRequests.intentHash(q)))throw new IllegalStateException("Original raid intent changed");
     if(permit.accepted())install(permit,actor);else message(actor,"The original raid is unpaid. Retry that same order or use /clanraid cancel-order.");
    }else message(actor,"The raid status is unresolved. Its original reference remains protected.");
   }catch(Exception failure){warn(failure);message(actor,"The original raid reference is retained. No new order was submitted.");}finally{ordering.remove(actor);}
  });
 }
 private static String safe(Exception e){return e instanceof IllegalArgumentException||e instanceof IllegalStateException?Objects.toString(e.getMessage(),"Service unavailable"):"Service unavailable";}
 private void accept(ImperialRaidPermit prepared,JsonObject preflight,UUID actor){
  try{
   JsonObject q=base("accept");q.addProperty("orderId",prepared.id().toString());q.addProperty("eventId",event(prepared.id(),"accept").toString());q.addProperty("inputHash",prepared.inputHash());q.addProperty("preflightNonce",prepared.nonce().toString());q.add("preflight",preflight);
   q=requests.acceptance(actor,prepared.requestId(),q);
   ImperialRaidPermit accepted=ImperialRaidPermit.parse(call(q),server,System.currentTimeMillis());
   if(!accepted.accepted()||!accepted.id().equals(prepared.id())||!accepted.inputHash().equals(prepared.inputHash())||!accepted.nonce().equals(prepared.nonce()))throw new IllegalStateException("Accepted receipt binding changed");
   install(accepted,actor);
  }catch(Exception failure){message(actor,"Raid acceptance is unresolved. Retry the same order; its original reference is retained.");warn(failure);}
  finally{ordering.remove(actor);}
 }
 private void install(ImperialRaidPermit permit,UUID notify){
  main(()->{try{
   if(raid.journal().get(permit.id())==null&&permit.acceptedAt()<bootAt){raid.journal().accept(permit.id(),permit.binding());raid.journal().terminal(permit.id(),ImperialRaidResolution.Outcome.INTERRUPTED,System.currentTimeMillis(),permit.durationMs());}
   else raid.accepted(permit.execution(),permit.binding());
   if(notify!=null){Player p=Bukkit.getPlayer(notify);if(p!=null&&p.isOnline())p.sendMessage(raid.journal().get(permit.id()).outcome()!=null?"The raid could not be staged safely; its original receipt is queued for resolution. Reference "+permit.id():"Imperial raid accepted: "+String.format(java.util.Locale.ROOT,"%,.2f",permit.feeMinor()/100.0)+" DM from the clan account. Reference "+permit.id());}
  }catch(Exception failure){warn(failure);message(permit.actor(),"The paid raid receipt is queued for safe recovery; do not create another order.");}});
 }
 private void refresh(){
  if(closed||!busy.compareAndSet(false,true))return;boolean healthy=true;
  try{
   try{
    JsonObject response=call(base("poll"));JsonArray orders=response.getAsJsonArray("orders");if(orders==null||orders.size()>100)throw new IllegalStateException("Invalid raid order batch");
    for(JsonElement row:orders)try{
     JsonObject wrapped=new JsonObject();wrapped.addProperty("ok",true);wrapped.addProperty("schema",1);wrapped.addProperty("state","accepted");wrapped.add("order",row);
     ImperialRaidPermit permit=ImperialRaidPermit.parse(wrapped,server,System.currentTimeMillis());install(permit,null);
    }catch(Exception invalid){healthy=false;warn(invalid);}
   }catch(Exception failure){healthy=false;warn(failure);}
   // Polling failure or one rejected record must never starve another durable outcome.
   var failures=ImperialRaidDelivery.independently(raid.journal().entries(),this::flush);
   if(!failures.isEmpty())healthy=false;for(Exception failure:failures)warn(failure);
   if(healthy)lastError="";
  }finally{busy.set(false);}
 }
 private void flush(ImperialRaidJournal.Entry entry)throws Exception{
  if(entry.phase()==ImperialRaidJournal.Phase.ACKNOWLEDGED){completeIntent(entry);return;}
  for(var delivery:ImperialRaidDelivery.events(entry)){
   if(!delivery.terminal()&&acknowledged.contains(delivery.id()))continue;
   JsonObject q=delivery.body();q.addProperty("server",server);
   verifyAck(call(q),entry.id(),delivery.id(),delivery.expectedState());
   if(delivery.terminal()){raid.journal().acknowledge(entry.id(),delivery.id());completeIntent(entry);}
   else acknowledged.add(delivery.id());
  }
 }
 private void completeIntent(ImperialRaidJournal.Entry entry)throws java.io.IOException{
  JsonObject p=entry.permit();UUID actor=UUID.fromString(p.get("actorUuid").getAsString()),request=UUID.fromString(p.get("requestId").getAsString());
  JsonObject current=requests.current(actor);if(current!=null&&request.toString().equals(current.get("requestId").getAsString()))requests.complete(actor,request);
 }
 static void verifyAck(JsonObject result,UUID order,UUID event,String expectedState){if(!result.has("orderId")||!result.has("eventId")||!result.has("state")||!expectedState.equals(result.get("state").getAsString())||!order.toString().equals(result.get("orderId").getAsString())||!event.toString().equals(result.get("eventId").getAsString()))throw new IllegalStateException("Raid acknowledgement reference changed");}
 @Override public void close(){closed=true;poll.cancel();raid.close();ordering.clear();}
}
