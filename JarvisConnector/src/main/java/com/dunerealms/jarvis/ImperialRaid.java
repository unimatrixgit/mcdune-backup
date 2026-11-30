package com.dunerealms.jarvis;

import static com.dunerealms.jarvis.NativeReflection.call;
import static com.dunerealms.jarvis.NativeReflection.callStatic;

import java.io.File;
import java.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.banner.PatternType;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BannerMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Native execution of centrally accepted raid receipts. Bank, deed, quest and war authority stay in JARVIS. */
final class ImperialRaid implements Listener, CommandExecutor, TabCompleter {
 private final JavaPlugin plugin;
 private final java.util.function.Consumer<ItemStack> stamp;
 private final NamespacedKey raidKey,ordererKey,captainKey;
 private final ImperialRaidPlan.Settings settings;
 private final ImperialRaidJournal journal;
 private java.util.function.BiConsumer<Player,String> orderRequest;
 private java.util.function.BiConsumer<Player,Boolean> pendingRequest;
 private final File store;
 private final Map<String,Raid> raids=new HashMap<>(); // keyed by raid id
 private final Object factions;
 private int task=-1;
 private final RaidWorldGuard protection;

 /** Everything about one raid in flight. */
 private static final class Raid{
  final String id,ordererId,targetId,ordererName,targetName;
  final UUID world;final double x,y,z;final long startsAt;final int link;long endsAt;boolean started;boolean ending;long retreatAt;
  final List<UUID> units=new ArrayList<>();ImperialRaidResolution.Outcome pendingOutcome;long pendingAt;
  Raid(UUID orderId,String ordererId,String ordererName,String targetId,String targetName,Location home,long startsAt,long endsAt,int link){
   this.id=orderId.toString();
   this.ordererId=ordererId;this.ordererName=ordererName;this.targetId=targetId;this.targetName=targetName;
   world=home.getWorld().getUID();x=home.getX();y=home.getY();z=home.getZ();this.startsAt=startsAt;this.endsAt=endsAt;this.link=link;
  }
  Location home(){World w=Bukkit.getWorld(world);return w==null?null:new Location(w,x,y,z);}
 }

 ImperialRaid(JavaPlugin plugin,java.util.function.Consumer<ItemStack> stamp)throws ReflectiveOperationException,java.io.IOException{
  this.plugin=plugin;this.stamp=Objects.requireNonNull(stamp);
  var mf=Bukkit.getPluginManager().getPlugin("MedievalFactions");
  if(mf==null||!mf.isEnabled())throw new IllegalStateException("MedievalFactions unavailable");
  factions=call(call(mf,"getServices"),"getFactionService");
  protection=new RaidWorldGuard();
  raidKey=new NamespacedKey(plugin,"imperial_raid");ordererKey=new NamespacedKey(plugin,"imperial_raid_orderer");captainKey=new NamespacedKey(plugin,"imperial_raid_captain");
  settings=ImperialRaidPlan.Settings.defaults();
  store=new File(plugin.getDataFolder(),"imperial-raids.json");journal=new ImperialRaidJournal(store.toPath());
  recover();
  Bukkit.getPluginManager().registerEvents(this,plugin);
  var command=plugin.getCommand("clanraid");if(command!=null){command.setExecutor(this);command.setTabCompleter(this);}
  task=Bukkit.getScheduler().runTaskTimer(plugin,this::tick,20L,20L).getTaskId();
 }

