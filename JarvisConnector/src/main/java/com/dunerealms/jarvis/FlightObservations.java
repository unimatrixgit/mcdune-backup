package com.dunerealms.jarvis;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.inventory.FurnaceExtractEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** Reuses the durable quest receipt consumer; observes successful native item acquisition. */
final class FlightObservations implements Listener {
 private final Plugin plugin;private final QuestObservations receipts;private final String server;
 private final Set<String> crafts=new HashSet<>();
 private static final NamespacedKey PLACED=new NamespacedKey("dunerealms","player_elytra_frame"),END_PROOF=new NamespacedKey("dunerealms","end_ship_elytra");
 FlightObservations(Plugin plugin,QuestObservations receipts,String server){this.plugin=plugin;this.receipts=receipts;this.server=server;Bukkit.getPluginManager().registerEvents(this,plugin);}
 private boolean eligible(Player p){return p.isOnline()&&!p.isDead()&&(p.getGameMode()==GameMode.SURVIVAL||p.getGameMode()==GameMode.ADVENTURE);}
 static String metric(String server,World.Environment dimension,Material item,boolean furnace){
  if(server.equals("giedi-prime")&&dimension==World.Environment.NETHER)return switch(item){case ANCIENT_DEBRIS->furnace?null:"flight_debris";case NETHERITE_SCRAP->furnace?"flight_scrap":null;case GOLD_INGOT->"flight_gold";case NETHERITE_INGOT->furnace?null:"flight_netherite";default->null;};
  if(dimension!=World.Environment.NORMAL)return null;
  if(server.equals("kaitain")&&furnace&&item==Material.IRON_INGOT)return "flight_iron";
  if(!furnace&&server.equals("caladan")&&item==Material.PHANTOM_MEMBRANE)return "flight_membrane";
  if(!furnace&&server.equals("sigma-draconis-iv")&&item==Material.DIAMOND)return "flight_diamond";
  return null;
 }
 private static int count(Player p,Material type){int n=0;for(var i:p.getInventory().getStorageContents())if(i!=null&&i.getType()==type)n+=i.getAmount();var cursor=p.getItemOnCursor();if(cursor.getType()==type)n+=cursor.getAmount();return n;}
 private void credit(Player p,String metric,int quantity,UUID id,String source){if(quantity>0&&eligible(p))receipts.flight(p,metric,Math.min(64,quantity),id,source);}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void pickup(EntityPickupItemEvent e){
  if(!(e.getEntity() instanceof Player p)||!eligible(p))return;var stack=e.getItem().getItemStack();String kind=metric(server,p.getWorld().getEnvironment(),stack.getType(),false);
  // Netherite is credited only by crafting. Picking up the same ingot cannot repeat that step.
  if(stack.getType()==Material.NETHERITE_INGOT)kind=null;
  String proof=e.getItem().getPersistentDataContainer().get(END_PROOF,PersistentDataType.STRING);
  if(stack.getType()==Material.ELYTRA&&p.getWorld().getEnvironment()==World.Environment.THE_END&&proof!=null)kind="flight_elytra_acquired";
  if(kind==null)return;String objective=kind;Material type=stack.getType();int before=count(p,type),amount=stack.getAmount()-e.getRemaining();UUID world=p.getWorld().getUID();
  UUID id=UUID.nameUUIDFromBytes(("flight-pickup:"+e.getItem().getUniqueId()+":"+p.getUniqueId()+":"+objective).getBytes(java.nio.charset.StandardCharsets.UTF_8));
  Bukkit.getScheduler().runTask(plugin,()->{if(!e.isCancelled()&&p.getWorld().getUID().equals(world))credit(p,objective,Math.min(amount,count(p,type)-before),id,objective.equals("flight_elytra_acquired")?"end":null);});
 }
 @EventHandler(priority=EventPriority.MONITOR) public void furnace(FurnaceExtractEvent e){var p=e.getPlayer();if(!eligible(p))return;String kind=metric(server,p.getWorld().getEnvironment(),e.getItemType(),true);if(kind!=null)credit(p,kind,e.getItemAmount(),UUID.randomUUID(),null);}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void craft(CraftItemEvent e){
  if(!(e.getWhoClicked() instanceof Player p)||!eligible(p))return;Material type=e.getRecipe().getResult().getType();String kind=type==Material.ELYTRA&&e.getRecipe() instanceof Keyed k&&CraftedFlight.KEY.equals(k.getKey())?"flight_crafted":metric(server,p.getWorld().getEnvironment(),type,false);
  if(type!=Material.GOLD_INGOT&&type!=Material.NETHERITE_INGOT&&type!=Material.ELYTRA||kind==null)return;
  String token=p.getUniqueId()+":"+type;if(!crafts.add(token))return;int before=count(p,type);UUID world=p.getWorld().getUID(),id=UUID.randomUUID();String objective=kind;
  Bukkit.getScheduler().runTask(plugin,()->{crafts.remove(token);if(!e.isCancelled()&&p.getWorld().getUID().equals(world))credit(p,objective,count(p,type)-before,id,null);});
 }
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void place(EntityPlaceEvent e){if(e.getEntity() instanceof ItemFrame frame)frame.getPersistentDataContainer().set(PLACED,PersistentDataType.BYTE,(byte)1);}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void fill(PlayerInteractEntityEvent e){if(e.getRightClicked() instanceof ItemFrame f&&f.getItem().isEmpty()&&e.getPlayer().getInventory().getItem(e.getHand()).getType()==Material.ELYTRA)f.getPersistentDataContainer().set(PLACED,PersistentDataType.BYTE,(byte)1);}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void shipFrame(EntityDamageByEntityEvent e){
  if(!(e.getEntity() instanceof ItemFrame f)||f.getWorld().getEnvironment()!=World.Environment.THE_END||f.getItem().getType()!=Material.ELYTRA||f.getPersistentDataContainer().has(PLACED))return;
  if(!(e.getDamager() instanceof Player p)||!eligible(p))return;
  var location=f.getLocation();var existing=new HashSet<UUID>();for(var entity:location.getWorld().getNearbyEntities(location,2,2,2))existing.add(entity.getUniqueId());
  Bukkit.getScheduler().runTask(plugin,()->{if(f.isValid()&&f.getItem().getType()==Material.ELYTRA)return;for(var entity:location.getWorld().getNearbyEntities(location,2,2,2))if(entity instanceof Item item&&!existing.contains(item.getUniqueId())&&item.getItemStack().getType()==Material.ELYTRA)item.getPersistentDataContainer().set(END_PROOF,PersistentDataType.STRING,f.getUniqueId().toString());});
 }
}

