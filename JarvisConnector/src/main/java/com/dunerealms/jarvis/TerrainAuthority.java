package com.dunerealms.jarvis;

import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.event.*;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.plugin.Plugin;

/** WorldGuard owns terrain access. Never clears another plugin's cancellation. */
final class TerrainAuthority implements Listener {
 private static final Set<String> ENGINES=Set.of("Towny","MedievalFactions");
 private static final Set<String> EVENTS=Set.of(
  "block.BlockBreakEvent","block.BlockPlaceEvent","block.BlockMultiPlaceEvent",
  "block.BlockBurnEvent","block.BlockIgniteEvent","block.BlockSpreadEvent",
  "block.BlockFadeEvent","block.BlockGrowEvent","block.BlockFormEvent",
  "block.EntityBlockFormEvent","block.BlockFromToEvent","block.LeavesDecayEvent",
  "block.BlockPistonExtendEvent","block.BlockPistonRetractEvent","block.BlockExplodeEvent",
  "block.BlockFertilizeEvent","block.SpongeAbsorbEvent","block.MoistureChangeEvent",
  "world.StructureGrowEvent","entity.EntityChangeBlockEvent","entity.EntityExplodeEvent",
  "entity.EntityPlaceEvent","hanging.HangingPlaceEvent","hanging.HangingBreakEvent",
  "hanging.HangingBreakByEntityEvent","player.PlayerInteractEvent",
  "player.PlayerInteractEntityEvent","player.PlayerInteractAtEntityEvent",
  "player.PlayerBucketFillEvent","player.PlayerBucketEmptyEvent",
  "player.PlayerBucketEntityEvent","inventory.InventoryMoveItemEvent");
 private final Plugin owner;
 private TerrainAuthority(Plugin owner){this.owner=owner;}
 static void start(Plugin owner){var policy=new TerrainAuthority(owner);Bukkit.getPluginManager().registerEvents(policy,owner);policy.apply();}
 static boolean nativeEngine(String name){return ENGINES.contains(name);}
 static int detach(HandlerList handlers){int removed=0;for(var handler:handlers.getRegisteredListeners())if(nativeEngine(handler.getPlugin().getName())){handlers.unregister(handler);removed++;}return removed;}
 private void apply(){
  var wg=Bukkit.getPluginManager().getPlugin("WorldGuard");
  if(wg==null||!wg.isEnabled())return; // Keep native protection if WorldGuard is absent.
  int removed=0;
  var visited=java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<HandlerList,Boolean>());
  for(String event:EVENTS)try{
   var type=Class.forName("org.bukkit.event."+event);
   var handlers=(HandlerList)type.getMethod("getHandlerList").invoke(null);
   if(!visited.add(handlers))continue;
   removed+=detach(handlers);
  }catch(ReflectiveOperationException failure){throw new IllegalStateException("Cannot apply terrain authority for "+event,failure);}
  owner.getLogger().info("WorldGuard terrain authority: removed "+removed+" Towny/Factions terrain handlers; native rosters, homes and PvP handlers retained.");
 }
 @EventHandler(priority=EventPriority.MONITOR) public void loaded(ServerLoadEvent event){apply();}
 @EventHandler(priority=EventPriority.MONITOR) public void enabled(PluginEnableEvent event){String name=event.getPlugin().getName();if(nativeEngine(name)||name.equals("WorldGuard"))apply();}
}