 void close(){if(task>=0)Bukkit.getScheduler().cancelTask(task);for(var raid:new ArrayList<>(raids.values())){terminal(raid,ImperialRaidResolution.Outcome.INTERRUPTED,System.currentTimeMillis());despawn(raid);}raids.clear();}
 void orderRequests(java.util.function.BiConsumer<Player,String> handler){orderRequest=Objects.requireNonNull(handler);}
 void pendingRequests(java.util.function.BiConsumer<Player,Boolean> handler){pendingRequest=Objects.requireNonNull(handler);}
 ImperialRaidJournal journal(){return journal;}
 private void recover()throws java.io.IOException{
  for(var entry:journal.entries()){
   for(UUID unit:entry.units()){Entity entity=Bukkit.getEntity(unit);if(entity instanceof Raider&&entry.id().toString().equals(entity.getPersistentDataContainer().get(raidKey,PersistentDataType.STRING)))entity.remove();}
   if(entry.phase()==ImperialRaidJournal.Phase.ACCEPTED||entry.phase()==ImperialRaidJournal.Phase.STARTED)journal.terminal(entry.id(),ImperialRaidResolution.Outcome.INTERRUPTED,System.currentTimeMillis(),settings.durationMs());
  }
 }
 private boolean terminal(Raid raid,ImperialRaidResolution.Outcome outcome,long now){
  if(raid.pendingOutcome==null){raid.pendingOutcome=outcome;raid.pendingAt=now;}
  try{journal.terminal(UUID.fromString(raid.id),raid.pendingOutcome,raid.pendingAt,settings.durationMs());raid.pendingOutcome=null;return true;}
  catch(java.io.IOException|RuntimeException failure){plugin.getLogger().warning("Raid terminal journal unavailable: "+failure.getClass().getSimpleName());return false;}
 }


 // ---- clan lookups (native MedievalFactions roster, mirrored by JARVIS) ----
 private Object factionOf(UUID player)throws ReflectiveOperationException{return call(factions,"getFactionByPlayerId",player.toString());}
 private String idOf(Object faction)throws ReflectiveOperationException{return String.valueOf(call(faction,"getId"));}
 private String nameOf(Object faction)throws ReflectiveOperationException{return String.valueOf(call(faction,"getName"));}
 private Object factionByName(String name)throws ReflectiveOperationException{
  for(Object f:(List<?>)call(factions,"getFactions"))if(nameOf(f).equalsIgnoreCase(name))return f;
  return null;
 }
 private List<String> factionNames(){
  try{var out=new ArrayList<String>();for(Object f:(List<?>)call(factions,"getFactions"))out.add(nameOf(f));return out;}catch(ReflectiveOperationException|RuntimeException unavailable){return List.of();}
 }
 /** Home Block position, or null when the clan has none or its world is not loaded. */
 private Location homeOf(Object faction)throws ReflectiveOperationException{
  Object position=call(faction,"getHome");if(position==null)return null;
  Object world=position.getClass().getMethod("getWorldId").invoke(position);
  World w=Bukkit.getWorld(UUID.fromString(String.valueOf(world)));if(w==null)return null;
  double x=((Number)position.getClass().getMethod("getX").invoke(position)).doubleValue(),y=((Number)position.getClass().getMethod("getY").invoke(position)).doubleValue(),z=((Number)position.getClass().getMethod("getZ").invoke(position)).doubleValue();
  return new Location(w,x,y,z);
 }
 private boolean inClan(Player player,String clanId){
  try{Object f=factionOf(player.getUniqueId());return f!=null&&clanId.equals(idOf(f));}catch(ReflectiveOperationException|RuntimeException unknown){return false;}
 }
 private boolean allowedVictim(Player player,String orderer){
  if(orderer==null||orderer.isBlank()||!player.isOnline()||player.getGameMode()==GameMode.CREATIVE||player.getGameMode()==GameMode.SPECTATOR)return false;
  try{Object faction=factionOf(player.getUniqueId());return faction==null||!orderer.equals(idOf(faction));}catch(ReflectiveOperationException|RuntimeException unavailable){return false;}
 }
 private List<Player> onlineOf(String clanId){var out=new ArrayList<Player>();for(var p:Bukkit.getOnlinePlayers())if(inClan(p,clanId))out.add(p);return out;}

