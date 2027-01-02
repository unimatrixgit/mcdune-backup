package com.dunerealms.jarvis;
import java.util.*;
import java.util.function.Consumer;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import static com.dunerealms.jarvis.NativeReflection.*;

/** Upgrades the existing Core producer; never creates an independent spawn loop. */
final class SpiceRaiderMining implements Listener,AutoCloseable {
 private static final NamespacedKey CORE=new NamespacedKey("dunerealms","spice_raider"),OWN=new NamespacedKey("dunerealms","spice_raider_pillager"),CARRIED=new NamespacedKey("dunerealms","raider_spice"),DIG=new NamespacedKey("dunerealms","raider_next_dig"),MARK=new NamespacedKey("dunerealms","generated_spice_deposit");
 private final JavaPlugin plugin;private final Consumer<org.bukkit.inventory.ItemStack> stamp;private final Map<UUID,Scan> scans=new HashMap<>();private final BukkitTask task;
 private final RaidWorldGuard protection;private final org.bukkit.plugin.Plugin terrain;private final java.lang.reflect.Method provenance;private final Set<UUID> converting=new HashSet<>(),digging=new HashSet<>();
 private record Restoration(UUID world,int x,int y,int z,long due){}
 private final PriorityQueue<Restoration> restorations=new PriorityQueue<>(java.util.Comparator.comparingLong(Restoration::due));
 private final Set<Restoration> queuedRestorations=new HashSet<>();
 private void queue(Restoration r){if(restorations.size()<4096&&queuedRestorations.add(r))restorations.add(r);}
 private static final class Scan {final Location origin;int cursor;long nextScan;Block best;double distance=Double.MAX_VALUE;Scan(Location p){origin=p.clone();}}
 SpiceRaiderMining(JavaPlugin plugin,Consumer<org.bukkit.inventory.ItemStack> stamp)throws Exception{
  this.plugin=plugin;this.stamp=stamp;
  protection=new RaidWorldGuard();terrain=Bukkit.getPluginManager().getPlugin("DuneTerrain");if(terrain==null||!terrain.isEnabled())throw new IllegalStateException("Terrain provenance required");provenance=terrain.getClass().getMethod("isGeneratedSpiceDeposit",Block.class);
  Bukkit.getPluginManager().registerEvents(this,plugin);task=Bukkit.getScheduler().runTaskTimer(plugin,this::tick,20,20);
  World arrakis=Bukkit.getWorld("arrakis");if(arrakis!=null){for(Chunk chunk:arrakis.getLoadedChunks())readRestorations(chunk);for(Zombie zombie:arrakis.getEntitiesByClass(Zombie.class))if(core(zombie))spawning(new CreatureSpawnEvent(zombie,CreatureSpawnEvent.SpawnReason.CUSTOM));}
 }
 private static boolean own(Entity entity){return !entity.hasMetadata("NPC")&&!entity.getPersistentDataContainer().has(new NamespacedKey("dunerealms","quest_character"),PersistentDataType.STRING)&&entity.getPersistentDataContainer().has(OWN,PersistentDataType.BYTE);}
 private static boolean core(Entity entity){return entity.getPersistentDataContainer().has(CORE,PersistentDataType.BYTE);}
 private boolean wilderness(Block block){return protection.wilderness(block);}
 private boolean authentic(Block block){
  if(block.getType()!=Material.SUSPICIOUS_SAND||!block.getWorld().getName().equals("arrakis")||!block.getWorld().isChunkLoaded(block.getX()>>4,block.getZ()>>4))return false;
  try{return terrain.isEnabled()&&Boolean.TRUE.equals(provenance.invoke(terrain,block));}catch(Exception unavailable){return false;}
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void spawning(CreatureSpawnEvent event){
  var original=event.getEntity();if(!(original instanceof Zombie)||original.hasMetadata("NPC")||original.getPersistentDataContainer().has(new NamespacedKey("dunerealms","quest_character"),PersistentDataType.STRING)||!core(original)||!original.getWorld().getName().equals("arrakis"))return;
  var producer=Bukkit.getPluginManager().getPlugin("DuneCore");if(!(producer instanceof JavaPlugin corePlugin)||!producer.isEnabled())return;
  int cap=Math.max(0,corePlugin.getConfig().getInt("spice-raiders.max-per-world",12));
  long count=original.getWorld().getLivingEntities().stream().filter(e->!e.getUniqueId().equals(original.getUniqueId())&&core(e)).count();
  if(count>=cap){event.setCancelled(true);return;}
  if(!converting.add(original.getUniqueId()))return;
  Bukkit.getScheduler().runTask(plugin,()->{
   converting.remove(original.getUniqueId());if(!original.isValid()||original.isDead())return;
   Location at=original.getLocation();Vindicator replacement=at.getWorld().spawn(at,Vindicator.class,r->{
    r.getPersistentDataContainer().set(CORE,PersistentDataType.BYTE,(byte)1);r.getPersistentDataContainer().set(OWN,PersistentDataType.BYTE,(byte)1);
    r.setCanJoinRaid(false);r.setPatrolLeader(false);r.setRemoveWhenFarAway(true);r.setPersistent(false);r.setCanPickupItems(false);
    r.customName(net.kyori.adventure.text.Component.text("Sardaukar Spice Raider"));
    r.getEquipment().setItemInMainHand(GoldmemberShovel.create(stamp));r.getEquipment().setItemInMainHandDropChance(0);
    for(var attr:List.of(org.bukkit.attribute.Attribute.MAX_HEALTH,org.bukkit.attribute.Attribute.ATTACK_DAMAGE,org.bukkit.attribute.Attribute.MOVEMENT_SPEED)){var to=r.getAttribute(attr);var from=original.getAttribute(attr);if(to!=null&&from!=null)to.setBaseValue(from.getBaseValue());}
    var health=r.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);if(health!=null)r.setHealth(Math.min(original.getHealth(),health.getValue()));
   });
   if(replacement.isValid()){original.remove();scans.put(replacement.getUniqueId(),new Scan(at));}
  });
 }
 private void tick(){
  World world=Bukkit.getWorld("arrakis");if(world==null)return;int budget=SpiceRaiderPolicy.SCAN_BUDGET;long now=world.getFullTime();Set<UUID> active=new HashSet<>();
  for(Vindicator mob:world.getEntitiesByClass(Vindicator.class)){
   if(!own(mob)||mob.isDead())continue;active.add(mob.getUniqueId());var pdc=mob.getPersistentDataContainer();int carried=pdc.getOrDefault(CARRIED,PersistentDataType.INTEGER,0);
   if(carried>=SpiceRaiderPolicy.MAX_CARRY){mob.remove();continue;}
   if(mob.getTarget() instanceof Player)continue;
   Scan scan=scans.computeIfAbsent(mob.getUniqueId(),id->new Scan(mob.getLocation()));
   if(scan.best==null&&now>=scan.nextScan){
    int side=SpiceRaiderPolicy.SCAN_RADIUS*2+1;
    while(budget>0&&scan.cursor<side*side){budget--;int dx=scan.cursor/side-SpiceRaiderPolicy.SCAN_RADIUS,dz=scan.cursor%side-SpiceRaiderPolicy.SCAN_RADIUS;scan.cursor++;
     int x=scan.origin.getBlockX()+dx,z=scan.origin.getBlockZ()+dz;double d=dx*dx+dz*dz;if(d>SpiceRaiderPolicy.SCAN_RADIUS*SpiceRaiderPolicy.SCAN_RADIUS||d>=scan.distance||!world.isChunkLoaded(x>>4,z>>4))continue;
     Block b=world.getBlockAt(x,world.getHighestBlockYAt(x,z),z);if(authentic(b)&&wilderness(b)){scan.best=b;scan.distance=d;}
    }
    if(scan.cursor==side*side){scan.nextScan=now+600;scan.cursor=0;}
   }
   Block deposit=scan.best;if(deposit==null)continue;
   if(!authentic(deposit)||!wilderness(deposit)){scans.put(mob.getUniqueId(),new Scan(mob.getLocation()));continue;}
   Location target=deposit.getLocation().add(.5,1,.5),here=mob.getLocation();
   if(!SpiceRaiderPolicy.inReach(target.getX()-here.getX(),target.getY()-here.getY(),target.getZ()-here.getZ())){mob.getPathfinder().moveTo(target);continue;}
   if(now<pdc.getOrDefault(DIG,PersistentDataType.LONG,0L))continue;
   if(restorations.size()>=4096)continue;
   var change=new EntityChangeBlockEvent(mob,deposit,Material.AIR.createBlockData());digging.add(mob.getUniqueId());try{Bukkit.getPluginManager().callEvent(change);}finally{digging.remove(mob.getUniqueId());}
   if(!SpiceRaiderPolicy.mine(authentic(deposit),!wilderness(deposit),change.isCancelled(),carried))continue;
   deposit.setType(Material.AIR,false);pdc.set(CARRIED,PersistentDataType.INTEGER,carried+1);pdc.set(DIG,PersistentDataType.LONG,now+80);scan.best=null;mob.swingMainHand();
   // Preserve the existing 120-second renewable raw-deposit mechanic, without overwriting builds.
   int delay=120;var producer=Bukkit.getPluginManager().getPlugin("DuneCore");if(producer instanceof JavaPlugin c)delay=Math.max(1,c.getConfig().getInt("spice-respawn-seconds",120));
   long due=System.currentTimeMillis()+delay*1000L;NamespacedKey respawn=respawnKey(deposit);deposit.getChunk().getPersistentDataContainer().set(respawn,PersistentDataType.LONG,due);
   queue(new Restoration(world.getUID(),deposit.getX(),deposit.getY(),deposit.getZ(),due));
   if(carried==0)for(Player player:world.getPlayers())if(player.getLocation().distanceSquared(here)<=4096)player.sendMessage("A Sardaukar raider is stealing spice near X "+here.getBlockX()+", Z "+here.getBlockZ()+".");
  }
  scans.keySet().retainAll(active);restore(world);
 }
 private static NamespacedKey respawnKey(Block b){return new NamespacedKey("dunerealms","raider_respawn_"+(b.getX()&15)+"_"+b.getY()+"_"+(b.getZ()&15));}
 private void readRestorations(Chunk chunk){for(NamespacedKey key:List.copyOf(chunk.getPersistentDataContainer().getKeys())){
  if(!key.getNamespace().equals("dunerealms")||!key.getKey().startsWith("raider_respawn_"))continue;
  Long due=chunk.getPersistentDataContainer().get(key,PersistentDataType.LONG);if(due==null)continue;
  String[] xyz=key.getKey().substring("raider_respawn_".length()).split("_");if(xyz.length!=3)continue;
  try{int x=Integer.parseInt(xyz[0]),y=Integer.parseInt(xyz[1]),z=Integer.parseInt(xyz[2]);if(x<0||x>15||z<0||z>15||y<chunk.getWorld().getMinHeight()||y>=chunk.getWorld().getMaxHeight())continue;queue(new Restoration(chunk.getWorld().getUID(),chunk.getX()*16+x,y,chunk.getZ()*16+z,due));}catch(NumberFormatException invalid){}
 }}
 private void restore(World world){for(int budget=64;budget>0&&!restorations.isEmpty()&&restorations.peek().due()<=System.currentTimeMillis();budget--){
  Restoration r=restorations.remove();queuedRestorations.remove(r);if(!r.world().equals(world.getUID())||!world.isChunkLoaded(r.x()>>4,r.z()>>4))continue;
  Block b=world.getBlockAt(r.x(),r.y(),r.z());NamespacedKey key=respawnKey(b);Long current=b.getChunk().getPersistentDataContainer().get(key,PersistentDataType.LONG);if(current==null||current!=r.due())continue;
  b.getChunk().getPersistentDataContainer().remove(key);
  if(b.getType()==Material.AIR&&wilderness(b)){b.setType(Material.SUSPICIOUS_SAND,false);if(b.getState() instanceof TileState tile){tile.getPersistentDataContainer().set(MARK,PersistentDataType.BYTE,(byte)1);tile.update(true,false);}}
 }}
 @EventHandler public void loaded(org.bukkit.event.world.ChunkLoadEvent event){if(event.getWorld().getName().equals("arrakis"))readRestorations(event.getChunk());}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void placed(BlockPlaceEvent e){if(e.getBlock().getWorld().getName().equals("arrakis"))e.getBlock().getChunk().getPersistentDataContainer().remove(respawnKey(e.getBlock()));}
 @EventHandler(priority=EventPriority.HIGHEST) public void death(EntityDeathEvent event){if(!own(event.getEntity()))return;var pdc=event.getEntity().getPersistentDataContainer();int carried=SpiceRaiderPolicy.deathLoot(pdc.getOrDefault(CARRIED,PersistentDataType.INTEGER,0));pdc.set(CARRIED,PersistentDataType.INTEGER,0);event.getDrops().clear();event.setDroppedExp(0);if(carried>0)event.getDrops().add(ImperialRaidSpice.create(carried,stamp));scans.remove(event.getEntity().getUniqueId());}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void target(EntityTargetLivingEntityEvent e){if(own(e.getEntity())&&e.getTarget()!=null&&(!(e.getTarget() instanceof Player p)||p.getGameMode()==GameMode.CREATIVE||p.getGameMode()==GameMode.SPECTATOR||p.getLocation().distanceSquared(e.getEntity().getLocation())>100))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void terrain(EntityChangeBlockEvent e){if(own(e.getEntity())&&!digging.contains(e.getEntity().getUniqueId()))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void damage(EntityDamageByEntityEvent e){if(own(e.getDamager())&&(!(e.getEntity() instanceof Player p)||p.getGameMode()==GameMode.CREATIVE||p.getGameMode()==GameMode.SPECTATOR))e.setCancelled(true);}
 @Override public void close(){task.cancel();HandlerList.unregisterAll(this);World world=Bukkit.getWorld("arrakis");if(world!=null)for(Vindicator mob:world.getEntitiesByClass(Vindicator.class))if(own(mob))mob.remove();scans.clear();converting.clear();digging.clear();restorations.clear();queuedRestorations.clear();}
}
