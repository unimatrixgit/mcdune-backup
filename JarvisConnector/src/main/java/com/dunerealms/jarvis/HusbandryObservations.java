package com.dunerealms.jarvis;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Smoker;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Credits physical custom-item production or first pickup, never a menu preview. */
final class HusbandryObservations implements Listener {
 private static final NamespacedKey ID=new NamespacedKey("executableitems","ei-id"),SOURCE=new NamespacedKey("dunerealms","fauna_collect_source");
 private static final Map<String,String> CRAFTS=Map.of("jerboa_hide_paste","husbandry_hide_paste","spice_paste","husbandry_spice_paste","spice_cake","husbandry_spice_cake"),SMOKED=Map.of("jerboa_leather","husbandry_leather","spice_bread","husbandry_spice_bread"),DROPS=Map.of("chukka_egg","husbandry_collect_egg","jerboa_hide","husbandry_collect_hide");
 private final JavaPlugin plugin;private final QuestObservations receipts;private final String server;private final Set<String> pending=new HashSet<>();
 HusbandryObservations(JavaPlugin plugin,QuestObservations receipts,String server){this.plugin=plugin;this.receipts=receipts;this.server=server;Bukkit.getPluginManager().registerEvents(this,plugin);}
 private boolean enabled(Player p){return server.equals("arrakis")&&QuestObservations.observationsEnabled(plugin.getConfig(),"fauna-quest-observations-enabled")&&p.isOnline()&&!p.isDead()&&(p.getGameMode()==GameMode.SURVIVAL||p.getGameMode()==GameMode.ADVENTURE)&&p.getWorld().getName().equalsIgnoreCase("arrakis");}
 static String itemId(ItemStack item){return item==null||item.isEmpty()||!item.hasItemMeta()?null:item.getItemMeta().getPersistentDataContainer().get(ID,PersistentDataType.STRING);}
 private static String source(ItemStack item){return item==null||item.isEmpty()||!item.hasItemMeta()?null:item.getItemMeta().getPersistentDataContainer().get(SOURCE,PersistentDataType.STRING);}
 private static int count(Player p,String id){int n=0;for(var item:p.getInventory().getStorageContents())if(id.equals(itemId(item)))n+=item.getAmount();var cursor=p.getItemOnCursor();if(id.equals(itemId(cursor)))n+=cursor.getAmount();return n;}
 private static int countSource(Player p,String marker){int n=0;for(var item:p.getInventory().getStorageContents())if(marker.equals(source(item)))n+=item.getAmount();return n;}
 private static void clearSource(ItemStack item){if(item==null||item.isEmpty()||!item.hasItemMeta())return;var meta=item.getItemMeta();meta.getPersistentDataContainer().remove(SOURCE);item.setItemMeta(meta);}
 private void production(Player p,Cancellable event,String id,String kind){
  if(kind==null||!enabled(p))return;String token=p.getUniqueId()+":"+id;if(!pending.add(token))return;int before=count(p,id);UUID world=p.getWorld().getUID(),reference=UUID.randomUUID();
  Bukkit.getScheduler().runTask(plugin,()->{pending.remove(token);if(!event.isCancelled()&&enabled(p)&&p.getWorld().getUID().equals(world)){int delta=count(p,id)-before;if(delta>0)receipts.husbandry(p,kind,reference,Math.min(delta,64));}});
 }
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void craft(CraftItemEvent event){if(!(event.getWhoClicked() instanceof Player p))return;String id=itemId(event.getCurrentItem());if(id!=null&&CRAFTS.containsKey(id))production(p,event,id,CRAFTS.get(id));}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void extract(InventoryClickEvent event){if(!(event.getWhoClicked() instanceof Player p)||event.getRawSlot()!=2||!(event.getView().getTopInventory().getHolder() instanceof Smoker))return;String id=itemId(event.getCurrentItem());if(id!=null&&SMOKED.containsKey(id))production(p,event,id,SMOKED.get(id));}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void pickup(EntityPickupItemEvent event){
  if(!(event.getEntity() instanceof Player p)||!enabled(p))return;var item=event.getItem().getItemStack();String id=itemId(item),marker=source(item);if(id==null||marker==null||!DROPS.containsKey(id))return;UUID reference;try{reference=UUID.fromString(marker);}catch(IllegalArgumentException invalid){return;}
  String token=p.getUniqueId()+":"+marker;if(!pending.add(token))return;int before=countSource(p,marker),amount=item.getAmount()-event.getRemaining();UUID world=p.getWorld().getUID();
  Bukkit.getScheduler().runTask(plugin,()->{pending.remove(token);if(event.isCancelled()||!enabled(p)||!p.getWorld().getUID().equals(world))return;int delta=Math.min(amount,countSource(p,marker)-before);if(delta<=0||!receipts.husbandry(p,DROPS.get(id),reference,Math.min(delta,64)))return;
   for(int slot=0;slot<p.getInventory().getSize();slot++){var stack=p.getInventory().getItem(slot);if(marker.equals(source(stack))){clearSource(stack);p.getInventory().setItem(slot,stack);}}if(event.getItem().isValid()){var rest=event.getItem().getItemStack();if(marker.equals(source(rest))){clearSource(rest);event.getItem().setItemStack(rest);}}
  });
 }
}
