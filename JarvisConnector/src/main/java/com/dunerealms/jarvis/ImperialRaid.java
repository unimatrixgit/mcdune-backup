package com.dunerealms.jarvis;

import static com.dunerealms.jarvis.NativeReflection.call;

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

/**
 * Standalone Imperial raid: a clan orders a Sardaukar raiding party against a rival clan's Home Block.
 * The party is allied to the ordering clan, never touches blocks, and is only a diversion; looting is
 * ordinary player behaviour. Clan identity comes from the native MedievalFactions roster that JARVIS
 * already mirrors, read by reflection like the other adapters. The fee is NOT charged here: it belongs
 * to the banked clan decision that will call {@link #order}.
 */
final class ImperialRaid implements Listener, CommandExecutor, TabCompleter {
 private final JavaPlugin plugin;
 private final NamespacedKey raidKey,ordererKey,captainKey;
 private final ImperialRaidPlan.Settings settings;
 private final ImperialRaidPlan.Ledger ledger=new ImperialRaidPlan.Ledger();
 private final File store;
 private final Map<String,Raid> raids=new HashMap<>(); // keyed by raid id
 private final Object factions;
 private int task=-1;

 /** Everything about one raid in flight. */
 private static final class Raid{
  final String id=UUID.randomUUID().toString(),ordererId,targetId,ordererName,targetName;
  final UUID world;final double x,y,z;final long startsAt;final int link;long endsAt;boolean started;boolean ending;long retreatAt;
  final List<UUID> units=new ArrayList<>();
  Raid(String ordererId,String ordererName,String targetId,String targetName,Location home,long startsAt,long endsAt,int link){
   this.ordererId=ordererId;this.ordererName=ordererName;this.targetId=targetId;this.targetName=targetName;
   world=home.getWorld().getUID();x=home.getX();y=home.getY();z=home.getZ();this.startsAt=startsAt;this.endsAt=endsAt;this.link=link;
  }
  Location home(){World w=Bukkit.getWorld(world);return w==null?null:new Location(w,x,y,z);}
 }

 ImperialRaid(JavaPlugin plugin)throws ReflectiveOperationException{
  this.plugin=plugin;
  var mf=Bukkit.getPluginManager().getPlugin("MedievalFactions");
  if(mf==null||!mf.isEnabled())throw new IllegalStateException("MedievalFactions unavailable");
  factions=call(call(mf,"getServices"),"getFactionService");
  raidKey=new NamespacedKey(plugin,"imperial_raid");ordererKey=new NamespacedKey(plugin,"imperial_raid_orderer");captainKey=new NamespacedKey(plugin,"imperial_raid_captain");
  var c=plugin.getConfig();var d=ImperialRaidPlan.Settings.defaults();
  settings=new ImperialRaidPlan.Settings(
   c.getLong("raid.notice-seconds",d.noticeMs()/1000)*1000,c.getLong("raid.duration-seconds",d.durationMs()/1000)*1000,
   c.getLong("raid.orderer-cooldown-seconds",d.ordererCooldownMs()/1000)*1000,c.getLong("raid.target-cooldown-seconds",d.targetCooldownMs()/1000)*1000,
   c.getInt("raid.min-defenders-online",d.minDefendersOnline()),c.getInt("raid.base-raiders",d.baseRaiders()),
   c.getInt("raid.raiders-per-defender",d.perDefender()),c.getInt("raid.max-raiders",d.maxRaiders()),c.getLong("raid.base-fee",d.baseFee()),c.getLong("raid.fee-step",d.feeStep()));
  store=new File(plugin.getDataFolder(),"imperial-raids.yml");load();
  Bukkit.getPluginManager().registerEvents(this,plugin);
  var command=plugin.getCommand("clanraid");if(command!=null){command.setExecutor(this);command.setTabCompleter(this);}
  task=Bukkit.getScheduler().runTaskTimer(plugin,this::tick,20L,20L).getTaskId();
 }

