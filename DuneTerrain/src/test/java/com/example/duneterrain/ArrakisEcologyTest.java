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

class ArrakisEcologyTest {
 private <T extends LivingEntity>T entity(Class<T> kind,String worldName){T e=mock(kind);World world=mock(World.class);when(world.getName()).thenReturn(worldName);when(e.getWorld()).thenReturn(world);var pdc=mock(PersistentDataContainer.class);when(e.getPersistentDataContainer()).thenReturn(pdc);when(pdc.getKeys()).thenReturn(Set.of());return e;}
 @Test void menuCameraAndSeatAreNotWildlife()throws Exception {
  var protectedMob=ArrakisEcology.class.getDeclaredMethod("protectedMob",LivingEntity.class);protectedMob.setAccessible(true);
  // MCGUI uses an ArmorStand seat and a non-Mob LivingEntity camera (Mannequin on newer Paper).
  assertEquals(true,protectedMob.invoke(null,entity(ArmorStand.class,"arrakis")));
  assertEquals(true,protectedMob.invoke(null,entity(LivingEntity.class,"arrakis")));
  assertEquals(false,protectedMob.invoke(null,entity(Zombie.class,"arrakis")));
 }
 @Test void naturalSpeciesCapsAreIndependentAndBreedingIsExempt(){
  World world=mock(World.class);when(world.getName()).thenReturn("arrakis");
  var jerboa=entity(Armadillo.class,"arrakis");when(jerboa.getPersistentDataContainer().has(JerboaMobs.KIND,PersistentDataType.BYTE)).thenReturn(true);
  var chukka=entity(Chicken.class,"arrakis");when(chukka.getPersistentDataContainer().has(ChukkaMobs.KIND,PersistentDataType.BYTE)).thenReturn(true);
  var population=new ArrayList<LivingEntity>(Collections.nCopies(15,jerboa));population.addAll(Collections.nCopies(14,chukka));when(world.getLivingEntities()).thenReturn(population);
  assertFalse(ArrakisEcology.naturalAllowance(world,false));assertTrue(ArrakisEcology.naturalAllowance(world,true));
  population.add(chukka); assertFalse(ArrakisEcology.naturalAllowance(world,true));
  var candidate=entity(Chicken.class,"arrakis");when(candidate.getWorld()).thenReturn(world);
  var feature=new ArrakisEcology(mock(Plugin.class),id->{throw new AssertionError();},()->0);
  var natural=new CreatureSpawnEvent(candidate,CreatureSpawnEvent.SpawnReason.NATURAL);feature.spawning(natural);assertTrue(natural.isCancelled());
  var bred=new CreatureSpawnEvent(candidate,CreatureSpawnEvent.SpawnReason.BREEDING);feature.spawning(bred);assertFalse(bred.isCancelled());
  var egg=new CreatureSpawnEvent(candidate,CreatureSpawnEvent.SpawnReason.EGG);feature.spawning(egg);assertFalse(egg.isCancelled());
 }
 @Test void allArrakisWanderingTradersAreRemovedAndAllSpawnReasonsBlocked(){var feature=new ArrakisEcology(mock(Plugin.class),id->{throw new AssertionError();},()->0);for(var reason:CreatureSpawnEvent.SpawnReason.values()){var trader=entity(WanderingTrader.class,"arrakis");assertTrue(ArrakisEcology.retiredSmuggler(trader));when(trader.getPersistentDataContainer().has(new NamespacedKey("dunerealms","quest_character"),PersistentDataType.STRING)).thenReturn(true);var event=new CreatureSpawnEvent(trader,reason);feature.spawning(event);assertTrue(event.isCancelled(),reason.name());}assertFalse(ArrakisEcology.retiredSmuggler(entity(WanderingTrader.class,"caladan")));assertFalse(ArrakisEcology.retiredSmuggler(entity(Player.class,"arrakis")));}