 // ---- ordering ----
 /** An authenticated paid bridge receipt is the only production entry. No native bank mutation. */
 record Order(UUID id,String ordererId,String targetId,String ordererName,String targetName,UUID world,double x,double y,double z,long startsAt,int retaliationLevel){}
 boolean preflight(Order order){
  if(!Bukkit.isPrimaryThread())throw new IllegalStateException("Native preflight requires the server thread");
  if(order.ordererId().equals(order.targetId())||order.retaliationLevel()<0||order.retaliationLevel()>3)return false;
  try{Object target=call(factions,"getFactionByFactionId",order.targetId());if(target==null)return false;Location home=homeOf(target);
   return home!=null&&home.getWorld().getUID().equals(order.world())&&home.getBlockX()==(int)Math.floor(order.x())&&home.getBlockY()==(int)Math.floor(order.y())&&home.getBlockZ()==(int)Math.floor(order.z())&&home.getWorld().isChunkLoaded(home.getBlockX()>>4,home.getBlockZ()>>4)&&spawnPoints(home,order.targetId()).size()>=ImperialRaidPlan.raiderCount(settings,onlineOf(order.targetId()).size());
  }catch(ReflectiveOperationException|RuntimeException unavailable){return false;}
 }
 void accepted(Order order,com.google.gson.JsonObject authoritativePaidReceipt)throws java.io.IOException{
  var previous=journal.get(order.id());
  if(previous!=null){journal.accept(order.id(),authoritativePaidReceipt);return;}
  journal.accept(order.id(),authoritativePaidReceipt);
  if(!preflight(order)){journal.terminal(order.id(),ImperialRaidResolution.Outcome.SPAWN_FAILED,System.currentTimeMillis(),settings.durationMs());return;}
  var home=new Location(Bukkit.getWorld(order.world()),order.x(),order.y(),order.z());
  long startsAt=Math.max(order.startsAt(),journal.get(order.id()).warningAt()+settings.noticeMs());
  var raid=new Raid(order.id(),order.ordererId(),order.ordererName(),order.targetId(),order.targetName(),home,startsAt,startsAt+settings.durationMs(),order.retaliationLevel());
  raids.put(raid.id,raid);
  for(var player:onlineOf(raid.targetId))player.sendMessage(Component.text("IMPERIAL RAID - Sardaukar arrive in "+ImperialRaidPlan.format(Math.max(0,raid.startsAt-System.currentTimeMillis()))+".",NamedTextColor.GOLD));
 }

 // ---- timeline ----
 private void tick(){
  long now=System.currentTimeMillis();
  for(var raid:new ArrayList<>(raids.values()))try{
   if(raid.pendingOutcome!=null){if(terminal(raid,raid.pendingOutcome,raid.pendingAt)){despawn(raid);raids.remove(raid.id);}continue;}
   long left=raid.startsAt-now;
   if(!raid.started){
    for(long milestone:ImperialRaidPlan.COUNTDOWN)if(ImperialRaidPlan.crossed(left+1000,left,milestone))for(var p:onlineOf(raid.targetId))p.sendActionBar(Component.text("Sardaukar raid in "+ImperialRaidPlan.format(left),NamedTextColor.GOLD));
    if(left<=0)start(raid);
   }else if(raid.ending){
    if(now>=raid.retreatAt)finish(raid,"The Sardaukar withdraw.");
   }else if(now>=raid.endsAt){if(terminal(raid,ImperialRaidResolution.Outcome.SUCCESS,now))finish(raid,"The Sardaukar withdraw.");}
   else if(allDown(raid))finish(raid,"The Sardaukar party has fallen.");
  }catch(Exception|LinkageError failure){plugin.getLogger().warning("Raid execution interrupted: "+failure.getClass().getSimpleName());terminal(raid,raid.started?ImperialRaidResolution.Outcome.INTERRUPTED:ImperialRaidResolution.Outcome.SPAWN_FAILED,now);finish(raid,"The raid was interrupted safely.");}
 }
 private boolean allDown(Raid raid){for(var id:raid.units){var e=Bukkit.getEntity(id);if(e!=null&&e.isValid()&&!e.isDead())return false;}return true;}

