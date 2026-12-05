package com.example.duneterrain;

import java.util.*;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/** Armadillo locomotion, defensive curling and native breeding, with a separate, real jerboa model. */
final class JerboaMobs implements Listener {
 static final NamespacedKey KIND=new NamespacedKey("dunerealms","jerboa"),ROLLED=new NamespacedKey("dunerealms","jerboa_mother_rolled");
 private static final NamespacedKey EI=new NamespacedKey("executableitems","ei-id");
 static final double SPEED=.34, MOTHER_CHANCE=.005;
 private final Plugin plugin;
 private final ArrakisEcology.Items items;
 private final java.util.function.DoubleSupplier random;
 private final Set<UUID> replacing=new HashSet<>();
 private final Map<UUID,UUID> retaliation=new HashMap<>();
 private final Map<UUID,Long> lastHurt=new HashMap<>();
 private final Map<UUID,Long> instantFeeds=new HashMap<>();
 private final FaunaModels models;
 private long ticks;
 JerboaMobs(Plugin plugin,ArrakisEcology.Items items,java.util.function.DoubleSupplier random){this.plugin=plugin;this.items=items;this.random=random;models=new FaunaModels(plugin);}
 void start(){models.reset();Bukkit.getPluginManager().registerEvents(this,plugin);Bukkit.getScheduler().runTaskTimer(plugin,this::maintain,1,4);}
 static boolean isJerboa(Entity e){return e.getPersistentDataContainer().has(KIND,PersistentDataType.BYTE);}
 static boolean mother(Entity e){return e.getPersistentDataContainer().getOrDefault(KIND,PersistentDataType.BYTE,(byte)0)==2;}
 private static boolean arrakis(Entity e){return e.getWorld().getName().equalsIgnoreCase("arrakis");}
 private static String itemId(ItemStack item){return item==null||!item.hasItemMeta()?null:item.getItemMeta().getPersistentDataContainer().get(EI,PersistentDataType.STRING);}
 private static void prepare(Armadillo cat,int age){cat.getPersistentDataContainer().set(KIND,PersistentDataType.BYTE,(byte)1);cat.setAge(age);cat.setSilent(true);cat.setRemoveWhenFarAway(true);cat.customName(Component.text("Jerboa",NamedTextColor.YELLOW));var speed=cat.getAttribute(Attribute.MOVEMENT_SPEED);if(speed!=null)speed.setBaseValue(SPEED);var health=cat.getAttribute(Attribute.MAX_HEALTH);if(health!=null){health.setBaseValue(3);cat.setHealth(3);}}
 private Armadillo spawn(Location at,int age){return at.getWorld().spawn(at,Armadillo.class,c->prepare(c,age));}
 void replace(Rabbit rabbit){
  if(!rabbit.isValid()||rabbit.hasMetadata("NPC")||!replacing.add(rabbit.getUniqueId()))return;
  try{Armadillo cat=spawn(rabbit.getLocation(),rabbit.getAge());if(!cat.isValid())return;
   cat.setFireTicks(rabbit.getFireTicks());cat.setHealth(Math.min(rabbit.getHealth(),cat.getAttribute(Attribute.MAX_HEALTH).getValue()));rabbit.remove();
  }finally{replacing.remove(rabbit.getUniqueId());}
 }
 void migrate(Cat old){
  Armadillo replacement=spawn(old.getLocation(),old.getAge());if(!replacement.isValid())return;replacement.setFireTicks(old.getFireTicks());replacement.setHealth(Math.min(3,old.getHealth()));replacement.customName(old.customName());if(old.getPersistentDataContainer().has(ROLLED,PersistentDataType.BYTE))replacement.getPersistentDataContainer().set(ROLLED,PersistentDataType.BYTE,(byte)1);old.remove();
 }
 private void maintain(){
  World world=Bukkit.getWorld("arrakis");if(world==null)return;
  var valid=new HashSet<UUID>();
  for(var entity:world.getLivingEntities()){
   if(entity instanceof Rabbit rabbit){replace(rabbit);continue;}
   if(entity instanceof Cat cat&&isJerboa(cat)){migrate(cat);continue;}
   if(isJerboa(entity)){
    valid.add(entity.getUniqueId());entity.setSilent(true);boolean curled=entity instanceof Armadillo a&&a.getState()!=Armadillo.State.IDLE;
    String model=curled?"jerboa_curled":entity.getVelocity().lengthSquared()>.001?(ticks/4%2==0?"jerboa_walk_left":"jerboa_walk_right"):"jerboa";
    if(entity instanceof Armadillo armadillo){
     var speed=armadillo.getAttribute(Attribute.MOVEMENT_SPEED);
     if(speed!=null&&speed.getBaseValue()==.225)speed.setBaseValue(SPEED);
     if(curled&&!recentlyHurt(armadillo))armadillo.rollOut();
     if(!curled&&armadillo.getLoveModeTicks()==0)scurry(armadillo);
    }
    models.track(entity,model,entity instanceof Armadillo c&&!c.isAdult()?.48:mother(entity)?2:1);
    if(!curled&&random.getAsDouble()<.01)entity.getWorld().playSound(entity.getLocation(),"dunerealms:jerboa.idle",SoundCategory.NEUTRAL,.35f,mother(entity)?.8f:1.1f);
    if(entity instanceof Armadillo cat){if(cat.isAdult()&&!cat.getPersistentDataContainer().has(ROLLED,PersistentDataType.BYTE))rollMother(cat);}
    else if(entity instanceof Spider spider){UUID target=retaliation.get(spider.getUniqueId());LivingEntity attacker=target==null?null:Bukkit.getEntity(target) instanceof LivingEntity l?l:null;if(attacker==null||!attacker.isValid()||attacker.isDead()||!attacker.getWorld().equals(world)||attacker.getLocation().distanceSquared(spider.getLocation())>1024){retaliation.remove(spider.getUniqueId());spider.setTarget(null);}else spider.setTarget(attacker);}
   }else if(entity instanceof Wolf&&entity.getPersistentDataContainer().has(new NamespacedKey("dunerealms","tiny_worm_pet"),PersistentDataType.BYTE)){
    valid.add(entity.getUniqueId());models.track(entity,"tiny_worm",((Wolf)entity).isAdult()?.8:.45);
   }
  }
  models.retain(valid);retaliation.keySet().retainAll(valid);lastHurt.keySet().retainAll(valid);instantFeeds.entrySet().removeIf(e->e.getValue()+1000<System.currentTimeMillis());
  if((ticks+=4)%1200==0)for(var adult:world.getEntitiesByClass(Armadillo.class))autoBreed(adult);
 }
 /** Mouse-like movement: bolt away from nearby players in short, jinking dashes, and skitter around when undisturbed. */
 private void scurry(Mob mob){
  if(((ticks/4)+mob.getEntityId())%2!=0)return;
  Location at=mob.getLocation();Player threat=null;double best=36;
  for(Player player:mob.getWorld().getNearbyPlayers(at,6)){if(player.getGameMode()==GameMode.SPECTATOR||player.getGameMode()==GameMode.CREATIVE||player.isSneaking())continue;double d=player.getLocation().distanceSquared(at);if(d<best){best=d;threat=player;}}
  if(threat!=null){
   var away=at.toVector().subtract(threat.getLocation().toVector()).setY(0);
   if(away.lengthSquared()<1e-4)away=new org.bukkit.util.Vector(random.getAsDouble()-.5,0,random.getAsDouble()-.5);
   if(away.lengthSquared()<1e-4)return;
   away.normalize().rotateAroundY((random.getAsDouble()-.5)*.9).multiply(8);
   mob.getPathfinder().moveTo(at.clone().add(away),1.7);return;
  }
  if(random.getAsDouble()<.12&&mob.getPathfinder().getCurrentPath()==null){
   double angle=random.getAsDouble()*Math.PI*2,run=2+random.getAsDouble()*3;
   mob.getPathfinder().moveTo(at.clone().add(Math.cos(angle)*run,0,Math.sin(angle)*run),1.5);
  }
 }
 private boolean recentlyHurt(Entity e){Long at=lastHurt.get(e.getUniqueId());return at!=null&&System.currentTimeMillis()-at<4000;}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void hurt(EntityDamageEvent event){if(event.getEntity() instanceof Armadillo&&arrakis(event.getEntity())&&isJerboa(event.getEntity()))lastHurt.put(event.getEntity().getUniqueId(),System.currentTimeMillis());}
 private void autoBreed(Armadillo adult){
  if(!isJerboa(adult)||!adult.isAdult()||!adult.canBreed()||adult.getLoveModeTicks()>0||!adult.isTicking()||random.getAsDouble()>=.20)return;
  var nearby=adult.getNearbyEntities(8,4,8);
  if(nearby.stream().filter(JerboaMobs::isJerboa).count()>=12)return;
  Location at=adult.getLocation();World world=adult.getWorld();boolean spice=false;
  for(int x=-4;x<=4&&!spice;x++)for(int z=-4;z<=4&&!spice;z++)for(int y=-1;y<=1;y++){
   int bx=at.getBlockX()+x,bz=at.getBlockZ()+z;
   if(world.isChunkLoaded(bx>>4,bz>>4)&&world.getBlockAt(bx,at.getBlockY()+y,bz).getType()==Material.DRIED_KELP_BLOCK){spice=true;break;}
  }
  if(!spice)return;
  for(Entity entity:nearby)if(entity instanceof Armadillo other&&isJerboa(other)&&other.isAdult()&&other.canBreed()&&other.getLoveModeTicks()==0){adult.setBreedCause(null);other.setBreedCause(null);adult.setLoveModeTicks(600);other.setLoveModeTicks(600);return;}
 }
 private void rollMother(Armadillo adult){
  adult.getPersistentDataContainer().set(ROLLED,PersistentDataType.BYTE,(byte)1);
  if(random.getAsDouble()>=MOTHER_CHANCE||adult.getNearbyEntities(32,16,32).stream().anyMatch(JerboaMobs::mother))return;
  Location at=adult.getLocation().clone().add(2,0,2);if(!at.getChunk().isLoaded()||!at.getBlock().isPassable()||!at.clone().add(0,1,0).getBlock().isPassable()||!at.clone().add(0,-1,0).getBlock().getType().isSolid())return;
  at.getWorld().spawn(at,Spider.class,s->{s.getPersistentDataContainer().set(KIND,PersistentDataType.BYTE,(byte)2);s.customName(Component.text("Big Mama Jerboa",NamedTextColor.GOLD));s.getAttribute(Attribute.MAX_HEALTH).setBaseValue(6);s.setHealth(6);s.getAttribute(Attribute.MOVEMENT_SPEED).setBaseValue(.225);s.getAttribute(Attribute.ATTACK_DAMAGE).setBaseValue(3);var scale=s.getAttribute(Attribute.SCALE);if(scale!=null)scale.setBaseValue(1.4);s.setTarget(null);});
 }
 private static void consume(Player player,EquipmentSlot hand){if(player.getGameMode()==GameMode.CREATIVE)return;ItemStack item=player.getInventory().getItem(hand);item.setAmount(item.getAmount()-1);player.getInventory().setItem(hand,item);}
 private void litter(Armadillo parent,Player breeder){int born=0;UUID reference=null;for(int i=0;i<4;i++){var at=parent.getLocation().clone().add((i%2-.5)*.4,0,(i/2-.5)*.4);var child=spawn(at,-24000);if(child.isValid()){born++;if(reference==null)reference=child.getUniqueId();FaunaProof.record(breeder,"jerboa","breed",child);}}if(born==4)FaunaProof.milestone(breeder,"husbandry_instant_litter",reference);parent.getWorld().spawnParticle(Particle.HEART,parent.getLocation().add(0,.5,0),7,.3,.3,.3);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void feed(PlayerInteractEntityEvent event){
  if(!arrakis(event.getRightClicked())||!isJerboa(event.getRightClicked()))return;event.setCancelled(true);
  if(!(event.getRightClicked() instanceof Armadillo cat)||!cat.isAdult())return;Player player=event.getPlayer();String id=itemId(player.getInventory().getItem(event.getHand()));
  if("spice_block".equals(id)||"smuggled_spice_block".equals(id)){
   long now=System.currentTimeMillis();if(now-instantFeeds.getOrDefault(cat.getUniqueId(),0L)<250)return;
   litter(cat,player);instantFeeds.put(cat.getUniqueId(),now);consume(player,event.getHand());
  }else if("refined_spice".equals(id)&&cat.canBreed()&&cat.getLoveModeTicks()==0){cat.setBreedCause(player.getUniqueId());cat.setLoveModeTicks(600);consume(player,event.getHand());}
 }
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void breed(EntityBreedEvent event){
  if(!arrakis(event.getEntity())||!isJerboa(event.getMother())||!isJerboa(event.getFather())||!(event.getEntity() instanceof Armadillo child))return;
  prepare(child,-24000);Player breeder=event.getBreeder() instanceof Player p?p:null;FaunaProof.record(breeder,"jerboa","breed",child);int extra=0;for(int i=0;i<3;i++){var offspring=spawn(child.getLocation(),-24000);if(offspring.isValid()){extra++;FaunaProof.record(breeder,"jerboa","breed",offspring);}}if(extra==3)FaunaProof.milestone(breeder,"husbandry_normal_litter",child.getUniqueId());
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void target(EntityTargetLivingEntityEvent event){if(mother(event.getEntity())&&event.getTarget()!=null&&!event.getTarget().getUniqueId().equals(retaliation.get(event.getEntity().getUniqueId())))event.setCancelled(true);}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void attacked(EntityDamageByEntityEvent event){
  if(isJerboa(event.getEntity()))event.getEntity().getWorld().playSound(event.getEntity().getLocation(),"dunerealms:jerboa.hurt",SoundCategory.NEUTRAL,.5f,mother(event.getEntity())?.8f:1.1f);
  if(!mother(event.getEntity()))return;Entity attacker=event.getDamager();if(attacker instanceof Projectile p&&p.getShooter() instanceof Entity shooter)attacker=shooter;
  if(attacker instanceof LivingEntity&&attacker!=event.getEntity())retaliation.put(event.getEntity().getUniqueId(),attacker.getUniqueId());
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void shed(EntityDropItemEvent event){if(event.getEntity() instanceof Armadillo&&arrakis(event.getEntity())&&isJerboa(event.getEntity())&&event.getItemDrop().getItemStack().getType()==Material.ARMADILLO_SCUTE)event.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST) public void death(EntityDeathEvent event){
  LivingEntity entity=event.getEntity();if(!arrakis(entity)||!isJerboa(entity))return;
  FaunaProof.record(entity.getKiller(),"jerboa","kill",entity);
  try{int amount=mother(entity)?2:1;var drops=new ArrayList<ItemStack>();
   for(String id:List.of(entity.getFireTicks()>0?"jerboa_cooked_meat":"jerboa_raw_meat","jerboa_hide")){ItemStack item=items.build(id);item.setAmount(amount);if(id.equals("jerboa_hide"))FaunaProof.markDrop(item,entity.getUniqueId());drops.add(item);}
   if(random.getAsDouble()<.2){ItemStack vial=items.build("blood_vial");vial.setAmount(amount);drops.add(vial);}if(random.getAsDouble()<.02){ItemStack vial=items.build("jerboa_water_vial");vial.setAmount(amount);drops.add(vial);}
   if(mother(entity)){ItemStack spice=new ItemStack(Material.ORANGE_DYE,2);var meta=spice.getItemMeta();meta.displayName(Component.text("Melange Spice",NamedTextColor.GOLD));meta.getPersistentDataContainer().set(new NamespacedKey("dunerealms","item"),PersistentDataType.STRING,"spice");meta.getPersistentDataContainer().set(new NamespacedKey("dunerealms","origin_world"),PersistentDataType.STRING,"arrakis");spice.setItemMeta(meta);drops.add(spice);}
   event.getDrops().clear();event.getDrops().addAll(drops);
  }catch(ReflectiveOperationException failure){event.getDrops().clear();plugin.getLogger().severe("Jerboa native item definitions unavailable: "+failure.getClass().getSimpleName());}
  models.remove(entity.getUniqueId());retaliation.remove(entity.getUniqueId());
 }
 @EventHandler public void unload(EntitiesUnloadEvent event){for(Entity e:event.getEntities())models.unload(e.getUniqueId());}
 void close(){models.close();}
}
