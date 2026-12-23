package com.dunerealms.gui;

import com.google.gson.JsonObject;
import java.math.BigDecimal;
import java.util.*;
import java.util.function.Consumer;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.plugin.java.JavaPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/** Arrakis-only presentation. The existing connector checkpoints inventory;
 * the central bank verifies the receipt and pays from P&O exactly once. */
final class SpiceMenus implements Listener {
 private final JavaPlugin plugin;private final HouseBridge bridge;private final Consumer<Player> back;
 private final Set<UUID> busy=new HashSet<>();
 private static final class Panel implements InventoryHolder{
  final UUID owner;final Inventory inventory;final Map<Integer,Runnable> actions=new HashMap<>();final GuiSession gate;
  Panel(Player p){owner=p.getUniqueId();gate=new GuiSession(owner);inventory=Bukkit.createInventory(this,27,Component.text(salusa(p)?"Salusa · Light Spice buyer":"Arrakis · Spice buyer",NamedTextColor.GOLD));}public Inventory getInventory(){return inventory;}
 }
 SpiceMenus(JavaPlugin plugin,HouseBridge bridge,Consumer<Player> back){this.plugin=plugin;this.bridge=bridge;this.back=back;Bukkit.getPluginManager().registerEvents(this,plugin);}
 private static boolean arrakis(Player p){return p.isOnline()&&p.getWorld().getName().equals("arrakis")&&p.getWorld().getEnvironment()==World.Environment.NORMAL;}
 private static boolean salusa(Player p){return p.isOnline()&&p.getWorld().getName().equals("salusa_secundus")&&p.getWorld().getEnvironment()==World.Environment.NORMAL;}
 private static boolean market(Player player){return arrakis(player)||salusa(player);}
 private static boolean eligible(Player player,String channel){return channel.equals("light")?salusa(player):arrakis(player);}
 private static String money(long amount){return BigDecimal.valueOf(amount,2).toPlainString()+" DM";}
 private static JsonObject action(String name){var q=new JsonObject();q.addProperty("action",name);return q;}
 private void call(Player p,JsonObject q,Consumer<JsonObject> done){ call(p,q,done,false); }
 private void call(Player p,JsonObject q,Consumer<JsonObject> done,boolean silent){
  if(!market(p)){p.sendMessage("Spice buyers are available on Arrakis and Salusa Secundus.");return;}if(!busy.add(p.getUniqueId())){p.sendMessage("Your spice sale is being processed.");return;}
  Bukkit.getScheduler().runTaskAsynchronously(plugin,()->{JsonObject data=null;String error=null;try{data=bridge.spice(p.getUniqueId(),q);}catch(Exception e){error=e.getMessage();}var result=data;var message=error;if(!plugin.isEnabled())return;Bukkit.getScheduler().runTask(plugin,()->{busy.remove(p.getUniqueId());if(!p.isOnline())return;if(result==null||result.has("rejectedStatus")){if(silent)return;p.sendMessage(result!=null&&result.has("message")?result.get("message").getAsString():message==null?"Spice service unavailable. No unconfirmed inventory sale is made; committed sales remain payable.":message);return;}done.accept(result);});});
 }
 void open(Player p){open(p,null);}
 void open(Player p,String selected){
  if(!market(p)){p.sendMessage("Spice buyers are available on Arrakis and Salusa Secundus.");return;}
  if(salusa(p)){
   var panel=new Panel(p);
   int lightCount;
   try{lightCount=bridge.spiceCount(p,"light");}catch(Exception e){p.sendMessage("Light Spice inventory unavailable.");return;}
   put(panel,4,Material.YELLOW_DYE,"Light Spice",lightCount+" units · 25% of the Guild rate",()->review(p,"light"),null);
   put(panel,26,Material.GOLD_INGOT,"Collect pending payments","Retry committed P&O spice payments",()->recover(p),null);
   put(panel,22,Material.ARROW,"Back","Imperial Codex",()->back.accept(p),null);show(p,panel);return;
  }
  var panel=new Panel(p);int guildCount;
  try{guildCount=bridge.spiceCount(p,"guild");}catch(Exception e){p.sendMessage("Spice inventory unavailable.");return;}
  put(panel,4,Material.ORANGE_DYE,"Melange Spice",guildCount+" raw-spice units (1 block = 9)\nP&O pays your personal bank account",null,null);
  put(panel,11,Material.PLAYER_HEAD,"Spacing Guild · Navigator","Sell eligible guild spice at the current authorised rate\nReview your sale",()->review(p,"guild"),"spice_guild");
  put(panel,15,Material.PLAYER_HEAD,"Smuggler · Esmar Tuek","Contraband spice only\nAn active Smuggler quest is required and checked at sale",()->review(p,"smuggler"),"spice_smuggler");
  put(panel,26,Material.GOLD_INGOT,"Collect pending payments","Retry committed P&O spice payments",()->recover(p),null);
  put(panel,22,Material.ARROW,"Back","Imperial Codex",()->back.accept(p),null);show(p,panel);
 }
 private void review(Player p,String channel){
  if(!eligible(p,channel))return;int count;try{count=bridge.spiceCount(p,channel);}catch(Exception e){p.sendMessage("Spice inventory unavailable.");return;}
  if(count==0){p.sendMessage("You have no matching spice for this buyer.");return;}var panel=new Panel(p);
  put(panel,13,channel.equals("light")?Material.YELLOW_DYE:Material.ORANGE_DYE,"Sell "+count+(channel.equals("light")?" Light Spice":" spice"),(channel.equals("light")?"Salusa buyer · 25% of the Guild rate":channel.equals("guild")?"Spacing Guild":"Esmar Tuek")+"\nCurrent authorised price and Trust levy applied at confirmation.\nP&O pays your personal bank account.",null,null);
  put(panel,11,Material.ARROW,"Back","Choose buyer",()->open(p),null);put(panel,15,Material.EMERALD,"Confirm sale","Sell all "+count+" eligible spice",()->sellAll(p,channel,count),null);show(p,panel);
 }
 void sellAll(Player p,String channel){sellAll(p,channel,null);}
 private void sellAll(Player p,String channel,Integer expectedCount){
  if(salusa(p)&&channel.equals("guild")){sellAll(p,"light",expectedCount);return;}
  if(!Set.of("guild","smuggler","light").contains(channel)){p.sendMessage("/sellall [guild|smuggler|light]");return;}
  if(!eligible(p,channel)){p.sendMessage(channel.equals("light")?"Sell Light Spice on Salusa Secundus.":"Sell Guild or Smuggler spice on Arrakis.");return;}
  int count;try{count=bridge.spiceCount(p,channel);}catch(Exception e){p.sendMessage("Spice inventory unavailable.");return;}
  if(expectedCount!=null&&count!=expectedCount){p.sendMessage("Your spice inventory changed. Review the sale again.");review(p,channel);return;}
  sell(p,channel,count);
 }
 private void sell(Player p,String channel,int count){if(count<1){p.sendMessage("You have no matching spice for this buyer.");return;}p.closeInventory();var q=action("prepare");UUID request=UUID.randomUUID();q.addProperty("requestId",request.toString());q.addProperty("channel",channel);q.addProperty("amount",count);q.addProperty("confirmed",true);
  call(p,q,permit->{if(!eligible(p,channel)){p.sendMessage(channel.equals("light")?"Return to Salusa Secundus to sell Light Spice.":"Return to Arrakis to sell spice.");return;}try{bridge.sellSpice(p,permit);}catch(Exception e){p.sendMessage(e.getMessage()==null?"Spice sale not confirmed.":e.getMessage());return;}settle(p,request,channel);});
 }
 private void settle(Player p,UUID id,String channel){var q=action("settle");q.addProperty("requestId",id.toString());call(p,q,data->{p.sendMessage("Sold "+data.get("amount").getAsInt()+(channel.equals("light")?" Light Spice. P&O paid ":" Melange Spice. P&O paid ")+money(data.get("netMinor").getAsLong())+" to your bank account.");});}
 @EventHandler public void join(PlayerJoinEvent e){Bukkit.getScheduler().runTaskLater(plugin,()->recover(e.getPlayer(),true),120);}
 @EventHandler public void worldChanged(PlayerChangedWorldEvent e){if(salusa(e.getPlayer()))Bukkit.getScheduler().runTaskLater(plugin,()->recover(e.getPlayer(),true),20);}
 private void recover(Player p){ recover(p,false); }
 private void recover(Player p,boolean silent){if(!market(p)||silent && busy.contains(p.getUniqueId()))return;call(p,action("pending"),data->recoverNext(p,data.getAsJsonArray("pending").asList().stream().map(v->UUID.fromString(v.getAsString())).toList(),0,silent),silent);}
 private void recoverNext(Player p,List<UUID> ids,int index,boolean silent){if(index>=ids.size()||!market(p))return;var q=action("settle");q.addProperty("requestId",ids.get(index).toString());call(p,q,data->recoverNext(p,ids,index+1,silent),silent);}
 private static void put(Panel panel,int slot,Material material,String name,String lore,Runnable action,String art){var item=new ItemStack(material);var meta=item.getItemMeta();meta.displayName(Component.text(name,NamedTextColor.GOLD));meta.lore(Arrays.stream(lore.split("\n")).map(line->Component.text(line,NamedTextColor.GRAY)).toList());if(art!=null)meta.getPersistentDataContainer().set(new NamespacedKey("dunerealms","menu_art"),org.bukkit.persistence.PersistentDataType.STRING,art);item.setItemMeta(meta);panel.inventory.setItem(slot,item);if(action!=null)panel.actions.put(slot,action);}
 private void show(Player p,Panel panel){String title=salusa(p)?"Salusa · Light Spice buyer":"Arrakis · Spice buyer";if(BedrockForms.isBedrock(p)){var choices=panel.actions.entrySet().stream().map(entry->new BedrockForms.Choice(net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(panel.inventory.getItem(entry.getKey()).getItemMeta().displayName()),"",entry.getValue())).toList();BedrockForms.show(plugin,p,title,"P&O pays your personal bank account",choices);return;}if(!MCGUIMenus.show(p,title,salusa(p)?"Light Spice purchases":"Guild trade and quest-authorised smuggling",panel.inventory,panel.actions,panel.gate))p.openInventory(panel.inventory);}
 @EventHandler public void click(InventoryClickEvent e){if(!(e.getView().getTopInventory().getHolder() instanceof Panel panel))return;e.setCancelled(true);if(!panel.owner.equals(e.getWhoClicked().getUniqueId()))return;Runnable action=panel.actions.get(e.getRawSlot());if(action!=null&&panel.gate.claim(e.getWhoClicked().getUniqueId()))Bukkit.getScheduler().runTask(plugin,action);}
 @EventHandler public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Panel)e.setCancelled(true);}
}
