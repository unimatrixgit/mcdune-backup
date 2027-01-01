package com.dunerealms.jarvis;
import com.google.gson.JsonObject;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** Physical NPC turn-in, with central prerequisites and Core's atomic inventory checkpoint. */
final class SpiceRefiner implements Listener {
 private final Plugin plugin;private final ExchangeInventory inventory;private final QuestObservations observations;private final String server;
 private static final NamespacedKey SMUGGLER=new NamespacedKey("dunecore","smuggler");
 SpiceRefiner(Plugin plugin,ExchangeInventory inventory,QuestObservations observations,String server){this.plugin=plugin;this.inventory=inventory;this.observations=observations;this.server=server;Bukkit.getPluginManager().registerEvents(this,plugin);}
 UUID nearby(Player player){
  if(!Bukkit.isPrimaryThread()||!server.equals("arrakis")||player.getWorld().getEnvironment()!=World.Environment.NORMAL||!player.getWorld().getName().equals("arrakis")||!player.isOnline()||player.isDead()||player.getGameMode()!=GameMode.SURVIVAL&&player.getGameMode()!=GameMode.ADVENTURE)throw new IllegalArgumentException("Visit an Arrakis Smuggler, then open this quest at the NPC.");
  return player.getNearbyEntities(5,3,5).stream().filter(e->e instanceof LivingEntity&&e.getPersistentDataContainer().has(SMUGGLER,PersistentDataType.BYTE)).min(Comparator.comparingDouble(e->e.getLocation().distanceSquared(player.getLocation()))).map(Entity::getUniqueId).orElseThrow(()->new IllegalArgumentException("Stand near an Arrakis Smuggler to refine spice."));
 }
 void introduce(Player player){if(server.equals("lobby")){if(!Bukkit.isPrimaryThread()||!player.isOnline()||player.isDead()||player.getGameMode()!=GameMode.SURVIVAL&&player.getGameMode()!=GameMode.ADVENTURE||!player.getWorld().getName().equals("guild_lobby")||player.getNearbyEntities(5,3,5).stream().noneMatch(e->e instanceof LivingEntity&&"esmar_tuek".equals(e.getPersistentDataContainer().get(new NamespacedKey("dunerealms","quest_character"),PersistentDataType.STRING))))throw new IllegalArgumentException("Stand near Esmar Tuek in the Guild lobby.");}else nearby(player);observations.smugglerIntroduction(player);}
 void execute(Player player,JsonObject permit)throws Exception{
  UUID npc=nearby(player),request=UUID.fromString(permit.get("requestId").getAsString());
  if(!permit.get("ok").getAsBoolean()||!permit.get("allowed").getAsBoolean()||!"prepare_refine".equals(permit.get("action").getAsString())||!player.getUniqueId().toString().equals(permit.get("playerUuid").getAsString())||!server.equals(permit.get("server").getAsString())||!npc.toString().equals(permit.get("npcUuid").getAsString())||permit.get("expiresAt").getAsLong()<System.currentTimeMillis())throw new IllegalArgumentException("Reopen the refiner quest to confirm this turn-in.");
  String quest=permit.get("definitionId").getAsString();if(!Set.of("POL-ELYTRA-REFINE","POL-ELYTRA-CONTAMINATE","POL-SPICE-UPGRADE-REFINE","POL-SPICE-UPGRADE-CONTAMINATE").contains(quest))throw new IllegalArgumentException("Unsupported spice turn-in");boolean contaminated=quest.endsWith("CONTAMINATE");
  var receipt=inventory.refine(player,request,contaminated,build(player,contaminated?"polluted_refined_spice":"refined_spice"));emit(player,receipt);
 }
 private ItemStack build(Player player,String id)throws Exception{
  var score=Bukkit.getPluginManager().getPlugin("SCore");var items=Bukkit.getPluginManager().getPlugin("ExecutableItems");if(score==null||items==null||!score.isEnabled()||!items.isEnabled())throw new IllegalStateException("ExecutableItems is unavailable");
  var loader=score.getClass().getClassLoader();var api=loader.loadClass("com.ssomar.score.api.executableitems.ExecutableItemsAPI");var manager=api.getMethod("getExecutableItemsManager").invoke(null);var managerAPI=loader.loadClass("com.ssomar.score.api.executableitems.config.ExecutableItemsManagerInterface");var definition=(Optional<?>)managerAPI.getMethod("getExecutableItem",String.class).invoke(manager,id);if(definition.isEmpty())throw new IllegalStateException("Spice item definition is unavailable");
  var itemAPI=loader.loadClass("com.ssomar.score.api.executableitems.config.ExecutableItemInterface");var item=(ItemStack)itemAPI.getMethod("buildItem",int.class,Optional.class,Optional.class).invoke(definition.get(),1,Optional.empty(),Optional.ofNullable(player));if(item.getType()!=Material.ORANGE_DYE)throw new IllegalStateException("Spice item definition changed");return item;
 }
 private void emit(Player p,ExchangeInventory.Refined receipt){observations.flightAt(p,receipt.contaminated()?"flight_contaminated":"flight_refined",2,receipt.id(),null,receipt.occurredAt());}
 @EventHandler public void join(PlayerJoinEvent e){if(!server.equals("arrakis"))return;Bukkit.getScheduler().runTaskLater(plugin,()->{var p=e.getPlayer();if(!p.isOnline()||!p.getWorld().getName().equals("arrakis"))return;try{for(var receipt:inventory.refinedReceipts(p))emit(p,receipt);}catch(Exception failure){plugin.getLogger().warning("Spice turn-in receipts remain available for retry.");}},100);}
}