 private void start(Raid raid){
  Location home=raid.home();if(home==null||!home.getWorld().isChunkLoaded(home.getBlockX()>>4,home.getBlockZ()>>4)){finish(raid,"The raid was called off.");return;}
  long started=System.currentTimeMillis();
  int defenders=onlineOf(raid.targetId).size();
  var party=ImperialRaidPlan.party(ImperialRaidPlan.raiderCount(settings,defenders));
  var positions=spawnPoints(home,raid.targetId);
  if(positions.size()<party.size()){terminal(raid,ImperialRaidResolution.Outcome.SPAWN_FAILED,System.currentTimeMillis());finish(raid,"The raid could not arrive safely.");return;}
  for(int i=0;i<party.size()&&i<positions.size();i++){
   var entity=spawn(raid,positions.get(i),party.get(i));
   if(entity!=null&&entity.isValid()){raid.units.add(entity.getUniqueId());try{journal.unit(UUID.fromString(raid.id),entity.getUniqueId());}catch(java.io.IOException failure){entity.remove();finish(raid,"The raid was called off safely.");return;}}
  }
  boolean commander=raid.units.stream().map(Bukkit::getEntity).filter(e->e!=null&&e.isValid()&&!e.isDead()).anyMatch(e->e.getPersistentDataContainer().has(captainKey,PersistentDataType.BYTE));
  if(!commander||raid.units.stream().map(Bukkit::getEntity).filter(e->e!=null&&e.isValid()&&!e.isDead()).count()!=party.size()){terminal(raid,ImperialRaidResolution.Outcome.SPAWN_FAILED,System.currentTimeMillis());finish(raid,"The raid was called off: no commander could arrive safely.");return;}
  started=System.currentTimeMillis();
  try{journal.start(UUID.fromString(raid.id),started);}catch(java.io.IOException failure){finish(raid,"The raid was called off safely.");return;}
  raid.started=true;raid.endsAt=started+settings.durationMs();
  home.getWorld().strikeLightningEffect(home);
  home.getWorld().playSound(home,Sound.EVENT_RAID_HORN,64f,0.8f);
  var title=Title.title(Component.text("IMPERIAL RAID",NamedTextColor.GOLD),Component.text("The Sardaukar have come for "+raid.targetName,NamedTextColor.GRAY));
  for(var p:onlineOf(raid.targetId))p.showTitle(title);
  for(var p:onlineOf(raid.ordererId))p.sendMessage(Component.text("The Sardaukar have arrived at "+raid.targetName+". Move now.",NamedTextColor.GOLD));
  Bukkit.getPluginManager().callEvent(new ImperialRaidStartEvent(raid.ordererId,raid.targetId,home,raid.link,raid.link>=3));
 }

 private List<Location> spawnPoints(Location home,String target){
  List<Location> out=new ArrayList<>();World world=home.getWorld();
  for(int i=0;i<32;i++){
   double angle=i*Math.PI/16;int x=home.getBlockX()+(int)Math.round(Math.cos(angle)*16),z=home.getBlockZ()+(int)Math.round(Math.sin(angle)*16);
   if(!world.isChunkLoaded(x>>4,z>>4))continue;int y=world.getHighestBlockYAt(x,z)+1;
   if(y<world.getMinHeight()+1||y+1>=world.getMaxHeight())continue;var ground=world.getBlockAt(x,y-1,z).getType();
   if(!ground.isSolid()||Set.of(Material.MAGMA_BLOCK,Material.CACTUS,Material.CAMPFIRE,Material.SOUL_CAMPFIRE,Material.POWDER_SNOW).contains(ground)||!world.getBlockAt(x,y,z).isPassable()||!world.getBlockAt(x,y+1,z).isPassable()||world.getBlockAt(x,y,z).isLiquid())continue;
   if(protection.spawn(world.getBlockAt(x,y,z),target))out.add(new Location(world,x+.5,y,z+.5));
  }return out;
 }
 com.google.gson.JsonObject preflightEvidence(ImperialRaidPermit permit){
  if(!preflight(new Order(permit.id(),permit.orderingClan().toString(),permit.targetClan().toString(),permit.orderingName(),permit.targetName(),permit.world(),permit.x(),permit.y(),permit.z(),0,permit.retaliation())))throw new IllegalStateException("Travel to the target's registered world and load its safe home area first");
  var result=new com.google.gson.JsonObject();result.addProperty("worldUuid",permit.world().toString());var p=new com.google.gson.JsonObject();p.addProperty("x",permit.x());p.addProperty("y",permit.y());p.addProperty("z",permit.z());result.add("position",p);result.addProperty("claimRevision",permit.claimRevision());result.addProperty("defendersOnline",onlineOf(permit.targetClan().toString()).size());result.addProperty("spawnable",true);result.addProperty("protected",false);result.addProperty("observedAt",System.currentTimeMillis());return result;
 }
 UUID clanOf(Player player)throws ReflectiveOperationException{Object clan=factionOf(player.getUniqueId());return clan==null?null:UUID.fromString(idOf(clan));}
 UUID clanNamed(String name)throws ReflectiveOperationException{Object clan=factionByName(name);return clan==null?null:UUID.fromString(idOf(clan));}

