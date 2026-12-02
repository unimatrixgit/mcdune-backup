package com.dunerealms.jarvis;

import com.google.gson.*;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Projects central clan and company home blocks into DuneGroups and keeps the home NPCs. The deeds, banks and
 * memberships stay central. Selected with native.backend: dunegroups; the legacy worker stays the default.
 */
final class DuneGroupsKeyWorker implements NativeKeys {
 private final JavaPlugin plugin;private final SharedGameApi api;private final Plugin groups;private final Method sync;
 private final OrganisationHomeNpcs homeNpcs;private final AtomicBoolean busy=new AtomicBoolean();private final BukkitTask task;
 private volatile boolean closed,homeNpcPending;private volatile String status="Waiting for central organisation keys";
 private String previousFailure="",appliedState="";
 DuneGroupsKeyWorker(JavaPlugin plugin,SharedGameApi api)throws ReflectiveOperationException {
  this.plugin=plugin;this.api=api;
  groups=Bukkit.getPluginManager().getPlugin("DuneGroups");
  if(groups==null||!groups.isEnabled())throw new IllegalStateException("DuneGroups unavailable");
  sync=groups.getClass().getMethod("sync",String.class);
  homeNpcs=new OrganisationHomeNpcs(plugin);
  task=Bukkit.getScheduler().runTaskTimerAsynchronously(plugin,this::refresh,60L,300L);
 }
 @Override public String status(){return status;}
 @Override public void request(){Bukkit.getScheduler().runTaskAsynchronously(plugin,this::refresh);}
 private static Set<String> ids(JsonArray rows){var out=new HashSet<String>();if(rows!=null)for(var v:rows)out.add(v.getAsJsonObject().get("id").getAsString());return out;}
 private void refresh(){
  if(closed||!busy.compareAndSet(false,true))return;
  try{
   String folder=plugin.getDataFolder().getAbsoluteFile().getParentFile().getParentFile().getName();
   String server=plugin.getConfig().getString("native.server-key",folder);
   if(!Set.of("lobby","caladan","giedi-prime","kaitain","sigma-draconis-iv","arrakis").contains(server))throw new IllegalStateException("Native server key is not configured");
   var state=api.nativeState(server);if(closed)return;
   JsonArray clans=state.getAsJsonArray("clans"),companies=state.getAsJsonArray("companies");
   if(clans==null||companies==null||clans.size()>512||companies.size()>512)throw new IllegalStateException("Native inventory invalid");
   var review=state.has("review")&&!state.get("review").isJsonNull()?state.getAsJsonArray("review"):null;
   String desired=clans.toString()+companies+(state.has("relocations")?state.get("relocations"):"")+(review==null?"":review);
   if(desired.equals(appliedState)&&!homeNpcPending)return;
   var done=new CompletableFuture<Integer>();var cleanupReady=new ArrayList<JsonObject>();
   Bukkit.getScheduler().runTask(plugin,()->{try{
    if(closed)throw new IllegalStateException("Translator stopped");
    var payload=new JsonObject();payload.add("clans",clans);payload.add("companies",companies);
    int count=(Integer)sync.invoke(groups,payload.toString());
    boolean npcs=plugin.getConfig().getBoolean("pol-home-npcs-enabled",true);
    if(npcs)try{homeNpcPending=!homeNpcs.reconcile(clans,companies,ids(clans),ids(companies),review);}catch(Exception pending){homeNpcPending=true;plugin.getLogger().warning("Home NPC projection awaiting retry: "+pending.getMessage());}
    if(state.has("relocations"))for(var entry:state.getAsJsonArray("relocations")){var op=entry.getAsJsonObject();String kind=op.get("kind").getAsString(),id=op.get("id").getAsString();
     if(!Set.of("clan","company").contains(kind))throw new IllegalStateException("Relocation cleanup is not complete");
     if(npcs&&!homeNpcs.absent(kind,id)){homeNpcPending=true;continue;}
     cleanupReady.add(op);}
    done.complete(count);}catch(Exception failure){done.completeExceptionally(failure);}});
   int chunks=done.get(20,TimeUnit.SECONDS);
   for(var op:cleanupReady){var ack=new JsonObject();ack.addProperty("server",server);ack.add("requestId",op.get("requestId"));ack.add("keyId",op.get("keyId"));api.homeCleanup(ack);}
   appliedState=desired;status="Central keys connected; "+chunks+" home chunks in DuneGroups";
   if(!previousFailure.isEmpty())plugin.getLogger().info(status);previousFailure="";
  }catch(Exception failure){
   status="DuneGroups processing pending: "+failure.getClass().getSimpleName();
   String reason=failure.getClass().getSimpleName()+":"+failure.getMessage();
   if(!reason.equals(previousFailure)){plugin.getLogger().warning(status+" ("+failure.getMessage()+")");previousFailure=reason;}
  }finally{busy.set(false);}
 }
 @Override public void close(){closed=true;task.cancel();}
}