 void close(){if(task>=0)Bukkit.getScheduler().cancelTask(task);for(var raid:new ArrayList<>(raids.values()))despawn(raid);raids.clear();}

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
 private List<Player> onlineOf(String clanId){var out=new ArrayList<Player>();for(var p:Bukkit.getOnlinePlayers())if(inClan(p,clanId))out.add(p);return out;}

 // ---- ordering ----
 /** Called by the command now and by the banked clan decision later. Main thread only. */
 String order(Player leader,String targetName){
  if(!Bukkit.isPrimaryThread())throw new IllegalStateException("Order raids on the server thread");
  try{
   Object mine=factionOf(leader.getUniqueId());if(mine==null)return "You are not in a clan.";
   Object target=factionByName(targetName);if(target==null)return "No clan called '"+targetName+"'.";
   Location home=homeOf(target);long now=System.currentTimeMillis();
   String mineId=idOf(mine),targetId=idOf(target);int defenders=onlineOf(targetId).size();
   var verdict=ledger.check(settings,mineId,targetId,home!=null,defenders,now);
   switch(verdict){
    case SAME_CLAN:return "You cannot raid your own clan.";
    case NO_TARGET_HOME:return "That clan has no registered Home Block here.";
    case RAID_ALREADY_ACTIVE:return "That clan is already under raid.";
    case ORDERER_COOLDOWN:return "Your clan must wait "+ImperialRaidPlan.format(ledger.ordererCooldownLeft(settings,mineId,now))+" before ordering another raid.";
    case TARGET_PROTECTED:return "That clan was raided recently; try again in "+ImperialRaidPlan.format(ledger.targetCooldownLeft(settings,targetId,now))+".";
    case TOO_FEW_DEFENDERS:return "Too few of that clan are online to be raided.";
    default:break;
   }
   long fee=ledger.fee(settings,mineId,targetId,now);int link=ledger.level(mineId,targetId,now);
   var raid=new Raid(mineId,nameOf(mine),targetId,nameOf(target),home,now+settings.noticeMs(),now+settings.noticeMs()+settings.durationMs(),link);
   ledger.accept(settings,mineId,targetId,now,plugin.getConfig().getInt("raid.war-after-retaliations",3));save();raids.put(raid.id,raid);
   var notice=Component.text("IMPERIAL RAID",NamedTextColor.GOLD).append(Component.text(" — Sardaukar are inbound for "+raid.targetName+" in "+ImperialRaidPlan.format(settings.noticeMs())+".",NamedTextColor.GRAY));
   for(var p:onlineOf(targetId))p.sendMessage(notice);
   for(var p:onlineOf(mineId))p.sendMessage(Component.text("The Sardaukar answer your order. Hit "+raid.targetName+" while they are busy. They will not touch your clan.",NamedTextColor.GOLD));
   plugin.getLogger().info("Imperial raid ordered by "+leader.getName()+": "+raid.ordererName+" -> "+raid.targetName);
   return "Raid ordered against "+raid.targetName+". Sardaukar arrive in "+ImperialRaidPlan.format(settings.noticeMs())+". Fee due to taxes: "+fee+" DM"+(link>0?" (retaliation #"+link+")":"")+" — not charged by this build.";
  }catch(ReflectiveOperationException|RuntimeException failure){
   plugin.getLogger().warning("Imperial raid order failed: "+failure.getClass().getSimpleName()+": "+failure.getMessage());
   return "The clan registry is unavailable right now.";
  }
 }