 @Test void taggedQuestNpcExemptFromEcology(){var npc=entity(Villager.class,"arrakis");when(npc.getPersistentDataContainer().has(new NamespacedKey("dunerealms","quest_character"),PersistentDataType.STRING)).thenReturn(true);var feature=new ArrakisEcology(mock(Plugin.class),id->{throw new AssertionError();},()->0);var spawn=new CreatureSpawnEvent(npc,CreatureSpawnEvent.SpawnReason.NATURAL);feature.spawning(spawn);assertFalse(spawn.isCancelled());}
 @Test void ordinaryNaturalMobsAreBlockedOnlyOnArrakis(){var feature=new ArrakisEcology(mock(Plugin.class),id->{throw new AssertionError();},()->0);var desert=new CreatureSpawnEvent(entity(Zombie.class,"arrakis"),CreatureSpawnEvent.SpawnReason.NATURAL);feature.spawning(desert);assertTrue(desert.isCancelled());var other=new CreatureSpawnEvent(entity(Zombie.class,"caladan"),CreatureSpawnEvent.SpawnReason.NATURAL);feature.spawning(other);assertFalse(other.isCancelled());}
 @Test void customSpawnedRaidersAndTaggedCreaturesSurvive(){var feature=new ArrakisEcology(mock(Plugin.class),id->{throw new AssertionError();},()->0);var custom=new CreatureSpawnEvent(entity(Zombie.class,"arrakis"),CreatureSpawnEvent.SpawnReason.CUSTOM);feature.spawning(custom);assertFalse(custom.isCancelled());var tagged=entity(Zombie.class,"arrakis");when(tagged.getPersistentDataContainer().getKeys()).thenReturn(Set.of(new NamespacedKey("dunerealms","raider")));var event=new CreatureSpawnEvent(tagged,CreatureSpawnEvent.SpawnReason.NATURAL);feature.spawning(event);assertFalse(event.isCancelled());}
 @Test void camelRateReducedEightyPercentOnlyForNewNaturalArrakisWildlife(){for(double roll:new double[]{.099,.1,.49,.99}){var feature=new ArrakisEcology(mock(Plugin.class),id->{throw new AssertionError();},()->roll);var desert=new CreatureSpawnEvent(entity(Camel.class,"arrakis"),CreatureSpawnEvent.SpawnReason.NATURAL);feature.spawning(desert);assertEquals(roll>=.1,desert.isCancelled());var other=new CreatureSpawnEvent(entity(Camel.class,"caladan"),CreatureSpawnEvent.SpawnReason.NATURAL);feature.spawning(other);assertFalse(other.isCancelled());var custom=new CreatureSpawnEvent(entity(Camel.class,"arrakis"),CreatureSpawnEvent.SpawnReason.CUSTOM);feature.spawning(custom);assertFalse(custom.isCancelled());var tame=entity(Camel.class,"arrakis");when(tame.isTamed()).thenReturn(true);var protectedEvent=new CreatureSpawnEvent(tame,CreatureSpawnEvent.SpawnReason.NATURAL);feature.spawning(protectedEvent);assertFalse(protectedEvent.isCancelled());}}
 @Test void fireDeathsUseCookedDefinitionAndBloodAndRareWaterRolls(){for(boolean burning:new boolean[]{false,true})for(double roll:new double[]{.01999,.02,.19999,.2}){var animal=entity(Rabbit.class,"arrakis");when(animal.getFireTicks()).thenReturn(burning?20:0);var meat=mock(ItemStack.class);var hide=mock(ItemStack.class);var vial=mock(ItemStack.class);var blood=mock(ItemStack.class);var requested=new ArrayList<String>();var feature=new ArrakisEcology(mock(Plugin.class),id->{requested.add(id);return id.equals("jerboa_hide")?hide:id.equals("jerboa_water_vial")?vial:id.equals("blood_vial")?blood:meat;},()->roll);var event=new EntityDeathEvent(animal,mock(org.bukkit.damage.DamageSource.class),new ArrayList<>());feature.death(event);assertEquals(burning?"jerboa_cooked_meat":"jerboa_raw_meat",requested.getFirst());var expected=new ArrayList<>(List.of(meat,hide));if(roll<.2)expected.add(blood);if(roll<.02)expected.add(vial);assertEquals(expected,event.getDrops());}}
 @Test void suffocationImmunityDoesNotDependOnWater(){var wolf=entity(Wolf.class,"arrakis");when(wolf.getPersistentDataContainer().has(new NamespacedKey("dunerealms","tiny_worm_pet"),PersistentDataType.BYTE)).thenReturn(true);var feature=new ArrakisEcology(mock(Plugin.class),id->{throw new AssertionError();},()->0);var event=mock(EntityDamageEvent.class);when(event.getEntity()).thenReturn(wolf);when(event.getCause()).thenReturn(EntityDamageEvent.DamageCause.SUFFOCATION);feature.suffocation(event);verify(event).setCancelled(true);var attack=mock(EntityDamageEvent.class);when(attack.getEntity()).thenReturn(wolf);when(attack.getCause()).thenReturn(EntityDamageEvent.DamageCause.ENTITY_ATTACK);feature.suffocation(attack);verify(attack,never()).setCancelled(anyBoolean());}
}

