package com.example.dunerealms;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.Cancellable;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.*;
import org.bukkit.persistence.*;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.*;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class MakerEcologyActionsTest {
    private PersistentDataContainer tags() {
        var tags = mock(PersistentDataContainer.class); Map<NamespacedKey,Object> values = new HashMap<>();
        doAnswer(call -> { values.put(call.getArgument(0),call.getArgument(2)); return null; }).when(tags).set(any(),any(),any());
        when(tags.get(any(),any())).thenAnswer(call -> values.get(call.getArgument(0)));
        when(tags.has(any(),any())).thenAnswer(call -> values.containsKey(call.getArgument(0)));
        doAnswer(call -> { values.remove(call.getArgument(0)); return null; }).when(tags).remove(any()); return tags;
    }
    private final class Rig implements AutoCloseable {
        final DuneCore plugin=mock(DuneCore.class); final SandwormMobs worms=mock(SandwormMobs.class);
        final World world=mock(World.class); final Frog maker=mock(Frog.class); final BukkitScheduler scheduler=mock(BukkitScheduler.class);
        final NamespacedKey birth=new NamespacedKey("dunecore","little_maker_birth"); final long born=System.currentTimeMillis()-7*3_600_000L+60_000;
        final List<Runnable> scheduled=new ArrayList<>(); final MockedStatic<Bukkit> bukkit=mockStatic(Bukkit.class); final MakerEcologyActions actions;
        Rig() {
            when(plugin.getName()).thenReturn("DuneCore"); when(plugin.namespace()).thenReturn("dunecore");
            when(worms.profile()).thenReturn(WormWorldProfile.ARRAKIS);
            when(worms.timing()).thenReturn(WormLifeCycle.Timing.defaults());
            when(world.getName()).thenReturn("arrakis"); when(world.getEnvironment()).thenReturn(World.Environment.NORMAL); when(world.isChunkLoaded(anyInt(),anyInt())).thenReturn(true);
            when(maker.getLocation()).thenReturn(new Location(world,0,70,0)); when(maker.getWorld()).thenReturn(world);
            when(maker.isValid()).thenReturn(true); when(maker.getUniqueId()).thenReturn(UUID.randomUUID());
            var makerTags=tags(); when(maker.getPersistentDataContainer()).thenReturn(makerTags); maker.getPersistentDataContainer().set(birth,PersistentDataType.LONG,born);
            bukkit.when(Bukkit::getScheduler).thenReturn(scheduler); bukkit.when(Bukkit::getPluginManager).thenReturn(mock(PluginManager.class));
            when(scheduler.runTaskTimer(eq(plugin),any(Runnable.class),anyLong(),anyLong())).thenReturn(mock(BukkitTask.class));
            when(scheduler.runTask(eq(plugin),any(Runnable.class))).thenAnswer(call -> { scheduled.add(call.getArgument(1)); return mock(BukkitTask.class); });
            actions=new MakerEcologyActions(plugin,worms,birth);
        }
        public void close() { actions.close(); bukkit.close(); }
    }
    private EntityDeathEvent death(Rig rig) {
        LivingEntity victim=mock(LivingEntity.class); var victimTags=tags(); when(victim.getPersistentDataContainer()).thenReturn(victimTags);
        victim.getPersistentDataContainer().set(new NamespacedKey("dunerealms","jerboa"),PersistentDataType.BYTE,(byte)1);
        when(victim.isDead()).thenReturn(true);
        EntityDamageByEntityEvent damage=mock(EntityDamageByEntityEvent.class); when(damage.getDamager()).thenReturn(rig.maker); when(victim.getLastDamageCause()).thenReturn(damage);
        EntityDeathEvent event=mock(EntityDeathEvent.class,withSettings().extraInterfaces(Cancellable.class));
        when(event.getEntity()).thenReturn(victim); when(event.getDrops()).thenReturn(new ArrayList<>()); return event;
    }
    @Test void confirmedPreyDeathAgesMakerExactlyOnceEvenWhenReceiptReplayed() {
        try (Rig rig=new Rig()) {
            var event=death(rig); rig.actions.eaten(event); rig.actions.eaten(event);
            rig.scheduled.forEach(Runnable::run);
            assertEquals(rig.born-15*60_000L,rig.maker.getPersistentDataContainer().get(rig.birth,PersistentDataType.LONG));
        }
    }
    @Test void LaterCancellationPreventsMealAgeCredit() {
        try (Rig rig=new Rig()) {
            var event=death(rig); rig.actions.eaten(event); when(((Cancellable)event).isCancelled()).thenReturn(true);
            rig.scheduled.forEach(Runnable::run);
            assertEquals(rig.born,rig.maker.getPersistentDataContainer().get(rig.birth,PersistentDataType.LONG));
        }
    }
    @Test void CancelledBucketInteractionNeverConsumesOrMintsAnything() {
        try (Rig rig=new Rig()) {
            Player player=mock(Player.class); PlayerInventory inventory=mock(PlayerInventory.class); ItemStack bucket=mock(ItemStack.class);
            when(player.getInventory()).thenReturn(inventory); when(player.isOnline()).thenReturn(true); when(player.getWorld()).thenReturn(rig.world);
            when(player.getLocation()).thenReturn(new Location(rig.world,0,70,0)); when(bucket.getType()).thenReturn(Material.WATER_BUCKET); when(bucket.getAmount()).thenReturn(1); when(bucket.clone()).thenReturn(bucket);
            when(inventory.getItem(EquipmentSlot.HAND)).thenReturn(bucket);
            PlayerInteractEntityEvent event=new PlayerInteractEntityEvent(player,rig.maker,EquipmentSlot.HAND);
            rig.actions.ritual(event); event.setCancelled(true); rig.scheduled.forEach(Runnable::run);
            verify(inventory,never()).setItem(any(EquipmentSlot.class),any()); verify(rig.maker,never()).remove();
            verify(rig.world,never()).dropItemNaturally(any(Location.class),any(ItemStack.class));
        }
    }
}
