package com.dunerealms.gui;
import org.bukkit.*;import org.bukkit.entity.*;import org.bukkit.event.*;import org.bukkit.event.player.PlayerInteractEntityEvent;import org.bukkit.event.world.WorldLoadEvent;import org.bukkit.inventory.EquipmentSlot;import org.bukkit.persistence.PersistentDataType;import org.bukkit.plugin.java.JavaPlugin;
import java.util.function.Consumer;import net.kyori.adventure.text.Component;import net.kyori.adventure.text.format.NamedTextColor;

/** One invulnerable service NPC per primary world, using the existing GUI screens. */
final class QuartermasterNpc implements Listener{
 private final JavaPlugin plugin;private final Consumer<Player> open;private final NamespacedKey key=new NamespacedKey("dunerealms","quartermaster");
 QuartermasterNpc(JavaPlugin plugin,Consumer<Player> open){this.plugin=plugin;this.open=open;Bukkit.getPluginManager().registerEvents(this,plugin);Bukkit.getScheduler().runTaskLater(plugin,()->Bukkit.getWorlds().forEach(this::ensure),60);}
 private void ensure(World world){
  if(world.getEnvironment()!=World.Environment.NORMAL&&!world.getName().equals("guild_lobby"))return;
  var spawn=world.getSpawnLocation();spawn.getChunk().load();if(world.getEntitiesByClass(LivingEntity.class).stream().anyMatch(e->e.getPersistentDataContainer().has(key,PersistentDataType.BYTE)))return;
  var at=spawn.clone().add(3,0,0);if(!at.getBlock().isPassable()||!at.clone().add(0,1,0).getBlock().isPassable()||!at.clone().add(0,-1,0).getBlock().getType().isSolid())at=spawn.clone();
  if(!com.dunerealms.npc.CitizensBridge.ready()||com.dunerealms.npc.CitizensBridge.exists(plugin,world,key,"1"))return;com.dunerealms.npc.CitizensBridge.spawnContact(plugin,at,"§6Gurney Halleck · Quartermaster",key,"1",true);
 }
 @EventHandler public void world(WorldLoadEvent e){Bukkit.getScheduler().runTaskLater(plugin,()->ensure(e.getWorld()),60);}
 @EventHandler public void interact(PlayerInteractEntityEvent e){if(!e.getRightClicked().getPersistentDataContainer().has(key,PersistentDataType.BYTE))return;e.setCancelled(true);if(e.getHand()==EquipmentSlot.HAND)open.accept(e.getPlayer());}
}
