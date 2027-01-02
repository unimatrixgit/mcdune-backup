package com.dunerealms.jarvis;

import com.google.gson.*;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Projects central clan, company and protected-office records without Towny or MedievalFactions: Home Blocks and the
 * company PvP rule in DuneGroups, estate regions in WorldGuard, Home NPCs, the Kaitain Emperor NPC, and the organisation
 * directory used by Imperial Raid. Deeds, rosters and banks stay central. Selected with native.backend: dunegroups.
 * Construction fails when DuneGroups or WorldGuard is unavailable so the caller can stop JARVIS instead of running blind.
 */
final class DuneGroupsKeyWorker implements NativeKeys {
 private final JavaPlugin plugin;private final SharedGameApi api;private final Plugin groups;private final Method activate,deactivate,sync,claimCount;
 private final NativeWorldGuard guards;private final OrganisationHomeNpcs homeNpcs;private final AtomicBoolean busy=new AtomicBoolean();
 private final Path stateFile,directoryFile;private final BukkitTask task;private final CentralClanDirectory clanView;
 private final FactionsAdapter legacyFactions;private final TownyAdapter legacyTowns;
 private final boolean legacyFactionsPresent,legacyTownyPresent;
 private final Set<String> ownedClans=new TreeSet<>(),ownedCompanies=new TreeSet<>(),ownedOffices=new TreeSet<>();
 private final DuneGroupsAcknowledgements acknowledgements=new DuneGroupsAcknowledgements();
 private volatile OrganisationDirectory directory=OrganisationDirectory.EMPTY;
 private volatile boolean closed,homeNpcPending;private volatile String status="Waiting for central organisation keys";
 private String previousFailure="",appliedState="";

 DuneGroupsKeyWorker(JavaPlugin plugin,SharedGameApi api)throws Exception {
  this.plugin=plugin;this.api=api;
  groups=Bukkit.getPluginManager().getPlugin("DuneGroups");
  if(groups==null||!groups.isEnabled())throw new IllegalStateException("DuneGroups unavailable");
  activate=groups.getClass().getMethod("activate");deactivate=groups.getClass().getMethod("deactivate");
  sync=groups.getClass().getMethod("sync",String.class);claimCount=groups.getClass().getMethod("claimCount",String.class,String.class);
  guards=new NativeWorldGuard(plugin);   // throws when WorldGuard is unavailable: WorldGuard stays the build-protection authority
  homeNpcs=new OrganisationHomeNpcs(plugin);
  stateFile=plugin.getDataFolder().toPath().resolve("dunegroups-worker.yml");directoryFile=plugin.getDataFolder().toPath().resolve("organisation-directory.json");
  load();
  clanView=new CentralClanDirectory(()->directory);
  // During migration the old vendors may still be installed. Their projections must be gone before cleanup is acknowledged.
  var mf=Bukkit.getPluginManager().getPlugin("MedievalFactions");var towny=Bukkit.getPluginManager().getPlugin("Towny");
  FactionsAdapter f=null;TownyAdapter t=null;
  if(mf!=null&&mf.isEnabled())try{f=new FactionsAdapter(mf,new HashSet<>());}catch(ReflectiveOperationException|RuntimeException unverifiable){plugin.getLogger().warning("Legacy MedievalFactions cannot be verified; relocation acknowledgements will wait.");}
  if(towny!=null&&towny.isEnabled())try{t=new TownyAdapter(towny,new HashSet<>(),new HashSet<>());}catch(ReflectiveOperationException|RuntimeException unverifiable){plugin.getLogger().warning("Legacy Towny cannot be verified; relocation acknowledgements will wait.");}
  legacyFactions=f;legacyTowns=t;legacyFactionsPresent=mf!=null;legacyTownyPresent=towny!=null;
  task=Bukkit.getScheduler().runTaskTimerAsynchronously(plugin,this::refresh,60L,300L);
 }

 private static Object invokeOn(Method m,Object target,Object... args)throws Exception{
  try{return m.invoke(target,args);}catch(InvocationTargetException e){Throwable c=e.getCause();if(c instanceof Exception x)throw x;throw e;}
 }
 private Object invoke(Method m,Object... args)throws Exception{return invokeOn(m,groups,args);}

 @Override public String status(){return status;}
 @Override public void request(){Bukkit.getScheduler().runTaskAsynchronously(plugin,this::refresh);}
 @Override public ClanDirectory clans(){return clanView;}

