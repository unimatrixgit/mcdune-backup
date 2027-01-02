package com.example.dunerealms;

import java.util.UUID;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ArrakisSpiceHarvestTest {
    public interface Evidence extends Plugin {
        void withConfirmedSpiceHarvest(BlockBreakEvent original,Runnable reward);
    }

    @Test void onlyOneConfirmedRemovalEntersRewardAndQuestScope() throws Exception {
        var core=mock(DuneCore.class,CALLS_REAL_METHODS);
        var key=new NamespacedKey("dunerealms","item");
        var field=DuneCore.class.getDeclaredField("itemKey");
        field.setAccessible(true);
        field.set(core,key);

        var world=mock(World.class);
        when(world.getName()).thenReturn("arrakis");
        var block=mock(Block.class);
        when(block.getWorld()).thenReturn(world);
        when(block.getType()).thenReturn(Material.SUSPICIOUS_SAND);
        var oldState=mock(BlockState.class);
        when(oldState.getType()).thenReturn(Material.SUSPICIOUS_SAND);
        var player=mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        var inventory=mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        var shovel=mock(ItemStack.class);
        when(inventory.getItemInMainHand()).thenReturn(shovel);
        when(shovel.getType()).thenReturn(Material.IRON_SHOVEL);
        when(shovel.hasItemMeta()).thenReturn(true);
        var meta=mock(ItemMeta.class);
        when(shovel.getItemMeta()).thenReturn(meta);
        var data=mock(PersistentDataContainer.class);
        when(meta.getPersistentDataContainer()).thenReturn(data);
        when(data.get(key,PersistentDataType.STRING)).thenReturn("shovel");
        var scheduler=mock(BukkitScheduler.class);
        var pluginManager=mock(PluginManager.class);
        var evidence=mock(Evidence.class);
        when(evidence.isEnabled()).thenReturn(true);
        when(pluginManager.getPlugin("JarvisTranslator")).thenReturn(evidence);

        try(var bukkit=mockStatic(Bukkit.class)){
            bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
            bukkit.when(Bukkit::getPluginManager).thenReturn(pluginManager);
            var original=new BlockBreakEvent(block,player);
            var dropped=new BlockDropItemEvent(block,oldState,player,new java.util.ArrayList<>());
            original.setCancelled(true);
            core.onSpice(original);
            when(block.getType()).thenReturn(Material.AIR);
            core.finishSpiceHarvest(dropped);
            verifyNoInteractions(evidence);

            original.setCancelled(false);
            when(block.getType()).thenReturn(Material.SUSPICIOUS_SAND);
            core.onSpice(original);
            core.finishSpiceHarvest(dropped);
            when(block.getType()).thenReturn(Material.AIR);
            dropped.setCancelled(true);
            core.finishSpiceHarvest(dropped);
            verifyNoInteractions(evidence);

            dropped.setCancelled(false);
            core.finishSpiceHarvest(dropped);
            core.finishSpiceHarvest(dropped);
            verify(evidence,times(1)).withConfirmedSpiceHarvest(eq(original),any());
            verify(scheduler,never()).runTaskLater(any(Plugin.class),any(Runnable.class),anyLong());
        }
    }
}