package com.example.duneterrain;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.*;
import org.bukkit.plugin.Plugin;

class JerboaMobsTest {
 private <T extends LivingEntity>T animal(Class<T> type,boolean mother){T e=mock(type);World w=mock(World.class);when(w.getName()).thenReturn("arrakis");when(e.getWorld()).thenReturn(w);when(e.getUniqueId()).thenReturn(UUID.randomUUID());var data=mock(PersistentDataContainer.class);when(e.getPersistentDataContainer()).thenReturn(data);when(data.has(JerboaMobs.KIND,PersistentDataType.BYTE)).thenReturn(true);when(data.getOrDefault(JerboaMobs.KIND,PersistentDataType.BYTE,(byte)0)).thenReturn(mother?(byte)2:(byte)1);return e;}
 @Test void passiveScutesAreSuppressedOnlyForJerboas(){
  var feature=new JerboaMobs(mock(Plugin.class),id->{throw new AssertionError();},()->0);var tagged=animal(Armadillo.class,false);var item=mock(Item.class);var stack=mock(ItemStack.class);when(stack.getType()).thenReturn(Material.ARMADILLO_SCUTE);when(item.getItemStack()).thenReturn(stack);
  var event=new EntityDropItemEvent(tagged,item);feature.shed(event);assertTrue(event.isCancelled());
  when(tagged.getPersistentDataContainer().has(JerboaMobs.KIND,PersistentDataType.BYTE)).thenReturn(false);var vanilla=new EntityDropItemEvent(tagged,item);feature.shed(vanilla);assertFalse(vanilla.isCancelled());
 }
 @Test void motherCannotAcquireUnprovokedPlayerTargetsButCanRetaliate(){
  var feature=new JerboaMobs(mock(Plugin.class),id->{throw new AssertionError();},()->0);
  Spider mother=animal(Spider.class,true);Player player=mock(Player.class);when(player.getUniqueId()).thenReturn(UUID.randomUUID());
  var hunting=new EntityTargetLivingEntityEvent(mother,player,EntityTargetEvent.TargetReason.CLOSEST_PLAYER);feature.target(hunting);assertTrue(hunting.isCancelled());
  EntityDamageByEntityEvent hit=mock(EntityDamageByEntityEvent.class);when(hit.getEntity()).thenReturn(mother);when(hit.getDamager()).thenReturn(player);feature.attacked(hit);
  var retaliation=new EntityTargetLivingEntityEvent(mother,player,EntityTargetEvent.TargetReason.TARGET_ATTACKED_ENTITY);feature.target(retaliation);assertFalse(retaliation.isCancelled());
  var forget=new EntityTargetLivingEntityEvent(mother,null,EntityTargetEvent.TargetReason.FORGOT_TARGET);feature.target(forget);assertFalse(forget.isCancelled());
 }
 @Test void projectilesIdentifyTheShooterForRetaliation(){var feature=new JerboaMobs(mock(Plugin.class),id->{throw new AssertionError();},()->0);Spider mother=animal(Spider.class,true);Player p=mock(Player.class);when(p.getUniqueId()).thenReturn(UUID.randomUUID());Arrow arrow=mock(Arrow.class);when(arrow.getShooter()).thenReturn(p);var damage=mock(EntityDamageByEntityEvent.class);when(damage.getEntity()).thenReturn(mother);when(damage.getDamager()).thenReturn(arrow);feature.attacked(damage);var target=new EntityTargetLivingEntityEvent(mother,p,EntityTargetEvent.TargetReason.TARGET_ATTACKED_ENTITY);feature.target(target);assertFalse(target.isCancelled());}
}
