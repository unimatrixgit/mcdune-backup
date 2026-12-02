package com.dunerealms.gui;

import java.util.*;
import java.util.function.Predicate;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.*;
import org.bukkit.plugin.java.JavaPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

/** A sealed saved design shown in a non-withdrawable inventory. No give action. */
final class ItemPreviewMenu implements Listener {
 private final JavaPlugin plugin;private final HouseBridge bridge;private final Predicate<Player> panels;private final Map<UUID,UUID> pending=new HashMap<>();
 private static final class Panel implements InventoryHolder {final UUID owner;final Inventory inventory;Panel(Player player){owner=player.getUniqueId();inventory=Bukkit.createInventory(this,27,Component.text("Saved item · preview",NamedTextColor.GOLD));}public Inventory getInventory(){return inventory;}}
 ItemPreviewMenu(JavaPlugin plugin,HouseBridge bridge,Predicate<Player> panels){this.plugin=plugin;this.bridge=bridge;this.panels=panels;Bukkit.getPluginManager().registerEvents(this,plugin);}
 void open(Player player,UUID id,int revision){
  UUID owner=player.getUniqueId(),world=player.getWorld().getUID();if(pending.containsKey(owner))return;UUID token=UUID.randomUUID();pending.put(owner,token);player.closeInventory();player.sendMessage(Component.text("Jarvis executing matrix",NamedTextColor.GOLD));
  Bukkit.getScheduler().runTaskAsynchronously(plugin,()->{com.google.gson.JsonObject data=null;String error=null;try{data=bridge.itemPreview(owner,id,revision);}catch(Exception failure){error=failure instanceof java.io.IOException?failure.getMessage():"The saved item preview is unavailable. Refresh the website editor.";}var received=data;String message=error;if(!plugin.isEnabled())return;
   Bukkit.getScheduler().runTask(plugin,()->{if(!token.equals(pending.get(owner)))return;pending.remove(owner);if(!player.isOnline()||!world.equals(player.getWorld().getUID()))return;if(message!=null){player.sendMessage(Component.text(message,NamedTextColor.RED));return;}if(player.getOpenInventory().getType()!=InventoryType.CRAFTING)return;
    try{var item=bridge.buildItemPreview(player,received,panels.test(player)&&!BedrockForms.isBedrock(player));if(BedrockForms.isBedrock(player)){var plain=PlainTextComponentSerializer.plainText();String body=plain.serialize(item.getItemMeta().displayName())+"\n"+String.join("\n",item.getItemMeta().lore().stream().map(plain::serialize).toList());BedrockForms.show(plugin,player,"Saved item preview",body,List.of(new BedrockForms.Choice("Close","Return to the world",()->{})));return;}var panel=new Panel(player);panel.inventory.setItem(13,item);var close=new ItemStack(Material.BARRIER);var meta=close.getItemMeta();meta.displayName(Component.text("Close preview",NamedTextColor.GOLD));meta.lore(List.of(Component.text("This view cannot issue or withdraw items.",NamedTextColor.GRAY)));close.setItemMeta(meta);panel.inventory.setItem(22,close);if(MCGUIMenus.show(player,"Saved item preview","Your registered item design",panel.inventory,Map.of(22,()->{}),null))return;player.openInventory(panel.inventory);}
    catch(Exception invalid){player.sendMessage(Component.text(invalid instanceof IllegalArgumentException&&invalid.getMessage()!=null?invalid.getMessage():"This saved design cannot be previewed in the current world.",NamedTextColor.RED));}
   });
  });
 }
 @EventHandler(priority=EventPriority.HIGHEST) public void click(InventoryClickEvent event){if(!(event.getView().getTopInventory().getHolder() instanceof Panel panel))return;event.setCancelled(true);if(event.getWhoClicked() instanceof Player player&&panel.owner.equals(player.getUniqueId())&&event.getRawSlot()==22)Bukkit.getScheduler().runTask(plugin,()->{if(player.isOnline()&&player.getOpenInventory().getTopInventory()==panel.inventory)player.closeInventory();});}
 @EventHandler(priority=EventPriority.HIGHEST) public void drag(InventoryDragEvent event){if(event.getView().getTopInventory().getHolder() instanceof Panel)event.setCancelled(true);}
 @EventHandler public void quit(PlayerQuitEvent event){pending.remove(event.getPlayer().getUniqueId());}
 void close(){pending.clear();for(Player player:Bukkit.getOnlinePlayers())if(player.getOpenInventory().getTopInventory().getHolder() instanceof Panel)player.closeInventory();}
}