 // ---- timeline ----
 private void tick(){
  long now=System.currentTimeMillis();
  for(var raid:new ArrayList<>(raids.values())){
   long left=raid.startsAt-now;
   if(!raid.started){
    for(long milestone:ImperialRaidPlan.COUNTDOWN)if(ImperialRaidPlan.crossed(left+1000,left,milestone))for(var p:onlineOf(raid.targetId))p.sendActionBar(Component.text("Sardaukar raid in "+ImperialRaidPlan.format(left),NamedTextColor.GOLD));
    if(left<=0)start(raid);
   }else if(raid.ending){
    if(now>=raid.retreatAt)finish(raid,"The Sardaukar withdraw.");
   }else if(now>=raid.endsAt)finish(raid,"The Sardaukar withdraw.");
   else if(allDown(raid))finish(raid,"The Sardaukar party has fallen.");
  }
 }
 private boolean allDown(Raid raid){for(var id:raid.units){var e=Bukkit.getEntity(id);if(e!=null&&e.isValid()&&!e.isDead())return false;}return true;}

 private void start(Raid raid){
  Location home=raid.home();if(home==null||!home.getWorld().isChunkLoaded(home.getBlockX()>>4,home.getBlockZ()>>4)&&!home.getChunk().load()){finish(raid,"The raid was called off.");return;}
  raid.started=true;
  int defenders=onlineOf(raid.targetId).size();
  var party=ImperialRaidPlan.party(ImperialRaidPlan.raiderCount(settings,defenders));
  var random=new Random();double base=random.nextDouble()*Math.PI*2;
  for(int i=0;i<party.size();i++){
   double angle=base+i*(Math.PI*2/party.size()),radius=14+random.nextInt(5);
   Location at=home.clone().add(Math.cos(angle)*radius,0,Math.sin(angle)*radius);
   at.setY(home.getWorld().getHighestBlockYAt(at)+1);
   var slot=party.get(i);var entity=spawn(raid,at,slot);if(entity!=null)raid.units.add(entity.getUniqueId());
  }
  home.getWorld().strikeLightningEffect(home);
  home.getWorld().playSound(home,Sound.EVENT_RAID_HORN,64f,0.8f);
  var title=Title.title(Component.text("IMPERIAL RAID",NamedTextColor.GOLD),Component.text("The Sardaukar have come for "+raid.targetName,NamedTextColor.GRAY));
  for(var p:onlineOf(raid.targetId))p.showTitle(title);
  for(var p:onlineOf(raid.ordererId))p.sendMessage(Component.text("The Sardaukar have arrived at "+raid.targetName+". Move now.",NamedTextColor.GOLD));
  int threshold=plugin.getConfig().getInt("raid.war-after-retaliations",3);boolean war=threshold>0&&raid.link>=threshold;
  if(war)plugin.getLogger().warning("Imperial raid feud reached retaliation "+raid.link+": "+raid.ordererName+" -> "+raid.targetName+" meets the war threshold. This build does not declare the war; a listener or the war service must.");
  Bukkit.getPluginManager().callEvent(new ImperialRaidStartEvent(raid.ordererId,raid.targetId,home,raid.link,war));
 }