 // ---- durable worker state: owned ids (so vanished records can be retired) and acknowledgements not yet delivered ----
 private void load()throws IOException {
  var yml=YamlConfiguration.loadConfiguration(stateFile.toFile());
  ownedClans.addAll(yml.getStringList("clans"));ownedCompanies.addAll(yml.getStringList("companies"));ownedOffices.addAll(yml.getStringList("offices"));
  acknowledgements.restore(yml.getStringList("pendingAcks"));
  if(Files.exists(directoryFile))try{storedDirectory=OrganisationDirectory.fromJson(JsonParser.parseString(Files.readString(directoryFile)).getAsJsonObject());WarCombatPolicy.publish(storedDirectory);}
  catch(RuntimeException unreadable){plugin.getLogger().warning("Stored organisation directory is unreadable; waiting for the next central state.");}
 }
 private OrganisationDirectory storedDirectory=OrganisationDirectory.EMPTY;
 private void save(OrganisationDirectory next,List<String> acknowledgements)throws IOException {
  Files.createDirectories(stateFile.getParent());var yml=new YamlConfiguration();
  yml.set("clans",new ArrayList<>(ownedClans));yml.set("companies",new ArrayList<>(ownedCompanies));yml.set("offices",new ArrayList<>(ownedOffices));yml.set("pendingAcks",acknowledgements);
  atomic(directoryFile,next.toJson().toString());atomic(stateFile,yml.saveToString());
 }
 private static void atomic(Path target,String text)throws IOException {
  if(Files.exists(target)&&Files.readString(target).equals(text))return;
  Path temp=target.resolveSibling(target.getFileName()+".tmp");Files.writeString(temp,text);
  Files.move(temp,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
 }

 private static JsonArray array(JsonObject state,String field){
  var e=state.get(field);if(e==null||!e.isJsonArray())throw new IllegalStateException("Native state is missing "+field);return e.getAsJsonArray();
 }
 private static Set<String> ids(JsonArray rows){var out=new TreeSet<String>();for(var v:rows)out.add(v.getAsJsonObject().get("id").getAsString());return out;}
 private static Set<String> reviewIds(JsonArray review,String kind){
  var out=new TreeSet<String>();if(review!=null)for(var v:review){var r=v.getAsJsonObject();if(kind.equals(r.get("kind").getAsString()))out.add(r.get("id").getAsString());}return out;
 }
 /** Rows plus archived stubs for ids we projected earlier that vanished and are not under review, so their regions are removed. */
 private static JsonArray withRetired(JsonArray rows,Set<String> owned,Set<String> review){
  var records=rows.deepCopy();for(String id:NativeProjectionScope.retired(owned,ids(rows),review)){var stub=new JsonObject();stub.addProperty("id",id);stub.addProperty("lifecycle","archived");records.add(stub);}return records;
 }
 private static Set<String> activeIds(JsonArray rows){
  var out=new TreeSet<String>();for(var v:rows){var r=v.getAsJsonObject();if("active".equals(r.get("lifecycle").getAsString())&&!(r.has("hidden")&&r.get("hidden").getAsBoolean()))out.add(r.get("id").getAsString());}return out;
 }
 private static String digest(String text)throws Exception {
  var hash=MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));var out=new StringBuilder();for(byte b:hash)out.append(String.format("%02x",b));return out.toString();
 }

 private void deliverPending()throws Exception {
  for(String text:acknowledgements.pending()){
   api.homeCleanup(JsonParser.parseString(text).getAsJsonObject());
   acknowledgements.remove(text, remaining->save(storedDirectory,remaining));
  }
 }

 private void refresh(){
  if(closed||!busy.compareAndSet(false,true))return;
  try{
   String folder=plugin.getDataFolder().getAbsoluteFile().getParentFile().getParentFile().getName().replace('_','-');
   String server=plugin.getConfig().getString("native.server-key",folder);
   if(!Set.of("lobby","caladan","giedi-prime","kaitain","sigma-draconis-iv","arrakis").contains(server))throw new IllegalStateException("Native server key is not configured");
   deliverPending();   // an earlier cleanup that was persisted but not acknowledged goes first, with its original request and key
   var state=api.nativeState(server);if(closed)return;
   JsonArray clans=array(state,"clans"),companies=array(state,"companies"),offices=array(state,"offices"),wars=array(state,"wars");
   if(clans.size()>512||companies.size()>512||offices.size()>512||wars.size()>1000)throw new IllegalStateException("Native inventory invalid");
   var review=state.has("review")&&!state.get("review").isJsonNull()?state.getAsJsonArray("review"):null;
   var relocations=state.has("relocations")&&!state.get("relocations").isJsonNull()?state.getAsJsonArray("relocations"):new JsonArray();
   String desired=clans.toString()+companies+offices+wars+relocations+(review==null?"":review)+(state.has("imperialAppearance")?state.get("imperialAppearance"):"");
   if(server.equals("kaitain")){var appearance=state.has("imperialAppearance")&&!state.get("imperialAppearance").isJsonNull()?state.getAsJsonObject("imperialAppearance"):null;Bukkit.getScheduler().runTask(plugin,()->{try{var gui=Bukkit.getPluginManager().getPlugin("DunerealmsGUI");if(gui!=null&&gui.isEnabled())gui.getClass().getMethod("updateImperialQuestNpc",UUID.class,String.class,String.class).invoke(gui,appearance==null?null:UUID.fromString(appearance.get("uuid").getAsString()),appearance==null?null:appearance.get("name").getAsString(),appearance==null?null:appearance.get("term").getAsString());}catch(ReflectiveOperationException|IllegalArgumentException ignored){}});}
   if(desired.equals(appliedState)&&!homeNpcPending)return;
   var nextDirectory=storedDirectory.next(state);   // validates UUIDs and duplicate war keys before anything is applied
   var clanRecords=withRetired(clans,ownedClans,reviewIds(review,"clan"));
   var companyRecords=withRetired(companies,ownedCompanies,reviewIds(review,"company"));
   var officeRecords=withRetired(offices,ownedOffices,reviewIds(review,"protected"));
   var payload=new JsonObject();payload.addProperty("stateId",digest(desired));payload.add("clans",clanRecords);payload.add("companies",companyRecords);payload.add("offices",officeRecords);
   var unresolved=new JsonArray();if(review!=null)for(var v:review){var r=v.getAsJsonObject();var u=new JsonObject();u.add("kind",r.get("kind"));u.add("id",r.get("id"));unresolved.add(u);}payload.add("unresolved",unresolved);
   var nextClans=new TreeSet<>(activeIds(clans));nextClans.addAll(reviewIds(review,"clan"));
   var nextCompanies=new TreeSet<>(activeIds(companies));nextCompanies.addAll(reviewIds(review,"company"));
   var nextOffices=new TreeSet<>(activeIds(offices));nextOffices.addAll(reviewIds(review,"protected"));
   var done=new CompletableFuture<Integer>();var cleanupReady=new ArrayList<JsonObject>();
   Bukkit.getScheduler().runTask(plugin,()->{try{
    if(closed)throw new IllegalStateException("Translator stopped");
    int count=(Integer)invoke(sync,payload.toString());   // throws on a conflict or a failed write; the last valid projection stays
    guards.reconcile(clanRecords,"clan",wars);guards.reconcile(companyRecords,"company",wars);guards.reconcile(officeRecords,"protected",wars);
    boolean npcs=plugin.getConfig().getBoolean("pol-home-npcs-enabled",true);
    if(npcs)try{homeNpcPending=!homeNpcs.reconcile(clanRecords,companies,nextClans,nextCompanies,review);}catch(Exception pending){homeNpcPending=true;plugin.getLogger().warning("Home NPC projection awaiting retry; Home Blocks and estate regions remain intact.");}
    for(var entry:relocations){var op=entry.getAsJsonObject();String kind=op.get("kind").getAsString(),id=op.get("id").getAsString();
     if(!Set.of("clan","company").contains(kind))throw new IllegalStateException("Relocation cleanup is not complete");
     if((Long)invoke(claimCount,kind,id)!=0)throw new IllegalStateException("Relocation cleanup is not complete: Home Block claim remains");
     if(!guards.absent(kind,id))throw new IllegalStateException("Relocation cleanup is not complete: WorldGuard region remains");
     boolean legacyGone=kind.equals("clan")
       ?!legacyFactionsPresent||legacyFactions!=null&&legacyFactions.absent(id)
       :!legacyTownyPresent||legacyTowns!=null&&legacyTowns.absent(id);
     if(!legacyGone){homeNpcPending=true;continue;}
     if(npcs&&!homeNpcs.absent(kind,id)){homeNpcPending=true;continue;}
     cleanupReady.add(op);}
    done.complete(count);}catch(Exception failure){done.completeExceptionally(failure);}});
   int chunks=done.get(20,TimeUnit.SECONDS);
   ownedClans.clear();ownedClans.addAll(nextClans);ownedCompanies.clear();ownedCompanies.addAll(nextCompanies);ownedOffices.clear();ownedOffices.addAll(nextOffices);
   var stagedAcks=new ArrayList<String>();
   for(var op:cleanupReady){var ack=new JsonObject();ack.addProperty("server",server);ack.add("requestId",op.get("requestId"));ack.add("keyId",op.get("keyId"));stagedAcks.add(ack.toString());}
   acknowledgements.append(stagedAcks, pending->save(nextDirectory,pending));
   storedDirectory=nextDirectory;directory=nextDirectory;WarCombatPolicy.publish(directory);
   var activated=new CompletableFuture<Void>();
   Bukkit.getScheduler().runTask(plugin,()->{
    try{if(closed)throw new IllegalStateException("Translator stopped");invoke(activate);activated.complete(null);}
    catch(Exception failure){activated.completeExceptionally(failure);}
   });
   activated.get(20,TimeUnit.SECONDS);
   deliverPending(); // then the original request and key are acknowledged
   appliedState=desired;
   long active=nextDirectory.wars().stream().filter(OrganisationDirectory.War::active).count();
   status="Central keys connected; "+nextClans.size()+" clans, "+nextCompanies.size()+" companies, "+nextOffices.size()+" offices, "+active+" wars, "+chunks+" home chunks";
   if(!previousFailure.isEmpty())plugin.getLogger().info(status);previousFailure="";
  }catch(Exception failure){
   status="DuneGroups processing pending: "+failure.getClass().getSimpleName();
   String reason=failure.getClass().getSimpleName()+":"+failure.getMessage();
   if(!reason.equals(previousFailure)){plugin.getLogger().warning(status+" ("+failure.getMessage()+")");previousFailure=reason;}
  }finally{busy.set(false);}
 }

 @Override public void close(){closed=true;task.cancel();try{invoke(deactivate);}catch(Exception ignored){}}
}
