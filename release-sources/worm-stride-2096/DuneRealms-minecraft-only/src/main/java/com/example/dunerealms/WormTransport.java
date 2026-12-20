package com.example.dunerealms;
import java.util.*;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import io.papermc.paper.entity.TeleportFlag;

/** Native harness steering, one driver and fifteen extra seats on a half-size worm. */
final class WormTransport implements Listener,AutoCloseable {
 static final NamespacedKey OWNER=new NamespacedKey("dunerealms","riding_worm_owner"),SEAT=new NamespacedKey("dunerealms","riding_worm_seat");
 private static final NamespacedKey EI=new NamespacedKey("executableitems","ei-id");
 static final int MAX_RIDERS=16;
 private final Plugin plugin;private final NamespacedKey wild,modelKey;private final Map<UUID,Rig> rigs=new HashMap<>();private final Map<UUID,Integer> actions=new HashMap<>();
 private final class Rig {
  final HappyGhast body;final SandwormModel model;final WormHitboxes hitboxes;final List<ArmorStand> seats=new ArrayList<>();
  Rig(HappyGhast body){this.body=body;WormStride.tame(body);model=new SandwormModel(body.getLocation(),body.getLocation().clone().add(body.getLocation().getDirection()),modelKey,.5);model.tick(body.getLocation());hitboxes=new WormHitboxes(plugin,body,model,.5);hitboxes.tick();body.setInvisible(true);}
  int riders(){return body.getPassengers().size()+seats.stream().mapToInt(s->s.getPassengers().size()).sum();}
  void close(){for(var seat:seats){seat.eject();seat.remove();}hitboxes.close();model.removeNow();body.eject();if(body.isValid()){body.setAI(false);body.setInvisible(false);}}
 }
 private final java.util.function.Consumer<UUID> retireWild;
 private final WormWorldProfile profile;
 WormTransport(Plugin plugin,NamespacedKey wild,NamespacedKey modelKey,java.util.function.Consumer<UUID> retireWild,WormWorldProfile profile){this.profile=profile;this.retireWild=retireWild;this.plugin=plugin;this.wild=wild;this.modelKey=modelKey;Bukkit.getPluginManager().registerEvents(this,plugin);var world=profile.world();if(world!=null)for(var entity:world.getEntities())if(entity instanceof HappyGhast ghast&&owned(ghast))restore(ghast);else if(entity.getPersistentDataContainer().has(SEAT,PersistentDataType.STRING))entity.remove();plugin.getLogger().info("Native worm transport active; half-size model, 16 riders and body damage routing");}
 private static boolean owned(Entity e){return e.getPersistentDataContainer().has(OWNER,PersistentDataType.STRING);}
 private void restore(HappyGhast e){if(e.isValid()&&!rigs.containsKey(e.getUniqueId()))rigs.put(e.getUniqueId(),new Rig(e));}
 void tick(){
  for(var entry:new ArrayList<>(rigs.entrySet())){
   Rig rig=entry.getValue();HappyGhast body=rig.body;if(!body.isValid()||body.isDead()){rig.close();rigs.remove(entry.getKey());continue;}if(!body.isTicking())continue;
   var at=body.getLocation();if(!profile.contains(body.getWorld())){body.eject();continue;}
   int x=at.getBlockX(),z=at.getBlockZ();if(body.getWorld().isChunkLoaded(x>>4,z>>4)){
    double ground=WormStride.floor(body.getWorld(),x,z,body)+1;
    if(Math.abs(at.getY()-ground)>.25){at.setY(ground);body.teleport(at,TeleportFlag.EntityState.RETAIN_PASSENGERS);}
   }
   body.setAI(!body.getPassengers().isEmpty());rig.model.tick(body.getLocation());rig.hitboxes.tick();var positions=rig.model.surfacePositions();
   for(int i=0;i<rig.seats.size()&&!positions.isEmpty();i++){var seat=rig.seats.get(i);if(!seat.isValid())continue;var pos=seatPosition(positions,i);seat.teleport(pos,TeleportFlag.EntityState.RETAIN_PASSENGERS);}
  }
  actions.entrySet().removeIf(e->Bukkit.getPlayer(e.getKey())==null);
 }
 static Location seatPosition(List<Location> positions,int i){var at=positions.get(Math.min(positions.size()-1,1+i/2)).clone();double side=i%2==0?-.32:.32,yaw=Math.toRadians(at.getYaw());return at.add(Math.cos(yaw)*side,.7,Math.sin(yaw)*side);}
 HappyGhast convert(Sniffer body,UUID owner){
  if (!body.isValid() || body.isDead() || !body.getPersistentDataContainer().has(wild,PersistentDataType.BYTE)) return null;
  HappyGhast ghast=body.getWorld().spawn(body.getLocation(),HappyGhast.class,e->{e.setAdult();e.setAgeLock(true);e.setSilent(true);e.setRemoveWhenFarAway(false);e.getPersistentDataContainer().set(OWNER,PersistentDataType.STRING,owner.toString());e.getPersistentDataContainer().set(new NamespacedKey("dunerealms","tamed_from"),PersistentDataType.STRING,body.getUniqueId().toString());e.setCustomName(ChatColor.GOLD+"Tamed Shai-Hulud");e.setCustomNameVisible(true);e.getAttribute(Attribute.SCALE).setBaseValue(.5);e.getAttribute(Attribute.MAX_HEALTH).setBaseValue(250);e.setHealth(250);e.getEquipment().setItem(EquipmentSlot.BODY,new ItemStack(Material.BROWN_HARNESS));});
  if(ghast==null||!ghast.isValid()||ghast.isDead())return null;
  try {
   restore(ghast);
   retireWild.accept(body.getUniqueId());
   return ghast;
  } catch(RuntimeException failure) {
   Rig rig=rigs.remove(ghast.getUniqueId());
   if(rig!=null)rig.close();
   ghast.remove();
   throw failure;
  }
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void interact(PlayerInteractEntityEvent event){
  Entity target=WormHitboxes.target(event.getRightClicked());if(target==null||!profile.contains(target.getWorld()))return;Player player=event.getPlayer();ItemStack held=player.getInventory().getItem(event.getHand());
  String id=held.hasItemMeta()?held.getItemMeta().getPersistentDataContainer().get(EI,PersistentDataType.STRING):null;
  if(target instanceof Sniffer body&&target.getPersistentDataContainer().has(wild,PersistentDataType.BYTE)&&"contaminated_spice_block".equals(id)){
   event.setCancelled(true);if(actions.getOrDefault(player.getUniqueId(),-100)>player.getTicksLived()-5||body.isDead())return;actions.put(player.getUniqueId(),player.getTicksLived());
   HappyGhast ghast=convert(body,player.getUniqueId());
   if(ghast==null)return;
   if(player.getGameMode()!=GameMode.CREATIVE){held.setAmount(held.getAmount()-1);player.getInventory().setItem(event.getHand(),held);}var translator=Bukkit.getPluginManager().getPlugin("JarvisTranslator");if(profile==WormWorldProfile.ARRAKIS&&translator!=null&&translator.isEnabled())try{translator.getClass().getMethod("recordHusbandryActivity",Player.class,String.class,UUID.class,int.class).invoke(translator,player,"husbandry_large_worm",body.getUniqueId(),1);}catch(ReflectiveOperationException failure){translator.getLogger().warning("Large worm quest receipt unavailable");}player.sendMessage(ChatColor.GOLD+"Shai-Hulud is tamed. Right-click to board; up to 16 riders. The owner takes the harness.");return;
  }
  if(!(target instanceof HappyGhast ghast)||!owned(ghast))return;event.setCancelled(true);if(event.getHand()!=EquipmentSlot.HAND||player.isInsideVehicle()||player.isSneaking())return;restore(ghast);Rig rig=rigs.get(ghast.getUniqueId());if(rig==null)return;
  if(rig.riders()>=MAX_RIDERS){player.sendMessage(ChatColor.RED+"All 16 worm seats are occupied.");return;}
  if(player.getUniqueId().toString().equals(ghast.getPersistentDataContainer().get(OWNER,PersistentDataType.STRING))&&ghast.getPassengers().isEmpty()){ghast.setAI(true);ghast.addPassenger(player);return;}
  ArmorStand seat=rig.seats.stream().filter(e->e.isValid()&&e.getPassengers().isEmpty()).findFirst().orElse(null);
  if(seat==null){if(rig.seats.size()>=MAX_RIDERS-1)return;var positions=rig.model.surfacePositions();var at=positions.isEmpty()?ghast.getLocation():seatPosition(positions,rig.seats.size());seat=at.getWorld().spawn(at,ArmorStand.class,e->{e.setVisible(false);e.setSmall(true);e.setMarker(true);e.setGravity(false);e.setInvulnerable(true);e.setSilent(true);e.setPersistent(false);e.getPersistentDataContainer().set(SEAT,PersistentDataType.STRING,ghast.getUniqueId().toString());});if(seat==null)return;rig.seats.add(seat);}
  seat.addPassenger(player);
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void placement(BlockPlaceEvent e){var item=e.getItemInHand();if(item.hasItemMeta()&&"contaminated_spice_block".equals(item.getItemMeta().getPersistentDataContainer().get(EI,PersistentDataType.STRING)))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void suffocation(EntityDamageEvent e){if(owned(e.getEntity())&&e.getCause()==EntityDamageEvent.DamageCause.SUFFOCATION)e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void portal(EntityTeleportEvent e){if(owned(e.getEntity())&&e.getTo()!=null&&profile.contains(e.getEntity().getWorld())&&!profile.contains(e.getTo().getWorld()))e.setCancelled(true);}
 @EventHandler public void load(com.destroystokyo.paper.event.entity.EntityAddToWorldEvent e){if(e.getEntity() instanceof HappyGhast ghast&&profile.contains(ghast.getWorld())&&owned(ghast))Bukkit.getScheduler().runTask(plugin,()->restore(ghast));}
 @EventHandler public void death(EntityDeathEvent e){if(profile.contains(e.getEntity().getWorld())&&owned(e.getEntity())){e.getDrops().clear();e.setDroppedExp(0);Rig rig=rigs.remove(e.getEntity().getUniqueId());if(rig!=null)rig.close();}}
 @Override public void close(){HandlerList.unregisterAll(this);rigs.values().forEach(Rig::close);rigs.clear();actions.clear();}
}
