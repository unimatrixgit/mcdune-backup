package com.dunerealms.jarvis;

import com.google.gson.*;
import java.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/** Removable chest/bedrock displays. Never replaces a player's building blocks. */
final class WarObjectives implements Listener,AutoCloseable {
 private record Marker(UUID campaign,UUID province,List<UUID> entities,UUID hitbox){}
 private final JavaPlugin plugin;private final WarCampaignWorker worker;private final String server;
 private final Map<UUID,Marker> markers=new HashMap<>();private final Map<UUID,UUID> hitboxes=new HashMap<>();
 private final NamespacedKey markerKey;
 WarObjectives(JavaPlugin plugin,WarCampaignWorker worker,String server){this.plugin=plugin;this.worker=worker;this.server=server;markerKey=new NamespacedKey(plugin,"war_objective");Bukkit.getPluginManager().registerEvents(this,plugin);}
 void sync(Collection<JsonObject> campaigns){
  var desired=new HashMap<UUID,JsonObject>();var sources=new HashMap<UUID,UUID>();
  for(var campaign:campaigns){UUID id=UUID.fromString(campaign.get("id").getAsString());var visible=new HashSet<String>();for(var p:campaign.getAsJsonObject("report").getAsJsonArray("provinces"))visible.add(p.getAsJsonObject().get("id").getAsString());
   for(var value:campaign.getAsJsonArray("provinces")){var p=value.getAsJsonObject();if(!server.equals(p.get("server").getAsString())||!visible.contains(p.get("id").getAsString()))continue;UUID province=UUID.fromString(p.get("id").getAsString());if(desired.putIfAbsent(province,p)!=null)throw new IllegalStateException("A Home Block has two active wars");sources.put(province,id);}}
  for(var entry:List.copyOf(markers.entrySet())){var marker=entry.getValue();if(!desired.containsKey(entry.getKey())||!marker.campaign().equals(sources.get(entry.getKey()))||Bukkit.getEntity(marker.hitbox())==null)remove(entry.getKey());}
  for(var entry:desired.entrySet()){
   if(markers.containsKey(entry.getKey()))continue;var p=entry.getValue();var home=p.getAsJsonObject("homeBlock");var position=home.getAsJsonObject("position");World world=Bukkit.getWorld(UUID.fromString(home.get("worldUuid").getAsString()));int x=position.get("x").getAsInt(),z=position.get("z").getAsInt();if(world==null||!world.isChunkLoaded(Math.floorDiv(x,16),Math.floorDiv(z,16)))continue;
   Location loc=new Location(world,x+.5,position.get("y").getAsInt(),z+.5);var ids=new ArrayList<UUID>();
   try{
    BlockDisplay base=world.spawn(loc.clone().add(-.5,-1,-.5),BlockDisplay.class,e->e.setBlock(Material.BEDROCK.createBlockData()));own(base,ids);
    ItemDisplay chest=world.spawn(loc.clone().add(0,.4,0),ItemDisplay.class,e->{e.setItemStack(new ItemStack(Material.CHEST));e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);});own(chest,ids);
    TextDisplay label=world.spawn(loc.clone().add(0,1.25,0),TextDisplay.class,e->{e.text(Component.text("Home Block deed · "+p.get("name").getAsString(),NamedTextColor.GOLD));e.setBillboard(Display.Billboard.CENTER);e.setShadowed(true);e.setSeeThrough(false);});own(label,ids);
    Interaction hitbox=world.spawn(loc,Interaction.class,e->{e.setInteractionWidth(1);e.setInteractionHeight(1);e.setResponsive(true);});own(hitbox,ids);
    Marker marker=new Marker(sources.get(entry.getKey()),entry.getKey(),List.copyOf(ids),hitbox.getUniqueId());markers.put(entry.getKey(),marker);hitboxes.put(hitbox.getUniqueId(),entry.getKey());
   }catch(RuntimeException failure){for(UUID id:ids){Entity entity=Bukkit.getEntity(id);if(entity!=null)entity.remove();}throw failure;}
  }
 }
 private void own(Entity entity,List<UUID> ids){entity.setPersistent(false);entity.setInvulnerable(true);entity.setGravity(false);entity.setSilent(true);entity.getPersistentDataContainer().set(markerKey,org.bukkit.persistence.PersistentDataType.BYTE,(byte)1);ids.add(entity.getUniqueId());}
 private void remove(UUID province){Marker marker=markers.remove(province);if(marker==null)return;hitboxes.remove(marker.hitbox());for(UUID id:marker.entities()){Entity entity=Bukkit.getEntity(id);if(entity!=null&&entity.getPersistentDataContainer().has(markerKey,org.bukkit.persistence.PersistentDataType.BYTE))entity.remove();}}
 void captureTarget(Player player){
  Entity hit=player.getTargetEntity(6);
  if(!(hit instanceof Interaction)||!hit.getWorld().equals(player.getWorld())){
   player.sendMessage("Look directly at a current Home Block deed within six blocks.");return;
  }
  captureMarker(player,hit.getUniqueId());
 }
 private void captureMarker(Player player,UUID hitbox){
  UUID province=hitboxes.get(hitbox);
  Marker marker=province==null?null:markers.get(province);
  Entity entity=Bukkit.getEntity(hitbox);
  if(marker==null||!marker.hitbox().equals(hitbox)||entity==null||!entity.isValid()||
    !entity.getWorld().equals(player.getWorld())){
   player.sendMessage("This Home Block deed is no longer available.");return;
  }
  worker.capture(player,marker.campaign(),province);
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)public void interact(PlayerInteractEntityEvent event){
  UUID province=hitboxes.get(event.getRightClicked().getUniqueId());if(province==null)return;event.setCancelled(true);if(event.getHand()!=org.bukkit.inventory.EquipmentSlot.HAND)return;
  Marker marker=markers.get(province);if(marker==null)return;Player player=event.getPlayer();JsonObject target=worker.objective(player,marker.campaign(),province);if(target==null)return;
  var gui=Bukkit.getPluginManager().getPlugin("DunerealmsGUI");

  if(gui==null||!gui.isEnabled()){player.sendMessage("Open your Imperial Codex after the menu service returns.");return;}
  try{gui.getClass().getMethod("warObjective",Player.class,JsonObject.class,Runnable.class).invoke(gui,player,target,(Runnable)()->captureMarker(player,marker.hitbox()));}catch(ReflectiveOperationException failure){player.sendMessage("The Home Block deed menu is temporarily unavailable.");}
 }
 @EventHandler public void loaded(ChunkLoadEvent event){Bukkit.getScheduler().runTask(plugin,worker::refreshObjectives);}
 @Override public void close(){for(UUID id:List.copyOf(markers.keySet()))remove(id);HandlerList.unregisterAll(this);}
}
