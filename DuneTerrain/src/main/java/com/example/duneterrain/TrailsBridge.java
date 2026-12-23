package com.example.duneterrain;

import java.lang.reflect.*;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.*;
import org.bukkit.plugin.Plugin;

/** Native Trails owns wear, counters and decay. Only provenance and brush input live here. */
public final class TrailsBridge implements Listener {
 private static final NamespacedKey ORIGIN=new NamespacedKey("dunerealms","trail_original_data");
 private final Plugin owner;
 private TrailsBridge(Plugin owner){this.owner=owner;}
 public static void start(Plugin owner){Bukkit.getPluginManager().registerEvents(new TrailsBridge(owner),owner);}
 private Plugin engine(){Plugin plugin=Bukkit.getPluginManager().getPlugin("Trails");return plugin!=null&&plugin.isEnabled()?plugin:null;}
 private PersistentDataContainer data(Plugin plugin,Block block)throws ReflectiveOperationException{
  return (PersistentDataContainer)plugin.getClass().getClassLoader().loadClass("me.ccrama.Trails.customblockdata.CustomBlockData").getConstructor(Block.class,Plugin.class).newInstance(block,plugin);
 }
 static Object nativeListener(Plugin plugin)throws ReflectiveOperationException{
  Class<?> result=plugin.getClass().getClassLoader().loadClass("me.ccrama.Trails.listeners.MoveEventListener");
  // Resolve this one API method without resolving optional PAPI hook return types.
  try{return MethodHandles.publicLookup().findVirtual(plugin.getClass(),"getMoveEventListener",MethodType.methodType(result)).invoke(plugin);}catch(Throwable failure){throw new ReflectiveOperationException("Native Trails movement API unavailable",failure);}
 }
 private Object listener(Plugin plugin)throws ReflectiveOperationException{return nativeListener(plugin);}
 private Object link(Plugin plugin,Block block)throws ReflectiveOperationException{Object listener=listener(plugin);return listener.getClass().getMethod("getLink",Block.class).invoke(listener,block);}
 private static boolean player(Player p){return p.getGameMode()==GameMode.SURVIVAL||p.getGameMode()==GameMode.ADVENTURE;}
 private void failure(Exception failure){owner.getLogger().warning("Native trail brush unavailable: "+failure.getClass().getSimpleName());}
 @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=true) public void step(PlayerMoveEvent event){
  if(event.getTo()==null||!player(event.getPlayer())||event.getPlayer().isFlying()||event.getPlayer().isInsideVehicle()||event.getFrom().getWorld()!=event.getTo().getWorld()||event.getFrom().getBlockX()==event.getTo().getBlockX()&&event.getFrom().getBlockZ()==event.getTo().getBlockZ())return;
  Plugin plugin=engine();if(plugin==null)return;Block block=event.getFrom().clone().subtract(0,.1,0).getBlock();
  try{if(link(plugin,block)==null)return;PersistentDataContainer data=data(plugin,block);if(!data.has(ORIGIN,PersistentDataType.STRING))data.set(ORIGIN,PersistentDataType.STRING,block.getBlockData().getAsString());}catch(ReflectiveOperationException failure){failure(failure);}
 }
 @EventHandler(priority=EventPriority.HIGHEST) public void brush(PlayerInteractEvent event){
  if(event.getAction()!=Action.RIGHT_CLICK_BLOCK||event.getHand()!=EquipmentSlot.HAND||event.getClickedBlock()==null||event.getItem()==null||event.getItem().getType()!=Material.BRUSH||!player(event.getPlayer()))return;
  Plugin plugin=engine();if(plugin==null)return;Block block=event.getClickedBlock();
  try{
   PersistentDataContainer data=data(plugin,block);String original=data.get(ORIGIN,PersistentDataType.STRING);if(original==null)return;
   NamespacedKey walks=new NamespacedKey(plugin,"w"),name=new NamespacedKey(plugin,"n");if(!data.has(walks,PersistentDataType.INTEGER)&&!data.has(name,PersistentDataType.STRING))return;
   Object current=link(plugin,block);if(current==null){clear(plugin,block);return;}
   BlockData restore=Bukkit.createBlockData(original);Class<?> type=current.getClass();Object first=current;
   // Reuse the plugin's own reverse-stage implementation and bookkeeping.
   Class<?> decay=plugin.getClass().getClassLoader().loadClass("me.ccrama.Trails.compatibility.DecayTask");
   for(int i=0;i<32;i++){
    Object previous=type.getMethod("getPrevious").invoke(first);if(previous==null)break;
    data.set(walks,PersistentDataType.INTEGER,0);decay.getMethod("decayPath",Block.class,type).invoke(null,block,first);first=previous;
   }
   // A chain may have been entered at DIRT or COARSE_DIRT rather than GRASS.
   // Stored provenance, not the chain's first stage, defines the actual original.
   if(!block.getBlockData().matches(restore)){BlockData before=block.getBlockData();Material beforeType=block.getType();block.setBlockData(restore,true);log(event.getPlayer().getName(),block,beforeType,before,restore.getMaterial(),restore);}
   clear(plugin,block);event.setCancelled(true);event.getPlayer().swingMainHand();block.getWorld().playSound(block.getLocation(),Sound.ITEM_BRUSH_BRUSHING_GENERIC,.5f,1);
  }catch(ReflectiveOperationException|IllegalArgumentException failure){failure(failure);}
 }
 private void clear(Plugin plugin,Block block)throws ReflectiveOperationException{PersistentDataContainer data=data(plugin,block);data.remove(ORIGIN);data.remove(new NamespacedKey(plugin,"w"));data.remove(new NamespacedKey(plugin,"n"));}
 private void log(String actor,Block block,Material before,BlockData old,Material after,BlockData next){
  Plugin cp=Bukkit.getPluginManager().getPlugin("CoreProtect");if(cp==null||!cp.isEnabled())return;
  try{Object api=cp.getClass().getMethod("getAPI").invoke(cp);api.getClass().getMethod("logRemoval",String.class,Location.class,Material.class,BlockData.class).invoke(api,actor,block.getLocation(),before,old);api.getClass().getMethod("logPlacement",String.class,Location.class,Material.class,BlockData.class).invoke(api,actor,block.getLocation(),after,next);}catch(ReflectiveOperationException failure){owner.getLogger().warning("Trail brush CoreProtect logging unavailable");}
 }
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void placed(BlockPlaceEvent event){Plugin plugin=engine();if(plugin!=null)try{clear(plugin,event.getBlock());}catch(ReflectiveOperationException failure){failure(failure);}}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void broken(BlockBreakEvent event){Plugin plugin=engine();if(plugin!=null)try{clear(plugin,event.getBlock());}catch(ReflectiveOperationException failure){failure(failure);}}
}
