package com.example.duneterrain;

import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.*;
import org.bukkit.attribute.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.block.BlockCookEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/** Arrakis wildlife only. Native animal AI, growth and breeding remain the engine. */
public final class ArrakisEcology implements Listener {
 private static final Map<Plugin,ArrakisEcology> INSTANCES=new WeakHashMap<>();
 private static final NamespacedKey PET=new NamespacedKey("dunerealms","tiny_worm_pet"),BOOST=new NamespacedKey("dunerealms","worm_water_until"),DAMAGE=new NamespacedKey("dunerealms","worm_water_damage"),HEALTH=new NamespacedKey("dunerealms","worm_water_health"),EI=new NamespacedKey("executableitems","ei-id");
 interface Items {ItemStack build(String id)throws ReflectiveOperationException;}
 private final Plugin plugin;private final Items items;private final java.util.function.DoubleSupplier random;private JerboaMobs jerboas;private ChukkaMobs chukkas;
 private ArrakisEcology(Plugin plugin){this(plugin,ArrakisEcology::item,()->ThreadLocalRandom.current().nextDouble());}
 ArrakisEcology(Plugin plugin,Items items,java.util.function.DoubleSupplier random){this.plugin=plugin;this.items=items;this.random=random;}
 public static void start(Plugin plugin){if(INSTANCES.containsKey(plugin))return;var feature=new ArrakisEcology(plugin);INSTANCES.put(plugin,feature);Bukkit.getPluginManager().registerEvents(feature,plugin);feature.jerboas=new JerboaMobs(plugin,feature.items,feature.random);feature.jerboas.start();feature.chukkas=new ChukkaMobs(plugin,feature.items);feature.chukkas.start();new DesertLions(plugin).start();Bukkit.getScheduler().runTaskTimer(plugin,feature::maintain,20,20);plugin.getLogger().info("Arrakis ecology registered; native item verification pending");Bukkit.getScheduler().runTaskLater(plugin,feature::verifyDefinitions,20);}
 private void verifyDefinitions(){for(String id:List.of("jerboa_raw_meat","jerboa_cooked_meat","jerboa_stew","jerboa_hide","jerboa_water_vial","polluted_refined_spice","worm_memorial_bone"))try{var stack=items.build(id);if(stack==null||!id.equals(itemId(stack)))throw new ReflectiveOperationException("Native item identity mismatch");}catch(ReflectiveOperationException|LinkageError failure){plugin.getLogger().severe("Arrakis ecology item verification failed for "+id+": "+failure.getClass().getSimpleName());return;}plugin.getLogger().info("Arrakis ecology verified all seven native item definitions");}
 private static boolean arrakis(Entity e){return e.getWorld().getName().equalsIgnoreCase("arrakis");}
 private static boolean pet(Entity e){return e instanceof Wolf&&e.getPersistentDataContainer().has(PET,PersistentDataType.BYTE);}
 static String itemId(ItemStack stack){return stack==null||!stack.hasItemMeta()?null:stack.getItemMeta().getPersistentDataContainer().get(EI,PersistentDataType.STRING);}
 private static final int NATURAL_SPECIES_LIMIT=15;
 private static boolean natural(CreatureSpawnEvent.SpawnReason reason){return reason==CreatureSpawnEvent.SpawnReason.NATURAL||reason.name().equals("CHUNK_GEN");}
 static boolean naturalAllowance(World world,boolean chukka){return world.getLivingEntities().stream().filter(e->chukka?ChukkaMobs.isChukka(e):e instanceof Rabbit||JerboaMobs.isJerboa(e)).limit(NATURAL_SPECIES_LIMIT).count()<NATURAL_SPECIES_LIMIT;}
 static boolean retiredSmuggler(Entity e){return arrakis(e)&&e instanceof WanderingTrader;}
 private static boolean questNpc(LivingEntity e){return (e.getType()!=null&&e.getType().name().equals("MANNEQUIN"))||e.getPersistentDataContainer().has(new NamespacedKey("dunerealms","quest_character"),PersistentDataType.STRING);}
 private static boolean protectedMob(LivingEntity e){return questNpc(e)||!(e instanceof Mob)||pet(e)||e.customName()!=null||e.hasMetadata("NPC")||!e.getPersistentDataContainer().getKeys().isEmpty()||e instanceof Tameable t&&t.isTamed();}
 private static void jerboa(Rabbit rabbit){rabbit.customName(Component.text("Jerboa",NamedTextColor.YELLOW));rabbit.setRabbitType(Rabbit.Type.GOLD);var speed=rabbit.getAttribute(Attribute.MOVEMENT_SPEED);if(speed!=null)speed.setBaseValue(speed.getDefaultValue()*.75);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void spawning(CreatureSpawnEvent event){
  var e=event.getEntity();if(!arrakis(e))return;if(e instanceof WanderingTrader){event.setCancelled(true);return;}if(questNpc(e))return;
  if(e instanceof Rabbit rabbit){
   var reason=event.getSpawnReason();
   if(natural(reason)){
    double roll=random.getAsDouble();
    if(roll>=.25){
     event.setCancelled(true);
     // A small fraction of native desert animal opportunities become Chukka.
     if(roll<.40&&chukkas!=null&&naturalAllowance(e.getWorld(),true)&&e.getNearbyEntities(16,8,16).stream().filter(ChukkaMobs::isChukka).count()<4){
      Location at=e.getLocation();Bukkit.getScheduler().runTask(plugin,()->{if(at.getWorld()!=null&&naturalAllowance(at.getWorld(),true))chukkas.spawn(at);});
     }
     return;
    }
    if(!naturalAllowance(e.getWorld(),false)||e.getNearbyEntities(16,8,16).stream().filter(JerboaMobs::isJerboa).count()>=4){event.setCancelled(true);return;}
   }
   jerboa(rabbit);return;
  }
  if(e instanceof Chicken chicken){
   var reason=event.getSpawnReason();
   if(natural(reason)&&!naturalAllowance(e.getWorld(),true)){event.setCancelled(true);return;}
   if(ChukkaMobs.isChukka(chicken)||natural(reason)||reason==CreatureSpawnEvent.SpawnReason.BREEDING||reason==CreatureSpawnEvent.SpawnReason.EGG){ChukkaMobs.prepare(chicken);return;}
  }
  if(e instanceof Camel){var reason=event.getSpawnReason();if((reason==CreatureSpawnEvent.SpawnReason.NATURAL||reason.name().equals("CHUNK_GEN"))&&!protectedMob(e)&&random.getAsDouble()>=.1)event.setCancelled(true);return;}
  if(event.getSpawnReason()!=CreatureSpawnEvent.SpawnReason.CUSTOM&&!protectedMob(e))event.setCancelled(true);
 }
 @EventHandler(priority=EventPriority.MONITOR) public void loaded(com.destroystokyo.paper.event.entity.EntityAddToWorldEvent event){
  if(!(event.getEntity() instanceof LivingEntity e)||e instanceof Player||!arrakis(e))return;
  if(retiredSmuggler(e)){Bukkit.getScheduler().runTask(plugin,()->{if(e.isValid()&&retiredSmuggler(e))e.remove();});return;}
  Bukkit.getScheduler().runTask(plugin,()->{if(!e.isValid()||questNpc(e))return;if(e instanceof Rabbit rabbit)jerboa(rabbit);else if(pet(e))restoreWater((Wolf)e);else if(!(e instanceof Camel)&&!protectedMob(e))e.remove();});
 }
 private void maintain(){for(var world:Bukkit.getWorlds()){for(var e:world.getEntitiesByClass(Wolf.class))if(pet(e))restoreWater(e);if(world.getName().equalsIgnoreCase("arrakis")){if(Boolean.TRUE.equals(world.getGameRuleValue(GameRule.DO_TRADER_SPAWNING)))world.setGameRule(GameRule.DO_TRADER_SPAWNING,false);for(var trader:world.getEntitiesByClass(WanderingTrader.class))if(retiredSmuggler(trader))trader.remove();}}}
 /** Called at the existing bloom announcement; chunk PDC prevents duplicate pets. */
 public static void bloom(Plugin plugin,Location location){var instance=INSTANCES.get(plugin);if(instance==null||location==null||location.getWorld()==null||!location.getWorld().getName().equalsIgnoreCase("arrakis"))return;instance.spawnBloomPet(location);}
 private void spawnBloomPet(Location location){
  var chunk=location.getChunk();var marker=new NamespacedKey(plugin,"worm_bloom_"+location.getBlockX()+"_"+location.getBlockY()+"_"+location.getBlockZ());if(chunk.getPersistentDataContainer().has(marker,PersistentDataType.BYTE))return;
  for(int[] offset:new int[][]{{3,0},{-3,0},{0,3},{0,-3},{4,4}}){int x=location.getBlockX()+offset[0],z=location.getBlockZ()+offset[1];World world=location.getWorld();if(!world.isChunkLoaded(x>>4,z>>4))continue;int y=world.getHighestBlockYAt(x,z);var ground=world.getBlockAt(x,y,z);if(!ground.getType().isSolid()||Set.of(Material.MAGMA_BLOCK,Material.CACTUS,Material.CAMPFIRE,Material.SOUL_CAMPFIRE).contains(ground.getType())||!world.getBlockAt(x,y+1,z).isPassable()||!world.getBlockAt(x,y+2,z).isPassable())continue;
   world.spawn(new Location(world,x+.5,y+1,z+.5),Wolf.class,w->{w.getPersistentDataContainer().set(PET,PersistentDataType.BYTE,(byte)1);w.setVariant(Wolf.Variant.SNOWY);w.setBaby();w.setRemoveWhenFarAway(false);w.customName(Component.text("Tiny worm",NamedTextColor.GOLD));});chunk.getPersistentDataContainer().set(marker,PersistentDataType.BYTE,(byte)1);return;
  }
 }
 static void consume(Player p,EquipmentSlot hand){if(p.getGameMode()==GameMode.CREATIVE)return;var inv=p.getInventory();var item=inv.getItem(hand);if(item!=null){item.setAmount(item.getAmount()-1);inv.setItem(hand,item);}}
 private static void container(Player player,Material material){if(player.getGameMode()!=GameMode.CREATIVE)for(var rest:player.getInventory().addItem(new ItemStack(material)).values())player.getWorld().dropItemNaturally(player.getLocation(),rest);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void feed(PlayerInteractEntityEvent event){
  var player=event.getPlayer();var entity=event.getRightClicked();if(!arrakis(entity))return;var stack=player.getInventory().getItem(event.getHand());String id=itemId(stack);
  if(entity instanceof Rabbit rabbit){event.setCancelled(true);if("refined_spice".equals(id)&&rabbit.isAdult()&&rabbit.canBreed()&&rabbit.getLoveModeTicks()==0){rabbit.setLoveModeTicks(600);consume(player,event.getHand());}return;}
  if(!(entity instanceof Wolf wolf)||!pet(wolf))return;
  if("jerboa_stew".equals(id)){
   event.setCancelled(true);boolean newlyTamed=!wolf.isTamed();if(newlyTamed){var tame=new EntityTameEvent(wolf,player);Bukkit.getPluginManager().callEvent(tame);if(tame.isCancelled())return;wolf.setOwner(player);wolf.setSitting(false);wolf.getWorld().spawnParticle(Particle.HEART,wolf.getLocation().add(0,.5,0),7,.3,.3,.3);}
   else if(wolf.getHealth()<wolf.getAttribute(Attribute.MAX_HEALTH).getValue())wolf.setHealth(Math.min(wolf.getAttribute(Attribute.MAX_HEALTH).getValue(),wolf.getHealth()+8));
   else if(wolf.isAdult()&&wolf.canBreed()&&wolf.getLoveModeTicks()==0)wolf.setLoveModeTicks(600);else return;
   consume(player,event.getHand());container(player,Material.BOWL);if(newlyTamed&&player.getUniqueId().equals(wolf.getOwnerUniqueId()))FaunaProof.milestone(player,"husbandry_tiny_worm",wolf.getUniqueId());return;
  }
  if("jerboa_water_vial".equals(id)&&wolf.isTamed()&&player.getUniqueId().equals(wolf.getOwnerUniqueId())){event.setCancelled(true);water(wolf,System.currentTimeMillis());consume(player,event.getHand());container(player,Material.GLASS_BOTTLE);}
  else if(stack!=null&&(stack.getType().isEdible()||stack.getType()==Material.BONE))event.setCancelled(true);
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void breed(EntityBreedEvent event){
  if(!(event.getEntity() instanceof Wolf child)||!arrakis(child)||!pet(event.getMother())||!pet(event.getFather()))return;
  var mother=(Wolf)event.getMother();child.getPersistentDataContainer().set(PET,PersistentDataType.BYTE,(byte)1);child.setOwner(mother.getOwner());child.setVariant(Wolf.Variant.SNOWY);child.setBaby();child.setRemoveWhenFarAway(false);child.customName(Component.text("Tiny worm",NamedTextColor.GOLD));
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void suffocation(EntityDamageEvent event){if(pet(event.getEntity())&&event.getCause()==EntityDamageEvent.DamageCause.SUFFOCATION)event.setCancelled(true);}
 private static void modifier(Wolf wolf,Attribute attribute,NamespacedKey key,boolean enabled){var instance=wolf.getAttribute(attribute);if(instance==null)return;var old=instance.getModifier(key);if(enabled&&old==null)instance.addModifier(new AttributeModifier(key,.25,AttributeModifier.Operation.ADD_SCALAR));else if(!enabled&&old!=null)instance.removeModifier(old);}
 private static void water(Wolf wolf,long now){boolean fresh=wolf.getPersistentDataContainer().getOrDefault(BOOST,PersistentDataType.LONG,0L)<=now;double before=wolf.getHealth();wolf.getPersistentDataContainer().set(BOOST,PersistentDataType.LONG,now+90000);modifier(wolf,Attribute.ATTACK_DAMAGE,DAMAGE,true);modifier(wolf,Attribute.MAX_HEALTH,HEALTH,true);if(fresh)wolf.setHealth(Math.min(wolf.getAttribute(Attribute.MAX_HEALTH).getValue(),before*1.25));var old=wolf.getPotionEffect(PotionEffectType.REGENERATION);if(old==null||old.getAmplifier()==0)wolf.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION,1800,0));}
 private static void restoreWater(Wolf wolf){if(wolf.getVariant()!=Wolf.Variant.SNOWY)wolf.setVariant(Wolf.Variant.SNOWY);long until=wolf.getPersistentDataContainer().getOrDefault(BOOST,PersistentDataType.LONG,0L),remaining=until-System.currentTimeMillis();boolean active=remaining>0;modifier(wolf,Attribute.ATTACK_DAMAGE,DAMAGE,active);modifier(wolf,Attribute.MAX_HEALTH,HEALTH,active);var regen=wolf.getPotionEffect(PotionEffectType.REGENERATION);if(active&&(regen==null||regen.getAmplifier()==0))wolf.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION,(int)Math.min(1800,Math.max(1,(remaining+49)/50)),0),true);if(!active){if(until>0&&regen!=null&&regen.getAmplifier()==0)wolf.removePotionEffect(PotionEffectType.REGENERATION);wolf.getPersistentDataContainer().remove(BOOST);wolf.setHealth(Math.min(wolf.getHealth(),wolf.getAttribute(Attribute.MAX_HEALTH).getValue()));}}
 @EventHandler(priority=EventPriority.HIGHEST) public void death(EntityDeathEvent event){
  var entity=event.getEntity();if(!arrakis(entity))return;
  try{
   if(entity instanceof Rabbit){var raw=items.build(entity.getFireTicks()>0?"jerboa_cooked_meat":"jerboa_raw_meat");var hide=items.build("jerboa_hide");FaunaProof.markDrop(hide,entity.getUniqueId());var drops=new ArrayList<ItemStack>();drops.add(raw);drops.add(hide);if(random.getAsDouble()<.2)drops.add(items.build("blood_vial"));if(random.getAsDouble()<.02)drops.add(items.build("jerboa_water_vial"));event.getDrops().clear();event.getDrops().addAll(drops);}
   else if(pet(entity)){var bone=items.build("worm_memorial_bone");var meta=bone.getItemMeta();var name=entity.customName()==null?Component.text("Tiny worm"):entity.customName();meta.displayName(name.append(Component.text(" · Memorial bone",NamedTextColor.GOLD)));bone.setItemMeta(meta);var spice=new ItemStack(Material.ORANGE_DYE);var sm=spice.getItemMeta();sm.displayName(Component.text("Melange Spice",NamedTextColor.GOLD));sm.getPersistentDataContainer().set(new NamespacedKey("dunerealms","item"),PersistentDataType.STRING,"spice");sm.getPersistentDataContainer().set(new NamespacedKey("dunerealms","origin_world"),PersistentDataType.STRING,"arrakis");spice.setItemMeta(sm);event.getDrops().clear();event.getDrops().add(spice);event.getDrops().add(bone);}
  }catch(ReflectiveOperationException failure){plugin.getLogger().severe("Native Arrakis item definition unavailable: "+failure.getClass().getSimpleName());}
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void cook(BlockCookEvent event){if(!event.getBlock().getWorld().getName().equalsIgnoreCase("arrakis"))return;String source=itemId(event.getSource());String result="jerboa_raw_meat".equals(source)?"jerboa_cooked_meat":"chukka_raw_meat".equals(source)?"chukka_cooked_meat":null;if(result==null)return;try{event.setResult(items.build(result));}catch(ReflectiveOperationException failure){event.setCancelled(true);plugin.getLogger().warning("Fauna cooking definition unavailable; input retained");}}
 static ItemStack item(String id)throws ReflectiveOperationException{var score=Bukkit.getPluginManager().getPlugin("SCore");if(score==null||!score.isEnabled())throw new ReflectiveOperationException("Native item engine unavailable");var loader=score.getClass().getClassLoader();var api=loader.loadClass("com.ssomar.score.api.executableitems.ExecutableItemsAPI");var manager=api.getMethod("getExecutableItemsManager").invoke(null);var managerAPI=loader.loadClass("com.ssomar.score.api.executableitems.config.ExecutableItemsManagerInterface");var definition=(Optional<?>)managerAPI.getMethod("getExecutableItem",String.class).invoke(manager,id);if(definition.isEmpty())throw new ReflectiveOperationException("Missing native item definition");var itemAPI=loader.loadClass("com.ssomar.score.api.executableitems.config.ExecutableItemInterface");var built=(ItemStack)itemAPI.getMethod("buildItem",int.class,Optional.class,Optional.class).invoke(definition.get(),1,Optional.empty(),Optional.empty());var origin=built.getItemMeta();origin.getPersistentDataContainer().set(new NamespacedKey("dunerealms","origin_world"),PersistentDataType.STRING,"arrakis");built.setItemMeta(origin);var translator=Bukkit.getPluginManager().getPlugin("JarvisTranslator");if(translator!=null&&translator.isEnabled())try{translator.getClass().getMethod("markCreatedItem",ItemStack.class).invoke(translator,built);}catch(NoSuchMethodException olderTranslator){/* Old translators still receive the stable origin field. */}return built;}
 @EventHandler public void disable(PluginDisableEvent event){if(event.getPlugin()!=plugin)return;INSTANCES.remove(plugin);if(jerboas!=null)jerboas.close();for(var world:Bukkit.getWorlds())for(var wolf:world.getEntitiesByClass(Wolf.class))if(pet(wolf)){modifier(wolf,Attribute.ATTACK_DAMAGE,DAMAGE,false);modifier(wolf,Attribute.MAX_HEALTH,HEALTH,false);wolf.setHealth(Math.min(wolf.getHealth(),wolf.getAttribute(Attribute.MAX_HEALTH).getValue()));}}
}
