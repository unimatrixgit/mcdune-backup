package com.example.dunerealms;

import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.entity.Player;
import org.bukkit.event.block.*;
import org.bukkit.event.player.*;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;

class ArrakisWaterTest {
 private final ArrakisWater water=new ArrakisWater(mock(DuneCore.class),null,null);
 private Block block(String world,Material material){var b=mock(Block.class);var w=mock(World.class);when(w.getName()).thenReturn(world);when(b.getWorld()).thenReturn(w);when(b.getType()).thenReturn(material);return b;}
 @Test void ordinaryWaterPickupIsBlockedOnlyOnArrakisWhileLavaRemainsNative(){
  for(String world:new String[]{"arrakis","caladan"})for(Material material:new Material[]{Material.WATER,Material.LAVA}){
   var event=mock(PlayerBucketFillEvent.class);var source=block(world,material);when(event.getBlock()).thenReturn(source);when(event.getBlockClicked()).thenReturn(source);when(event.getBucket()).thenReturn(Material.BUCKET);when(event.getPlayer()).thenReturn(mock(Player.class));water.onFill(event);
   if(world.equals("arrakis")&&material==Material.WATER)verify(event).setCancelled(true);else verify(event,never()).setCancelled(anyBoolean());
  }
 }
 @Test void onlyBottleChangesAreAllowedForWaterCauldronsAndLavaStaysNative(){
  for(var reason:CauldronLevelChangeEvent.ChangeReason.values())for(Material target:new Material[]{Material.WATER_CAULDRON,Material.LAVA_CAULDRON}){
   var event=mock(CauldronLevelChangeEvent.class);var b=block("arrakis",Material.CAULDRON);var state=mock(BlockState.class);when(state.getType()).thenReturn(target);when(event.getBlock()).thenReturn(b);when(event.getNewState()).thenReturn(state);when(event.getReason()).thenReturn(reason);water.onCauldron(event);
   if(target==Material.WATER_CAULDRON&&reason!=CauldronLevelChangeEvent.ChangeReason.BOTTLE_FILL&&reason!=CauldronLevelChangeEvent.ChangeReason.BOTTLE_EMPTY)verify(event).setCancelled(true);else verify(event,never()).setCancelled(anyBoolean());
  }
 }
 @Test void regularSpongeCannotDrainArrakisSources(){var event=mock(SpongeAbsorbEvent.class);var sponge=block("arrakis",Material.SPONGE);when(event.getBlock()).thenReturn(sponge);water.onSponge(event);verify(event).setCancelled(true);}
}
