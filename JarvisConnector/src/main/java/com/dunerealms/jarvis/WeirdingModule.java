package com.dunerealms.jarvis;

import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerEggThrowEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionType;

/** Legacy item identity, native egg carrier and native game potion impact. */
final class WeirdingModule implements Listener {
 private static final NamespacedKey EI=new NamespacedKey("executableitems","ei-id");
 private final ItemMetadataOverlay metadata;
 WeirdingModule(Plugin plugin,ItemMetadataOverlay metadata){this.metadata=metadata;Bukkit.getPluginManager().registerEvents(this,plugin);}
 static boolean module(ItemStack item){return item!=null&&item.getType()==Material.EGG&&item.hasItemMeta()&&"jerboa_egg".equals(item.getItemMeta().getPersistentDataContainer().get(EI,PersistentDataType.STRING));}
 @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=true) public void use(PlayerInteractEvent event){
  if(!event.getAction().isRightClick()||!module(event.getItem()))return;
  // A historical egg is migrated in-place before vanilla processes the use.
  metadata.stamp(event.getItem());
  if(event.getPlayer().hasCooldown(event.getItem()))event.setCancelled(true);
 }
 @EventHandler(priority=EventPriority.HIGHEST) public void hatch(PlayerEggThrowEvent event){if(module(event.getEgg().getItem()))event.setHatching(false);}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void hit(ProjectileHitEvent event){
  if(!(event.getEntity() instanceof Egg egg)||!module(egg.getItem())||!(egg.getShooter() instanceof Player shooter)||!(event.getHitEntity() instanceof LivingEntity target)||!(target instanceof Player||target instanceof Animals))return;
  var location=target.getLocation().add(0,target.getHeight()*.5,0);
  var item=new ItemStack(Material.SPLASH_POTION);var meta=(PotionMeta)item.getItemMeta();meta.setBasePotionType(PotionType.HARMING);item.setItemMeta(meta);
  // The normal vanilla splash event and damage pipeline apply WorldGuard/PvP
  // protections. Do not directly damage, explode, or change terrain.
  ThrownPotion potion=target.getWorld().spawn(location,ThrownPotion.class,p->{p.setItem(item);p.setShooter(shooter);});
  potion.splash();target.getWorld().spawnParticle(Particle.SMOKE,location,12,.25,.25,.25,.03);
 }
}
