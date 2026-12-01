package com.dunerealms.jarvis;

import io.papermc.paper.potion.PotionMix;
import org.bukkit.*;
import org.bukkit.event.*;
import org.bukkit.event.inventory.BrewEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.*;
import java.util.concurrent.ThreadLocalRandom;

/** Fictional native Minecraft brewing and consumption, with one independent roll per vial. */
final class ArrakisBrewing implements Listener {
 private static final NamespacedKey ID=new NamespacedKey("executableitems","ei-id");
 private static final NamespacedKey MIX=new NamespacedKey("dunerealms","blood_vial_brew");
 private static final NamespacedKey BOOST_MIX=new NamespacedKey("dunerealms","imported_potion_spice"),BOOSTED=new NamespacedKey("dunerealms","spice_potion_boost");
 private final Plugin plugin;
 private final ItemMetadataOverlay metadata;
 private final SurvivalFoodRecipes recipes;
 private ItemStack water,life;
 ArrakisBrewing(Plugin plugin,ItemMetadataOverlay metadata,SurvivalFoodRecipes recipes){this.plugin=plugin;this.metadata=metadata;this.recipes=recipes;Bukkit.getPluginManager().registerEvents(this,plugin);}
 static boolean vial(ItemStack item,String id){return item!=null&&item.getType()==Material.POTION&&item.hasItemMeta()&&id.equals(item.getItemMeta().getPersistentDataContainer().get(ID,PersistentDataType.STRING));}
 static boolean spice(ItemStack item){return ExchangeInventory.saleSpice(item,"guild")||ExchangeInventory.saleSpice(item,"smuggler");}
 static String outcome(int roll){if(roll<0||roll>=100)throw new IllegalArgumentException("Roll must be in [0,100)");return roll<50?"jerboa_water_vial":roll<55?"water_of_life":"";}
 static boolean fatal(int roll){if(roll<0||roll>=100)throw new IllegalArgumentException("Roll must be in [0,100)");return roll==0;}
 static boolean arrakis(String world){return "arrakis".equalsIgnoreCase(world)||"arrakduin".equalsIgnoreCase(world);}
 static boolean imported(ItemStack item){if(item==null||!item.hasItemMeta())return false;String origin=item.getItemMeta().getPersistentDataContainer().get(ItemOrigin.WORLD,PersistentDataType.STRING);return origin!=null&&ItemOrigin.label(origin)!=null&&!arrakis(origin);}
 static boolean ordinaryPotion(ItemStack item){return item!=null&&item.getType()==Material.POTION&&item.getItemMeta() instanceof PotionMeta meta&&!meta.getPersistentDataContainer().has(ID)&&!meta.getPersistentDataContainer().has(BOOSTED)&&!meta.getAllEffects().isEmpty();}
 static boolean boostable(ItemStack item){return ordinaryPotion(item)&&imported(item);}
 static int strongerAmplifier(int amplifier){return Math.min(255,Math.round((amplifier+1)*1.25f)-1);}
 private static ItemStack boost(ItemStack original){var item=original.clone();var meta=(PotionMeta)item.getItemMeta();var effects=meta.getAllEffects();if(!meta.hasDisplayName())meta.displayName(original.displayName());meta.setBasePotionType(PotionType.AWKWARD);meta.clearCustomEffects();
  for(var effect:effects)meta.addCustomEffect(new PotionEffect(effect.getType(),effect.getDuration(),strongerAmplifier(effect.getAmplifier()),effect.isAmbient(),effect.hasParticles(),effect.hasIcon()),true);
  meta.getPersistentDataContainer().set(BOOSTED,PersistentDataType.BYTE,(byte)1);item.setItemMeta(meta);return item;
 }
 @EventHandler(priority=EventPriority.HIGHEST) public void loaded(ServerLoadEvent event){
  if(SurvivalFoodRecipes.lobbyProfile(plugin))return;
  try{water=recipes.nativeItem("jerboa_water_vial");life=recipes.nativeItem("water_of_life");metadata.stamp(water);metadata.stamp(life);
   var brewer=Bukkit.getPotionBrewer();brewer.removePotionMix(MIX);
   brewer.addPotionMix(new PotionMix(MIX,water,PotionMix.createPredicateChoice(item->vial(item,"blood_vial")),PotionMix.createPredicateChoice(ArrakisBrewing::spice)));
   brewer.removePotionMix(BOOST_MIX);brewer.addPotionMix(new PotionMix(BOOST_MIX,new ItemStack(Material.POTION),PotionMix.createPredicateChoice(ArrakisBrewing::boostable),PotionMix.createPredicateChoice(ArrakisBrewing::spice)));
  }catch(ReflectiveOperationException failure){throw new IllegalStateException("Arrakis brewing item definitions unavailable",failure);}
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void brewed(BrewEvent event){
  String world=event.getBlock().getWorld().getName();
  if(!spice(event.getContents().getIngredient())){
   // Ordinary brewing is left intact; record the world of newly brewed potions.
   for(var result:event.getResults())if(result!=null&&!result.isEmpty())ItemOrigin.created(result,world);return;
  }
  if(water==null||life==null)return;
  if(!arrakis(world)){for(int i=0;i<3;i++)if(vial(event.getContents().getItem(i),"blood_vial")||boostable(event.getContents().getItem(i))){event.setCancelled(true);return;}return;}
  for(int i=0;i<3&&i<event.getResults().size();i++){
   ItemStack input=event.getContents().getItem(i);
   if(boostable(input)){event.getResults().set(i,boost(input));continue;}
   if(!vial(input,"blood_vial"))continue;
   String id=outcome(ThreadLocalRandom.current().nextInt(100));
   ItemStack result=id.isEmpty()?new ItemStack(Material.AIR):(id.equals("water_of_life")?life:water).clone();
   if(!result.isEmpty())ItemOrigin.created(result,event.getBlock().getWorld().getName());
   event.getResults().set(i,result);
  }
 }
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void consumed(PlayerItemConsumeEvent event){
  if(!vial(event.getItem(),"water_of_life"))return;
  var player=event.getPlayer();
  Bukkit.getScheduler().runTask(plugin,()->{
   if(!player.isOnline()||player.isDead())return;
   if(fatal(ThreadLocalRandom.current().nextInt(100))){
    player.damage(Float.MAX_VALUE,org.bukkit.damage.DamageSource.builder(org.bukkit.damage.DamageType.GENERIC_KILL).build());return;
   }
   player.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA,100,0));
   player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH,1200,4));
   player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE,1200,4));
   // Native Absorption VIII supports 32 points. Clamp the grant to exactly 30.
   player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION,1200,7));
   var active=player.getPotionEffect(PotionEffectType.ABSORPTION);
   if(active!=null&&active.getAmplifier()==7)player.setAbsorptionAmount(30.0);
  });
 }
}