 private Raider spawn(Raid raid,Location at,ImperialRaidPlan.Slot slot){
  Class<? extends Raider> type=slot.ranged()?Pillager.class:Vindicator.class;
  return at.getWorld().spawn(at,type,r->{
   r.setCanJoinRaid(false);r.setRemoveWhenFarAway(false);r.setPersistent(false);
   var data=r.getPersistentDataContainer();data.set(raidKey,PersistentDataType.STRING,raid.id);data.set(ordererKey,PersistentDataType.STRING,raid.ordererId);
   var gear=r.getEquipment();
   if(slot.captain()){
    data.set(captainKey,PersistentDataType.BYTE,(byte)1);
    r.customName(Component.text("Sardaukar Commander",NamedTextColor.GOLD));r.setCustomNameVisible(true);r.setPatrolLeader(false);
    var hp=r.getAttribute(Attribute.MAX_HEALTH);if(hp!=null){hp.setBaseValue(60);r.setHealth(60);}
    gear.setHelmet(banner());gear.setHelmetDropChance(0f);
   }else{
    r.customName(Component.text("Sardaukar",NamedTextColor.GRAY));r.setCustomNameVisible(false);
   }
   if(slot.ranged())gear.setItemInMainHand(new ItemStack(Material.CROSSBOW));else gear.setItemInMainHand(new ItemStack(Material.IRON_AXE));
   gear.setItemInMainHandDropChance(0f);
   var follow=r.getAttribute(Attribute.FOLLOW_RANGE);if(follow!=null)follow.setBaseValue(32);
  });
 }

 private ItemStack banner(){
  var item=new ItemStack(Material.BLACK_BANNER);var meta=(BannerMeta)item.getItemMeta();
  meta.addPattern(new Pattern(DyeColor.YELLOW,PatternType.BORDER));meta.addPattern(new Pattern(DyeColor.YELLOW,PatternType.CIRCLE));
  meta.displayName(Component.text("Imperial Banner",NamedTextColor.GOLD));item.setItemMeta(meta);return item;
 }

 private void finish(Raid raid,String message){
  boolean recorded=terminal(raid,ImperialRaidResolution.Outcome.CANCELLED,System.currentTimeMillis());
  despawn(raid);if(recorded)raids.remove(raid.id);else{raid.ending=true;raid.retreatAt=Long.MAX_VALUE;}
  for(var p:onlineOf(raid.targetId))p.sendMessage(Component.text(message,NamedTextColor.GRAY));
  for(var p:onlineOf(raid.ordererId))p.sendMessage(Component.text(message,NamedTextColor.GRAY));
 }
 private void despawn(Raid raid){World world=Bukkit.getWorld(raid.world);if(world!=null)for(Entity e:world.getEntities())if(e instanceof Raider&&raid.id.equals(e.getPersistentDataContainer().get(raidKey,PersistentDataType.STRING)))e.remove();raid.units.clear();}

 private Raid raidOf(Entity e){
  String id=e.getPersistentDataContainer().get(raidKey,PersistentDataType.STRING);return id==null?null:raids.get(id);
 }
 private boolean isRaider(Entity e){return e.getPersistentDataContainer().has(raidKey,PersistentDataType.STRING);}

