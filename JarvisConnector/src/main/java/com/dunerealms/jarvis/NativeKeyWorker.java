package com.dunerealms.jarvis;

import com.google.gson.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/** One shared central key reader. Both initial records and changes use the same native handlers. */
final class NativeKeyWorker implements NativeKeys {
 private final JavaPlugin plugin;private final SharedGameApi api;private final FactionsAdapter factions;
 private final Set<String> owned=new HashSet<>();private final AtomicBoolean busy=new AtomicBoolean();
 private final Set<String> towns=new HashSet<>(),nations=new HashSet<>();private final TownyAdapter towny;
 private final Path receipt;private final BukkitTask task;private volatile boolean closed;
 private volatile String status="Waiting for central organisation keys";private String previousFailure="";
 private String appliedState="";
 private final NativeHomes homes;
 private final OrganisationHomeNpcs homeNpcs;
 private volatile boolean homeNpcPending;
 private final NativeWorldGuard guards;
 private final Map<String,JsonObject> warReceipts=new TreeMap<>();
 NativeKeyWorker(JavaPlugin plugin,SharedGameApi api)throws ReflectiveOperationException {
  this.plugin=plugin;this.api=api;receipt=plugin.getDataFolder().toPath().resolve("native-receipts.yml");
  homes=new NativeHomes(plugin);
  homeNpcs=new OrganisationHomeNpcs(plugin);
  guards=new NativeWorldGuard(plugin);
  owned.addAll(YamlConfiguration.loadConfiguration(receipt.toFile()).getStringList("factions"));
  var saved=YamlConfiguration.loadConfiguration(receipt.toFile());towns.addAll(saved.getStringList("towns"));nations.addAll(saved.getStringList("nations"));
  for(String text:saved.getStringList("wars")){var row=JsonParser.parseString(text).getAsJsonObject();String key=UUID.fromString(row.get("keyId").getAsString()).toString();UUID.fromString(row.get("attackerId").getAsString());UUID.fromString(row.get("defenderId").getAsString());warReceipts.put(key,row);}
  var nativePlugin=Bukkit.getPluginManager().getPlugin("MedievalFactions");if(nativePlugin==null||!nativePlugin.isEnabled())throw new IllegalStateException("MedievalFactions unavailable");
  factions=new FactionsAdapter(nativePlugin,owned);
  var townyPlugin=Bukkit.getPluginManager().getPlugin("Towny");if(townyPlugin==null||!townyPlugin.isEnabled())throw new IllegalStateException("Towny unavailable");
  towny=new TownyAdapter(townyPlugin,towns,nations);
  task=Bukkit.getScheduler().runTaskTimerAsynchronously(plugin,this::refresh,60L,300L);
 }
 @Override public String status(){return status;}
 @Override public void request(){Bukkit.getScheduler().runTaskAsynchronously(plugin,this::refresh);}
 private void refresh(){
  if(closed||!busy.compareAndSet(false,true))return;
  try{
   String folder=plugin.getDataFolder().getAbsoluteFile().getParentFile().getParentFile().getName();
   String server=plugin.getConfig().getString("native.server-key",folder);
   if(!Set.of("lobby","caladan","giedi-prime","kaitain","sigma-draconis-iv","arrakis").contains(server))throw new IllegalStateException("Native server key is not configured");
   var state=api.nativeState(server);if(closed)return;
   String desired=state.get("clans").toString()+state.get("companies")+state.get("offices")+state.get("wars")+(state.has("relocations")?state.get("relocations"):"")+(state.has("review")?state.get("review"):"")+(state.has("imperialAppearance")?state.get("imperialAppearance"):"");
   if(server.equals("kaitain")){var appearance=state.has("imperialAppearance")&&!state.get("imperialAppearance").isJsonNull()?state.getAsJsonObject("imperialAppearance"):null;Bukkit.getScheduler().runTask(plugin,()->{try{var gui=Bukkit.getPluginManager().getPlugin("DunerealmsGUI");if(gui!=null&&gui.isEnabled())gui.getClass().getMethod("updateImperialQuestNpc",UUID.class,String.class,String.class).invoke(gui,appearance==null?null:UUID.fromString(appearance.get("uuid").getAsString()),appearance==null?null:appearance.get("name").getAsString(),appearance==null?null:appearance.get("term").getAsString());}catch(ReflectiveOperationException|IllegalArgumentException ignored){}});}
   if(desired.equals(appliedState)&&!homeNpcPending)return;
   var incoming=state.getAsJsonArray("clans");if(incoming==null||incoming.size()>512||state.getAsJsonArray("wars").size()>1000)throw new IllegalStateException("Native inventory invalid");
   // A remote war bridge faction is no longer local once its last war ends.
   // Only remove our own projections; unresolved central deeds stay for review.
   var records=incoming.deepCopy();var present=new HashSet<String>();for(var value:records)present.add(value.getAsJsonObject().get("id").getAsString());var review=new HashSet<String>();if(state.has("review"))for(var value:state.getAsJsonArray("review")){var row=value.getAsJsonObject();if("clan".equals(row.get("kind").getAsString()))review.add(row.get("id").getAsString());}
   for(String id:NativeProjectionScope.retired(owned,present,review)){var retired=new JsonObject();retired.addProperty("id",id);retired.addProperty("lifecycle","archived");records.add(retired);}
   int changed=factions.reconcile(records),wars=0;homes.factions(records,owned);
   var nativeDone=new CompletableFuture<Integer>();var cleanupReady=new ArrayList<JsonObject>();
   Bukkit.getScheduler().runTask(plugin,()->{try{if(closed)throw new IllegalStateException("Translator stopped");int count=towny.reconcile(state.getAsJsonArray("companies"),state.getAsJsonArray("offices"));homes.towns(state.getAsJsonArray("companies"),"company",towns);homes.towns(state.getAsJsonArray("offices"),"protected",towns);
    guards.reconcile(records,"clan",state.getAsJsonArray("wars"));guards.reconcile(state.getAsJsonArray("companies"),"company",state.getAsJsonArray("wars"));guards.reconcile(state.getAsJsonArray("offices"),"protected",state.getAsJsonArray("wars"));
    if(plugin.getConfig().getBoolean("pol-home-npcs-enabled",true))try{homeNpcPending=!homeNpcs.reconcile(records,state.getAsJsonArray("companies"),owned,towns,state.has("review")?state.getAsJsonArray("review"):null);}catch(Exception pending){homeNpcPending=true;plugin.getLogger().warning("Home NPC projection awaiting retry; native Home Block and war services remain intact.");}
    if(state.has("relocations"))for(var entry:state.getAsJsonArray("relocations")){var op=entry.getAsJsonObject();String kind=op.get("kind").getAsString(),id=op.get("id").getAsString();if(!Set.of("clan","company").contains(kind)||!guards.absent(kind,id)||kind.equals("company")&&!towny.absent(id))throw new IllegalStateException("Relocation cleanup is not complete");if(plugin.getConfig().getBoolean("pol-home-npcs-enabled",true)&&!homeNpcs.absent(kind,id)){homeNpcPending=true;continue;}cleanupReady.add(op);}
    nativeDone.complete(count);}catch(Exception failure){nativeDone.completeExceptionally(failure);}});
   int townChanges=nativeDone.get(20,TimeUnit.SECONDS);
   var desiredWars=new TreeMap<String,JsonObject>();for(var value:state.getAsJsonArray("wars")){var war=value.getAsJsonObject();if(desiredWars.putIfAbsent(war.get("keyId").getAsString(),war)!=null)throw new IllegalStateException("Duplicate native war key");}
   for(String key:List.copyOf(warReceipts.keySet()))if(!desiredWars.containsKey(key)){var ended=warReceipts.get(key).deepCopy();ended.addProperty("active",false);if(factions.war(ended))warReceipts.remove(key);}
   for(var entry:desiredWars.entrySet()){if(closed)break;var war=entry.getValue();if(factions.war(war)){if(war.get("active").getAsBoolean()){wars++;var proof=new JsonObject();for(String field:List.of("keyId","attackerId","defenderId","active"))proof.add(field,war.get(field));warReceipts.put(entry.getKey(),proof);}else warReceipts.remove(entry.getKey());}}
   save();homes.save();for(var op:cleanupReady){if(op.get("kind").getAsString().equals("clan")&&!factions.absent(op.get("id").getAsString()))throw new IllegalStateException("Native faction remains at the old home");var ack=new JsonObject();ack.addProperty("server",server);ack.add("requestId",op.get("requestId"));ack.add("keyId",op.get("keyId"));api.homeCleanup(ack);}
   WarCombatPolicy.refresh(state);
   appliedState=desired;status="Central keys connected; "+owned.size()+" clans, "+towns.size()+" towns, "+nations.size()+" nations, "+wars+" wars";
   if(changed>0||townChanges!=0||!previousFailure.isEmpty())plugin.getLogger().info(status+"; "+changed+" clan changes applied");previousFailure="";
  }catch(Exception failure){
   status="Native key processing pending: "+failure.getClass().getSimpleName();
   String reason=failure.getClass().getSimpleName()+":"+failure.getMessage();
   if(!reason.equals(previousFailure)){plugin.getLogger().warning(status+" ("+failure.getMessage()+")");previousFailure=reason;}
   try{save();}catch(IOException ignored){plugin.getLogger().warning("Native ownership receipt could not be saved");}
  }finally{busy.set(false);}
 }
 private void save()throws IOException {
  Files.createDirectories(receipt.getParent());var yml=new YamlConfiguration();yml.set("factions",owned.stream().sorted().toList());
  yml.set("towns",towns.stream().sorted().toList());yml.set("nations",nations.stream().sorted().toList());
  yml.set("wars",warReceipts.values().stream().map(JsonObject::toString).toList());
  String text=yml.saveToString();if(Files.exists(receipt)&&Files.readString(receipt).equals(text))return;
  Path staging=receipt.resolveSibling("native-receipts.yml.tmp");Files.writeString(staging,text);
  try{Files.move(staging,receipt,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(staging,receipt,StandardCopyOption.REPLACE_EXISTING);}
 }
 @Override public void close(){closed=true;task.cancel();}
}
