package com.dunerealms.gui;

import java.util.*;
import java.util.regex.Pattern;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Cosmetic model component only: never changes grades, identity, material, lore, attributes or amounts. */
final class CentralItemModels implements Listener {
 private final JavaPlugin plugin;
 private final Set<UUID> pending=new HashSet<>();
 CentralItemModels(JavaPlugin plugin){this.plugin=plugin;plugin.getServer().getPluginManager().registerEvents(this,plugin);for(Player player:plugin.getServer().getOnlinePlayers())later(player);}
 static boolean style(ItemStack item){
  if(item==null||!item.hasItemMeta())return false;
  var meta=item.getItemMeta();var data=meta.getPersistentDataContainer();
  String id=data.get(new NamespacedKey("executableitems","ei-id"),PersistentDataType.STRING);
  if(id==null)id=data.get(new NamespacedKey("dunerealms","item"),PersistentDataType.STRING);
  String quality=data.get(new NamespacedKey("dunerealms","quality"),PersistentDataType.STRING);
  var key=new NamespacedKey("dunerealms","equipment_mark");String mark=data.get(key,PersistentDataType.STRING);
  if(mark==null){Integer number=data.get(key,PersistentDataType.INTEGER);if(number!=null)mark=number.toString();}
  var before=meta.getItemModel();String target=CentralItemModelPolicy.resolve(item.getType().name(),before==null?null:before.toString(),quality,mark,id);
  var after=target==null?null:NamespacedKey.fromString(target);
  if(Objects.equals(before,after))return false;
  meta.setItemModel(after);item.setItemMeta(meta);return true;
 }
 private void later(Player player){if(!pending.add(player.getUniqueId()))return;Bukkit.getScheduler().runTask(plugin,()->{pending.remove(player.getUniqueId());if(!player.isOnline())return;refresh(player.getInventory());var top=player.getOpenInventory().getTopInventory();var holder=top.getHolder();if(holder instanceof org.bukkit.block.BlockState||holder instanceof org.bukkit.block.DoubleChest)refresh(top);var cursor=player.getItemOnCursor();if(style(cursor))player.setItemOnCursor(cursor);});}
 private void refresh(Inventory inventory){for(int i=0;i<inventory.getSize();i++){var item=inventory.getItem(i);if(style(item))inventory.setItem(i,item);}}
 @EventHandler(priority=EventPriority.MONITOR)public void join(PlayerJoinEvent event){later(event.getPlayer());}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)public void held(PlayerItemHeldEvent event){later(event.getPlayer());}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)public void click(InventoryClickEvent event){if(event.getWhoClicked() instanceof Player player)later(player);}
 @EventHandler(priority=EventPriority.MONITOR)public void opened(InventoryOpenEvent event){if(event.getPlayer() instanceof Player player)later(player);}
 @EventHandler(priority=EventPriority.MONITOR)public void closed(InventoryCloseEvent event){if(event.getPlayer() instanceof Player player)later(player);}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)public void pickup(EntityPickupItemEvent event){if(event.getEntity() instanceof Player player)later(player);}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)public void spawned(ItemSpawnEvent event){var stack=event.getEntity().getItemStack();if(style(stack))event.getEntity().setItemStack(stack);}
}
