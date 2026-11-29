package com.dunerealms.menus;

import java.util.*;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.view.AnvilView;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;

class RiaInputLifecycleTest {
 @SuppressWarnings("unchecked")
 private static RiaInput input(DuneMenusPlugin plugin,Player player,AnvilView view,UUID world,Consumer<String> done)throws Exception{
  var input=new RiaInput(plugin);
  var field=RiaInput.class.getDeclaredField("entries");field.setAccessible(true);
  var entry=Class.forName(RiaInput.class.getName()+"$Entry").getDeclaredConstructor(AnvilView.class,UUID.class,Consumer.class);entry.setAccessible(true);
  ((Map<UUID,Object>)field.get(input)).put(player.getUniqueId(),entry.newInstance(view,world,done));
  return input;
 }
 @Test void submitConsumesTemporaryInventoryAndRunsOnlyOnce()throws Exception{
  try(var bukkit=mockStatic(Bukkit.class)){
   var plugin=mock(DuneMenusPlugin.class);var player=mock(Player.class);var world=mock(World.class);UUID id=UUID.randomUUID(),location=UUID.randomUUID();
   when(player.getUniqueId()).thenReturn(id);when(player.isOnline()).thenReturn(true);when(player.getWorld()).thenReturn(world);when(world.getUID()).thenReturn(location);
   var view=mock(AnvilView.class);var inventory=mock(AnvilInventory.class);when(view.getTopInventory()).thenReturn(inventory);when(view.getRenameText()).thenReturn("ria-0123456789abcdef0123456789abcdef");when(player.getOpenInventory()).thenReturn(view);
   var scheduler=mock(BukkitScheduler.class);bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
   doAnswer(c->{((Runnable)c.getArgument(1)).run();return null;}).when(scheduler).runTask(eq(plugin),any(Runnable.class));
   Consumer<String> done=mock(Consumer.class);var input=input(plugin,player,view,location,done);
   var click=mock(InventoryClickEvent.class);when(click.getWhoClicked()).thenReturn(player);when(click.getView()).thenReturn(view);when(click.getRawSlot()).thenReturn(2);
   input.click(click);input.click(click);
   verify(click).setCancelled(true);verify(inventory).clear();verify(player).closeInventory();verify(done).accept("RIA-0123456789ABCDEF0123456789ABCDEF");verifyNoMoreInteractions(done);
  }
 }
 @Test void replacementViewCleansInputWithoutReopeningTheOldMenu()throws Exception{
  var plugin=mock(DuneMenusPlugin.class);var player=mock(Player.class);when(player.getUniqueId()).thenReturn(UUID.randomUUID());
  var view=mock(AnvilView.class);var inventory=mock(AnvilInventory.class);when(view.getTopInventory()).thenReturn(inventory);
  Consumer<String> done=mock(Consumer.class);var input=input(plugin,player,view,UUID.randomUUID(),done);
  var event=mock(InventoryCloseEvent.class);when(event.getPlayer()).thenReturn(player);when(event.getView()).thenReturn(view);when(event.getReason()).thenReturn(InventoryCloseEvent.Reason.OPEN_NEW);
  input.closed(event);input.closed(event);
  verify(inventory).clear();verifyNoInteractions(done);
 }
}
