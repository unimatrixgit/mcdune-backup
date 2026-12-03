package com.example.dunerealms;
import java.util.*;
import java.lang.reflect.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
/** Called by Core's existing once-per-second exposure controller, not a new scheduler. */
public final class OrdosCold implements Listener {
 private static final Map<JavaPlugin,OrdosCold> INSTANCES=new WeakHashMap<>();
 private final JavaPlugin plugin;private final Map<UUID,Integer> exposure=new HashMap<>();
 private final Method suited;private final Field cloaked;
 private OrdosCold(JavaPlugin plugin){this.plugin=plugin;try{suited=plugin.getClass().getDeclaredMethod("wearingStillsuit",Player.class);suited.setAccessible(true);cloaked=plugin.getClass().getDeclaredField("ordosCloakedArmor");cloaked.setAccessible(true);}catch(ReflectiveOperationException e){throw new IllegalStateException("Core stillsuit contract changed",e);}Bukkit.getPluginManager().registerEvents(this,plugin);}
 public static boolean exposed(String world,int feet,int roof,boolean stillsuit,boolean exempt){return world.equals("sigma_draconis_iv")&&roof<=feet&&!stillsuit&&!exempt;}
 @SuppressWarnings("unchecked") private boolean suit(Player player){try{if((boolean)suited.invoke(plugin,player))return true;ItemStack[] saved=((Map<UUID,ItemStack[]>)cloaked.get(plugin)).get(player.getUniqueId());if(saved==null||saved.length!=4)return false;var key=new NamespacedKey("dunerealms","item");for(var item:saved)if(item==null||!item.hasItemMeta()||!"stillsuit".equals(item.getItemMeta().getPersistentDataContainer().get(key,PersistentDataType.STRING)))return false;return true;}catch(ReflectiveOperationException e){throw new IllegalStateException(e);}}
 public static void tick(JavaPlugin plugin){INSTANCES.computeIfAbsent(plugin,OrdosCold::new).update();}
 public static void close(JavaPlugin plugin){var cold=INSTANCES.remove(plugin);if(cold!=null){for(var id:new ArrayList<>(cold.exposure.keySet())){var p=Bukkit.getPlayer(id);if(p!=null)cold.clear(p);}HandlerList.unregisterAll(cold);}}
 private void clear(Player p){if(exposure.remove(p.getUniqueId())!=null)p.setFreezeTicks(0);}
 private void update(){int lethal=Math.max(30,plugin.getConfig().getInt("ordos-cold.lethal-seconds",240));
  for(var p:Bukkit.getOnlinePlayers()){
   boolean exempt=p.isDead()||p.getGameMode()==GameMode.CREATIVE||p.getGameMode()==GameMode.SPECTATOR||!plugin.getConfig().getBoolean("ordos-cold.enabled",true);
   if(!p.getWorld().getName().equals("sigma_draconis_iv")){clear(p);continue;}
   if(!exposed(p.getWorld().getName(),p.getLocation().getBlockY(),p.getWorld().getHighestBlockYAt(p.getLocation()),suit(p),exempt)){clear(p);continue;}
   int seconds=exposure.merge(p.getUniqueId(),1,Integer::sum);p.setFreezeTicks(p.getMaxFreezeTicks()+40);
   if(seconds==1||seconds%30==0)p.sendMessage(ChatColor.AQUA+"Ordos cold exposure: "+Math.max(0,lethal-seconds)+" seconds until fatal hypothermia. Find shelter or wear a stillsuit.");
   if(seconds>=lethal){clear(p);p.setHealth(0);}
  }
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void freeze(EntityDamageEvent event){if(event.getCause()==EntityDamageEvent.DamageCause.FREEZE&&event.getEntity() instanceof Player p&&exposure.containsKey(p.getUniqueId()))event.setCancelled(true);}
 @EventHandler(priority=EventPriority.LOWEST) public void quit(PlayerQuitEvent event){clear(event.getPlayer());}
}