 private Raider spawn(Raid raid,Location at,ImperialRaidPlan.Slot slot){
  Class<? extends Raider> type=slot.ranged()?Pillager.class:Vindicator.class;
  return at.getWorld().spawn(at,type,r->{
   r.setCanJoinRaid(false);r.setRemoveWhenFarAway(false);r.setPersistent(false);
   var data=r.getPersistentDataContainer();data.set(raidKey,PersistentDataType.STRING,raid.id);data.set(ordererKey,PersistentDataType.STRING,raid.ordererId);
   var gear=r.getEquipment();
   if(slot.captain()){
    data.set(captainKey,PersistentDataType.BYTE,(byte)1);
    r.customName(Component.text("Sardaukar Commander",NamedTextColor.GOLD));r.setCustomNameVisible(true);r.setPatrolLeader(true);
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
  despawn(raid);raids.remove(raid.id);ledger.finish(raid.targetId);
  for(var p:onlineOf(raid.targetId))p.sendMessage(Component.text(message,NamedTextColor.GRAY));
  for(var p:onlineOf(raid.ordererId))p.sendMessage(Component.text(message,NamedTextColor.GRAY));
 }
 private void despawn(Raid raid){for(var id:raid.units){var e=Bukkit.getEntity(id);if(e!=null)e.remove();}raid.units.clear();}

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
  if(!(event.getTarget() instanceof Player player)||orderer!=null&&inClan(player,orderer))event.setCancelled(true);
 }
 /** Stray bolts and blows must not hurt the ordering clan either. */
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
 public void onDamage(EntityDamageByEntityEvent event){
  Entity source=event.getDamager();
  if(source instanceof Projectile projectile&&projectile.getShooter() instanceof Entity shooter)source=shooter;
  if(!isRaider(source)||!(event.getEntity() instanceof Player victim))return;
  String orderer=source.getPersistentDataContainer().get(ordererKey,PersistentDataType.STRING);
  if(orderer!=null&&inClan(victim,orderer))event.setCancelled(true);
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
  if(!e.getPersistentDataContainer().has(captainKey,PersistentDataType.BYTE))return;
  Raid raid=raidOf(e);if(raid==null||raid.ending)return;
  raid.ending=true;raid.retreatAt=System.currentTimeMillis()+20_000L;
  for(var item:reward())event.getDrops().add(item);
  var killer=e.getKiller();
  var message=Component.text("The Sardaukar Commander has fallen"+(killer!=null?" to "+killer.getName():"")+". The party retreats.",NamedTextColor.GOLD);
  for(var p:onlineOf(raid.targetId))p.sendMessage(message);
  for(var p:onlineOf(raid.ordererId))p.sendMessage(message);
 }
 private List<ItemStack> reward(){
  var out=new ArrayList<ItemStack>();
  for(String row:plugin.getConfig().getStringList("raid.reward")){
   String[] part=row.split(":");Material m=Material.matchMaterial(part[0]);if(m==null)continue;
   int amount=part.length>1?Math.max(1,Math.min(64,parseInt(part[1]))):1;out.add(new ItemStack(m,amount));
  }
  if(out.isEmpty()){out.add(new ItemStack(Material.GOLD_INGOT,8));out.add(new ItemStack(Material.NETHERITE_SCRAP,1));}
  return out;
 }
 private static int parseInt(String value){try{return Integer.parseInt(value.trim());}catch(NumberFormatException invalid){return 1;}}

 // ---- command ----
 @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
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
   sender.sendMessage(order(player,String.join(" ",Arrays.copyOfRange(args,1,args.length))));return true;
  }
  sender.sendMessage("/clanraid order <clan> | status | cancel");return true;
 }
 @Override public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args){
  if(args.length==1)return List.of("order","status","cancel");
  if(args.length>=2&&args[0].equalsIgnoreCase("order")){String prefix=String.join(" ",Arrays.copyOfRange(args,1,args.length)).toLowerCase();var out=new ArrayList<String>();for(var n:factionNames())if(n.toLowerCase().startsWith(prefix))out.add(n);return out;}
  return List.of();
 }

 // ---- persistence of cooldowns only; raiders are non-persistent and vanish on restart ----
 private void load(){
  var y=YamlConfiguration.loadConfiguration(store);var ordered=new HashMap<String,Long>();var raided=new HashMap<String,Long>();
  var a=y.getConfigurationSection("ordered");if(a!=null)for(var k:a.getKeys(false))ordered.put(k,a.getLong(k));
  var b=y.getConfigurationSection("raided");if(b!=null)for(var k:b.getKeys(false))raided.put(k,b.getLong(k));
  ledger.restore(ordered,raided);
 }
 private void save(){
  try{var y=new YamlConfiguration();var snap=ledger.snapshot();
   snap.get("ordered").forEach((k,v)->y.set("ordered."+k,v));snap.get("raided").forEach((k,v)->y.set("raided."+k,v));
   plugin.getDataFolder().mkdirs();y.save(store);
  }catch(java.io.IOException failure){plugin.getLogger().warning("Imperial raid cooldowns were not saved: "+failure.getMessage());}
 }
}