 // ---- rules ----
 /** Never target the ordering clan, and never anything but players. */
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
 public void onTarget(EntityTargetLivingEntityEvent event){
  if(!isRaider(event.getEntity())||event.getTarget()==null)return;
  String orderer=event.getEntity().getPersistentDataContainer().get(ordererKey,PersistentDataType.STRING);
  if(!(event.getTarget() instanceof Player player)||!allowedVictim(player,orderer))event.setCancelled(true);
 }
 /** Stray bolts and blows must not hurt the ordering clan either. */
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
 public void onDamage(EntityDamageByEntityEvent event){
  Entity source=event.getDamager();
  if(source instanceof Projectile projectile&&projectile.getShooter() instanceof Entity shooter)source=shooter;
  if(!isRaider(source))return;
  if(!(event.getEntity() instanceof Player victim)){event.setCancelled(true);return;}
  String orderer=source.getPersistentDataContainer().get(ordererKey,PersistentDataType.STRING);
  if(!allowedVictim(victim,orderer))event.setCancelled(true);
 }
 /** The party is a diversion, not a demolition crew. */
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
 public void onBlockChange(EntityChangeBlockEvent event){if(isRaider(event.getEntity()))event.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
 public void onExplode(EntityExplodeEvent event){if(isRaider(event.getEntity()))event.blockList().clear();}

 @EventHandler
 public void onDeath(EntityDeathEvent event){
  var e=event.getEntity();if(!isRaider(e))return;
  event.getDrops().clear();event.setDroppedExp(0);
  Raid raid=raidOf(e);if(raid==null||!raid.started)return;
  boolean captain=e.getPersistentDataContainer().has(captainKey,PersistentDataType.BYTE);long deathAt=System.currentTimeMillis();
  try{boolean claimed=captain?journal.commanderDeath(UUID.fromString(raid.id),e.getUniqueId(),deathAt,settings.durationMs()):journal.claimDeath(UUID.fromString(raid.id),e.getUniqueId());if(!claimed)return;}
  catch(java.io.IOException failure){
   if(captain){raid.pendingOutcome=deathAt-journal.get(UUID.fromString(raid.id)).startedAt()>=settings.durationMs()?ImperialRaidResolution.Outcome.SUCCESS:ImperialRaidResolution.Outcome.FAILURE;raid.pendingAt=deathAt;despawn(raid);}
   plugin.getLogger().warning("Raid death journal unavailable; no loot issued");return;
  }
  if(captain&&!raid.ending){
   raid.ending=true;raid.retreatAt=deathAt+20_000L;
   var killer=e.getKiller();var message=Component.text("The Sardaukar Commander has fallen"+(killer!=null?" to "+killer.getName():"")+". The party retreats.",NamedTextColor.GOLD);
   for(var p:onlineOf(raid.targetId))p.sendMessage(message);for(var p:onlineOf(raid.ordererId))p.sendMessage(message);
  }
  try{for(int amount:ImperialRaidResolution.deathLoot(captain))event.getDrops().add(ImperialRaidSpice.create(amount,stamp));}
  catch(RuntimeException|LinkageError failure){plugin.getLogger().warning("Raid loot could not be created: "+failure.getClass().getSimpleName());}
 }
 // ---- command ----
 @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
  if(args.length==1&&Set.of("pending","cancel-order").contains(args[0].toLowerCase(Locale.ROOT))){
   if(!(sender instanceof Player player)){sender.sendMessage("Players only.");return true;}
   if(pendingRequest==null)sender.sendMessage("Raid request recovery is unavailable; the original reference is retained.");else pendingRequest.accept(player,args[0].equalsIgnoreCase("cancel-order"));return true;
  }
  if(args.length>=1&&args[0].equalsIgnoreCase("cancel")){
   if(!sender.hasPermission("dunerealms.raid.admin")){sender.sendMessage("No permission.");return true;}
   int count=raids.size();for(var raid:new ArrayList<>(raids.values()))finish(raid,"The raid was called off by staff.");
   sender.sendMessage("Cancelled "+count+" raid(s).");return true;
  }
  if(args.length>=1&&args[0].equalsIgnoreCase("status")){
   if(raids.isEmpty())sender.sendMessage("No active raids.");
   for(var raid:raids.values())sender.sendMessage(raid.ordererName+" -> "+raid.targetName+(raid.started?" (in progress)":" (starts in "+ImperialRaidPlan.format(raid.startsAt-System.currentTimeMillis())+")"));
   return true;
  }
  if(args.length>=2&&args[0].equalsIgnoreCase("order")){
   if(!(sender instanceof Player player)){sender.sendMessage("Players only.");return true;}
   if(!player.hasPermission("dunerealms.raid.order")){sender.sendMessage("No permission.");return true;}
   if(orderRequest==null){sender.sendMessage("The authorised clan-bank raid service is unavailable. No money was taken.");return true;}
   orderRequest.accept(player,String.join(" ",Arrays.copyOfRange(args,1,args.length)));return true;
  }
  sender.sendMessage("/clanraid order <clan> [--account <ID>] | pending | cancel-order | status | cancel");return true;
 }
 @Override public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args){
  if(args.length==1)return List.of("order","pending","cancel-order","status","cancel");
  if(args.length>=2&&args[0].equalsIgnoreCase("order")){String prefix=String.join(" ",Arrays.copyOfRange(args,1,args.length)).toLowerCase();var out=new ArrayList<String>();for(var n:factionNames())if(n.toLowerCase().startsWith(prefix))out.add(n);return out;}
  return List.of();
 }

}
