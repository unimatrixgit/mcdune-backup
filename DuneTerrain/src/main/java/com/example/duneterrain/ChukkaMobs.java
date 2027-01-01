package com.example.duneterrain;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerEggThrowEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/** The native chicken remains the carrier: normal growth, walking, laying and hatching. */
final class ChukkaMobs implements Listener {
 static final NamespacedKey KIND=new NamespacedKey("dunerealms","chukka");
 private static final NamespacedKey EI=new NamespacedKey("executableitems","ei-id");
 private final Plugin plugin;private final ArrakisEcology.Items items;
 ChukkaMobs(Plugin plugin,ArrakisEcology.Items items){this.plugin=plugin;this.items=items;}
 static boolean isChukka(Entity e){return e instanceof Chicken&&e.getPersistentDataContainer().has(KIND,PersistentDataType.BYTE);}
 static boolean arrakis(Entity e){return e.getWorld().getName().equalsIgnoreCase("arrakis");}
 static void prepare(Chicken c){c.getPersistentDataContainer().set(KIND,PersistentDataType.BYTE,(byte)1);if(c.customName()==null)c.customName(Component.text("Chukka",NamedTextColor.YELLOW));}
 static String itemId(ItemStack stack){return stack==null||!stack.hasItemMeta()?null:stack.getItemMeta().getPersistentDataContainer().get(EI,PersistentDataType.STRING);}
 void start(){Bukkit.getPluginManager().registerEvents(this,plugin);}
 void spawn(Location at){if(at.getWorld()!=null&&at.getChunk().isLoaded())at.getWorld().spawn(at,Chicken.class,ChukkaMobs::prepare);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void laid(EntityDropItemEvent e){
  if(!arrakis(e.getEntity())||!isChukka(e.getEntity())||e.getItemDrop().getItemStack().getType()!=Material.EGG)return;
  try{var egg=items.build("chukka_egg");FaunaProof.markDrop(egg,e.getItemDrop().getUniqueId());e.getItemDrop().setItemStack(egg);}
  catch(ReflectiveOperationException failure){e.setCancelled(true);plugin.getLogger().warning("Chukka egg definition unavailable");}
 }
 @EventHandler(priority=EventPriority.HIGHEST) public void hatch(PlayerEggThrowEvent e){
  if(!arrakis(e.getEgg()))return;
  // The old Jerboa Egg identity is now a Weirding Module, never a hatchable egg.
  if("jerboa_egg".equals(itemId(e.getEgg().getItem())))e.setHatching(false);
  // Chukka eggs keep the vanilla probability, number of chicks and native spawn event.
 }
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void breed(EntityBreedEvent e){
  if(!arrakis(e.getEntity())||!isChukka(e.getMother())||!isChukka(e.getFather())||!(e.getEntity() instanceof Chicken child))return;
  prepare(child);if(e.getBreeder() instanceof Player player)FaunaProof.record(player,"chukka","breed",child);
 }
 @EventHandler(priority=EventPriority.HIGHEST) public void death(EntityDeathEvent e){
  if(!arrakis(e.getEntity())||!isChukka(e.getEntity()))return;
  FaunaProof.record(e.getEntity().getKiller(),"chukka","kill",e.getEntity());
  try{
   var meat=items.build(e.getEntity().getFireTicks()>0?"chukka_cooked_meat":"chukka_raw_meat");
   var drops=e.getDrops();int amount=drops.stream().filter(d->d.getType()==Material.CHICKEN||d.getType()==Material.COOKED_CHICKEN).mapToInt(ItemStack::getAmount).sum();drops.removeIf(d->d.getType()==Material.CHICKEN||d.getType()==Material.COOKED_CHICKEN);
   if(amount>0){meat.setAmount(amount);drops.add(meat);} // preserve native feather drops, meat quantity and XP.
  }catch(ReflectiveOperationException failure){e.getDrops().removeIf(d->d.getType()==Material.CHICKEN||d.getType()==Material.COOKED_CHICKEN);plugin.getLogger().warning("Chukka meat definition unavailable");}
 }
}
