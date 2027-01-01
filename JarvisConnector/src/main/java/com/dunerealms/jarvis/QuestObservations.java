package com.dunerealms.jarvis;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Actual survival events only. Durable receipts use the existing central QSM consumer. */
final class QuestObservations implements Listener,AutoCloseable {
 private final JavaPlugin plugin;private final SharedGameApi api;private final String server;
 private final Path directory;private final ArrayBlockingQueue<JsonObject> captured=new ArrayBlockingQueue<>(4096);
 private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor(r->{var t=new Thread(r,"jarvis-quest-receipts");t.setDaemon(true);return t;});
 private final Map<UUID,ActiveQuestMinute> since=new HashMap<>();private final Map<UUID,Long> movement=new HashMap<>();private final Set<UUID> used=new HashSet<>(),visited=new HashSet<>();
 private long lastWarning;private volatile boolean closing;
 private record Harvest(BlockBreakEvent event,List<JsonObject> drops){}
 private final Deque<Harvest> harvests=new ArrayDeque<>();
 QuestObservations(JavaPlugin plugin,SharedGameApi api,String server){
  this.plugin=plugin;this.api=api;this.server=server;directory=plugin.getDataFolder().toPath().resolve("quest-receipts");
  Bukkit.getPluginManager().registerEvents(this,plugin);
  LetoQuestObservations.register(plugin,this,server);
  new QuestLoginSettle(plugin,api);
  Bukkit.getPluginManager().registerEvents(new ItemOriginRemainders(),plugin);
  if(plugin instanceof JarvisTranslator translator)new SpiceFurnaces(plugin,translator::markCreatedItem);
  worker.scheduleWithFixedDelay(this::drain,1,5,TimeUnit.SECONDS);
  Bukkit.getScheduler().runTaskTimer(plugin,()->{for(var p:Bukkit.getOnlinePlayers())sample(p);},20L,20L);
 }
 static boolean observationsEnabled(org.bukkit.configuration.Configuration config,String key){return config.getBoolean(key,true);}
 private boolean eligible(Player p){return !server.equals("lobby")&&p.isOnline()&&!p.isDead()&&(p.getGameMode()==GameMode.SURVIVAL||p.getGameMode()==GameMode.ADVENTURE)&&p.getWorld().getEnvironment()==World.Environment.NORMAL;}
 private void record(Player p,String kind){
  if(closing)return;var event=observation(p,kind,UUID.randomUUID());
  if(!captured.offer(event))warning();
 }
 void houseMentorIntroduction(Player player,String role){if(!Bukkit.isPrimaryThread()||closing||!server.equals("lobby")||!player.isOnline())throw new IllegalStateException("Meet your House Mentat in the Guild lobby");var event=observation(player,"house_mentor_intro",UUID.randomUUID());event.addProperty("npcRole",role);if(!durable(event)&&!captured.offer(event))throw new IllegalStateException("Quest receipt queue is full");}
 void smugglerIntroduction(Player player){if(!Bukkit.isPrimaryThread()||closing)throw new IllegalStateException("Player unavailable");if(!captured.offer(observation(player,"smuggler_introduction",UUID.randomUUID())))throw new IllegalStateException("Quest receipt queue is full");}
 void smugglerDelivery(Player player,UUID eventId,String commodity,int amount,int distance,boolean opposed,UUID source,UUID destination,long startedAt){
  if(!Bukkit.isPrimaryThread()||closing||!QuestObservations.observationsEnabled(plugin.getConfig(),"pol-contract-observations-enabled")||!server.equals("arrakis")||!eligible(player)||eventId==null||source==null||destination==null||source.equals(destination)||!Set.of("spice","water").contains(commodity)||amount<1||amount>(commodity.equals("spice")?4096:36)||distance<64||distance>60000000)return;
  var event=observation(player,"smuggler_delivery",eventId);event.addProperty("commodity",commodity);event.addProperty("amount",amount);event.addProperty("distance",distance);event.addProperty("opposed",opposed);event.addProperty("source",source.toString());event.addProperty("destination",destination.toString());event.addProperty("startedAt",startedAt);if(!durable(event)&&!captured.offer(event))warning();
 }
 void bounty(Player player,String kind,UUID source,long occurredAt){if(!Bukkit.isPrimaryThread()||closing||!QuestObservations.observationsEnabled(plugin.getConfig(),"pol-contract-observations-enabled")||!server.equals("arrakis")||!eligible(player)||source==null||!Set.of("bounty_accept","bounty_complete").contains(kind))return;UUID eventId=UUID.nameUUIDFromBytes((kind+":"+source).getBytes(java.nio.charset.StandardCharsets.UTF_8));var event=observation(player,kind,eventId);event.addProperty("source",source.toString());event.addProperty("occurredAt",occurredAt);if(!durable(event)&&!captured.offer(event))warning();}
 void supply(Player player,String kind,UUID request,long occurredAt){
  if(!Bukkit.isPrimaryThread()||closing||!eligible(player)||request==null)return;
  boolean leto=kind.startsWith("leto_gather_");
  if(leto?!plugin.getConfig().getBoolean("golden-path.enabled",false)
    :!observationsEnabled(plugin.getConfig(),"pol-contract-observations-enabled"))return;
  var task=ExchangeInventory.SUPPLIES.stream().filter(t->t.kind().equals(kind)&&t.server().equals(server)).findFirst().orElse(null);
  if(task==null)return;
  UUID id=UUID.nameUUIDFromBytes((kind+":"+request).getBytes(java.nio.charset.StandardCharsets.UTF_8));
  var event=observation(player,kind,id);
  event.addProperty("occurredAt",occurredAt);
  if(leto){event.addProperty("quantity",task.amount());event.addProperty("dimension","NORMAL");}
  if(!durable(event)&&!captured.offer(event))warning();
 }
 void cargo(Player player,String kind,UUID request,String origin,long occurredAt){if(!Bukkit.isPrimaryThread()||closing||!QuestObservations.observationsEnabled(plugin.getConfig(),"pol-contract-observations-enabled")||!player.isOnline()||request==null||!Set.of("cargo_seal","cargo_pickup","cargo_deliver").contains(kind))return;var event=observation(player,kind,request);event.addProperty("server",origin);event.addProperty("occurredAt",occurredAt);if(!durable(event)&&!captured.offer(event))warning();}
 void introduce(Player player){if(!Bukkit.isPrimaryThread()||!player.isOnline()||closing)throw new IllegalStateException("Player unavailable");if(!captured.offer(observation(player,"citizen_introduction",UUID.randomUUID())))throw new IllegalStateException("Quest receipt queue is full");}
 void fauna(Player player,String species,String action,org.bukkit.entity.LivingEntity animal){
  if(!Bukkit.isPrimaryThread()||closing||!server.equals("arrakis")||!eligible(player)||animal==null||!animal.getWorld().equals(player.getWorld())||!Set.of("jerboa","chukka").contains(species)||!Set.of("kill","breed").contains(action))return;
  var data=animal.getPersistentDataContainer();if(!data.has(new NamespacedKey("dunerealms",species),PersistentDataType.BYTE))return;
  var credit=new NamespacedKey("dunerealms","fauna_"+action+"_credit");
  if(data.has(credit,PersistentDataType.STRING))return;
  String kind="fauna_"+species+"_"+action;
  // Identity is tied to the actual entity, not the player or repeat episode.
  UUID eventId=UUID.nameUUIDFromBytes((kind+":"+animal.getUniqueId()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
  if(!durable(observation(player,kind,eventId))){warning();return;}
  data.set(credit,PersistentDataType.STRING,eventId.toString());
 }
 boolean husbandry(Player player,String kind,UUID source,int quantity){
  return husbandryAt(player,kind,source,quantity,System.currentTimeMillis());
 }
 boolean husbandryAt(Player player,String kind,UUID source,int quantity,long occurredAt){
  if(!Bukkit.isPrimaryThread()||closing||!QuestObservations.observationsEnabled(plugin.getConfig(),"fauna-quest-observations-enabled")||!server.equals("arrakis")||!eligible(player)||source==null||quantity<1||quantity>64||!Set.of("husbandry_normal_litter","husbandry_instant_litter","husbandry_collect_egg","husbandry_collect_hide","husbandry_hide_paste","husbandry_leather","husbandry_spice_paste","husbandry_spice_bread","husbandry_spice_cake","husbandry_spice_blow","husbandry_large_worm","husbandry_tiny_worm","husbandry_meat_25","husbandry_meat_50").contains(kind))return false;
  UUID eventId=UUID.nameUUIDFromBytes((kind+":"+source).getBytes(java.nio.charset.StandardCharsets.UTF_8));var event=observation(player,kind,eventId);event.addProperty("quantity",quantity);event.addProperty("occurredAt",occurredAt);if(!durable(event)){warning();return false;}return true;
 }
 void starter(Player player,String kind,UUID id,String origin,long occurredAt){if(!Bukkit.isPrimaryThread()||closing||!Set.of("starter_acquired","starter_repaired","research_submitted").contains(kind))throw new IllegalStateException("Invalid starter receipt");var event=observation(player,kind,id);event.addProperty("server",origin);event.addProperty("occurredAt",occurredAt);if(!captured.offer(event))throw new IllegalStateException("Quest receipt queue is full");}
 void flight(Player player,String kind,int quantity,UUID eventId,String source){
  flightAt(player,kind,quantity,eventId,source,System.currentTimeMillis());
 }
 void flightAt(Player player,String kind,int quantity,UUID eventId,String source,long occurredAt){
  if(!Bukkit.isPrimaryThread()||closing||quantity<1||quantity>64)throw new IllegalStateException("Invalid flight receipt");
  var event=observation(player,kind,eventId);event.addProperty("occurredAt",occurredAt);event.addProperty("quantity",quantity);event.addProperty("dimension",player.getWorld().getEnvironment().name());if(source!=null)event.addProperty("source",source);
  if(!captured.offer(event))throw new IllegalStateException("Quest receipt queue is full");
 }
 void mergedElytra(Player player,ExchangeInventory.MergedFlight receipt){
  if(!Bukkit.isPrimaryThread()||closing)throw new IllegalStateException("Player unavailable");
  var event=observation(player,"flight_merged",receipt.id());
  event.addProperty("server",receipt.server());
  event.addProperty("dimension","NORMAL");
  event.addProperty("quantity",1);
  event.addProperty("occurredAt",receipt.occurredAt());
  if(!captured.offer(event))throw new IllegalStateException("Quest receipt queue is full");
 }
 void paidElytra(Player player,ExchangeInventory.PaidFlight receipt){
  if(!Bukkit.isPrimaryThread()||closing)throw new IllegalStateException("Player unavailable");var event=observation(player,"flight_elytra_acquired",receipt.id());event.addProperty("server",receipt.server());event.addProperty("dimension","NORMAL");event.addProperty("source","exchange");event.addProperty("quantity",1);event.addProperty("occurredAt",receipt.occurredAt());if(!captured.offer(event))throw new IllegalStateException("Quest receipt queue is full");
 }
 void letoContact(Player player,String kind,UUID id,String role){
  if(closing)return;
  var event=observation(player,kind,id);
  event.addProperty("dimension",player.getWorld().getEnvironment().name());
  event.addProperty("npcRole",role);
  if(!durable(event)&&!captured.offer(event))warning();
 }
 void letoGather(Player player,String kind,UUID id,int quantity,World.Environment dimension){
  if(closing)return;
  var event=observation(player,kind,id);
  event.addProperty("dimension",dimension.name());
  event.addProperty("quantity",quantity);
  if(!durable(event)&&!captured.offer(event))warning();
 }
 private JsonObject observation(Player p,String kind,UUID id){var event=new JsonObject();event.addProperty("eventId",id.toString());event.addProperty("uuid",p.getUniqueId().toString());event.addProperty("kind",kind);event.addProperty("server",server);event.addProperty("occurredAt",System.currentTimeMillis());return event;}
 @EventHandler(priority=EventPriority.LOWEST) public void beginHarvest(BlockBreakEvent e){
  if(server.equals("arrakis")&&eligible(e.getPlayer())&&e.getBlock().getType()==Material.SUSPICIOUS_SAND)harvests.push(new Harvest(e,new ArrayList<>()));
 }
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void spiceProduced(ItemSpawnEvent e){
  if(harvests.isEmpty())return;var harvest=harvests.peek();var item=e.getEntity().getItemStack();var block=harvest.event().getBlock();
  if(e.getLocation().getWorld()!=block.getWorld()||e.getLocation().distanceSquared(block.getLocation())>9||item.getType()!=Material.ORANGE_DYE||!item.hasItemMeta()||!"spice".equals(item.getItemMeta().getPersistentDataContainer().get(new NamespacedKey("dunerealms","item"),PersistentDataType.STRING)))return;
  var proof=observation(harvest.event().getPlayer(),"spice_harvest",e.getEntity().getUniqueId());proof.addProperty("quantity",item.getAmount());harvest.drops().add(proof);
 }
 @EventHandler(priority=EventPriority.MONITOR) public void finishHarvest(BlockBreakEvent e){
  var harvest=harvests.stream().filter(h->h.event()==e).findFirst().orElse(null);if(harvest==null)return;harvests.remove(harvest);
  if(e.isCancelled()||harvest.drops().isEmpty())return;
  Bukkit.getScheduler().runTask(plugin,()->{if(e.getBlock().getType()==Material.SUSPICIOUS_SAND)return;for(var proof:harvest.drops()){if(!captured.offer(proof))warning();var flight=proof.deepCopy();flight.addProperty("kind","flight_spice");flight.addProperty("dimension","NORMAL");flight.addProperty("eventId",UUID.nameUUIDFromBytes(("flight:"+proof.get("eventId").getAsString()).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString());if(!captured.offer(flight))warning();}});
 }
 void confirmedSpiceHarvest(BlockBreakEvent original,Runnable reward){
  if(Bukkit.isPrimaryThread()&&server.equals("arrakis")&&eligible(original.getPlayer())
      &&!original.isCancelled()&&original.getBlock().getType().isAir()){
   harvests.push(new Harvest(original,new ArrayList<>()));
   try{reward.run();}finally{finishHarvest(original);}
  }else reward.run();
 }
 private void sample(Player p){
  UUID id=p.getUniqueId();long now=System.nanoTime();
  if(!eligible(p)){since.remove(id);movement.remove(id);return;}
  if(server.equals("arrakis")){
   if(visited.add(id))record(p,"arrakis_visit");
   if(since.computeIfAbsent(id,k->new ActiveQuestMinute(now)).sample(now,now-movement.getOrDefault(id,0L)<TimeUnit.SECONDS.toNanos(2)))record(p,"active_minute");
  }
 }
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void move(PlayerMoveEvent event){
  if(event instanceof PlayerTeleportEvent||event.getTo()==null||!eligible(event.getPlayer())||!server.equals("arrakis"))return;
  if(event.getFrom().getWorld()==event.getTo().getWorld()&&event.getFrom().distanceSquared(event.getTo())>=0.0025)movement.put(event.getPlayer().getUniqueId(),System.nanoTime());
 }
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void damage(PlayerItemDamageEvent event){
  var p=event.getPlayer();if(event.getDamage()>0&&eligible(p)&&used.add(p.getUniqueId()))record(p,"equipment_use");
 }
 @EventHandler public void quit(PlayerQuitEvent event){var id=event.getPlayer().getUniqueId();since.remove(id);movement.remove(id);used.remove(id);visited.remove(id);}
 // Rare, irreversible events persist before the originating entity or item is marked consumed.
 // Separate temporary names prevent collision with the asynchronous ordinary observation queue.
 private boolean durable(JsonObject event){
  Path tmp=null;try{Files.createDirectories(directory);String id=event.get("eventId").getAsString();Path file=directory.resolve(id+".json");
   if(Files.exists(file,LinkOption.NOFOLLOW_LINKS)){try{var prior=JsonParser.parseString(Files.readString(file)).getAsJsonObject();return prior.get("uuid").equals(event.get("uuid"))&&prior.get("kind").equals(event.get("kind"));}catch(NoSuchFileException alreadyAcknowledged){return true;}}
   tmp=Files.createTempFile(directory,id+"-",".pending");byte[] bytes=event.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
   try(var channel=java.nio.channels.FileChannel.open(tmp,StandardOpenOption.WRITE)){var buffer=java.nio.ByteBuffer.wrap(bytes);while(buffer.hasRemaining())channel.write(buffer);channel.force(true);}
   Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);return true;
  }catch(Exception unavailable){warning();return false;}finally{if(tmp!=null)try{Files.deleteIfExists(tmp);}catch(Exception ignored){}}
 }
 private void persist()throws Exception{
  Files.createDirectories(directory);JsonObject event;while((event=captured.peek())!=null){
   String id=event.get("eventId").getAsString();Path file=directory.resolve(id+".json"),tmp=directory.resolve(id+".tmp");
   Files.writeString(tmp,event.toString(),StandardOpenOption.CREATE,StandardOpenOption.TRUNCATE_EXISTING);
   Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);captured.poll();
  }
 }
 private void drain(){
  try{persist();if(closing)return;try(var files=Files.list(directory)){
   for(Path path:files.filter(p->p.getFileName().toString().matches("[a-f0-9-]{36}\\.json")).sorted(Comparator.comparingLong(p->p.toFile().lastModified())).limit(16).toList()){
    if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)||Files.size(path)>2048){warning();continue;}
    try{
     var event=JsonParser.parseString(Files.readString(path)).getAsJsonObject();var reply=api.questEvent(event);
     if(!event.get("eventId").getAsString().equals(reply.get("eventId").getAsString()))throw new IllegalStateException("Quest receipt mismatch");
     Files.delete(path);
    }catch(Exception unavailable){Files.setLastModifiedTime(path,java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis()));warning();}
   }
  }}catch(Exception unavailable){warning();}
 }
 private void warning(){long now=System.currentTimeMillis();if(now-lastWarning>300000){lastWarning=now;plugin.getLogger().warning("Quest observations remain queued until the central service confirms their original receipts.");}}
 public void close(){closing=true;try{worker.submit(()->{try{persist();}catch(Exception failure){warning();}}).get(5,TimeUnit.SECONDS);}catch(Exception failure){warning();}finally{worker.shutdown();}}
}
