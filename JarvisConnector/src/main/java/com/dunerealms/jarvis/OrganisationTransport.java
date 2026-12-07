package com.dunerealms.jarvis;
import com.google.gson.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.*;
import java.io.*;

/** Event-driven destination receipt consumer; never enables native instant-travel commands. */
final class OrganisationTransport implements Listener {
 private final JavaPlugin plugin;private final SharedGameApi api;private final String server;
 private final Set<UUID> busy=new HashSet<>(),delivered=new HashSet<>();
 OrganisationTransport(JavaPlugin plugin,SharedGameApi api,String server){this.plugin=plugin;this.api=api;this.server=server;Bukkit.getPluginManager().registerEvents(this,plugin);plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin,"BungeeCord");}
 @EventHandler public void join(PlayerJoinEvent e){Bukkit.getScheduler().runTaskLater(plugin,()->arrival(e.getPlayer(),0),40L);}
 private JsonObject request(Player p,String action){var q=new JsonObject();q.addProperty("action",action);q.addProperty("uuid",p.getUniqueId().toString());q.addProperty("server",server);return q;}
 static boolean safeLanding(Location landing){
  World world=landing.getWorld();
  int x=landing.getBlockX(),y=landing.getBlockY(),z=landing.getBlockZ();
  if(world==null||y<=world.getMinHeight()||y>=world.getMaxHeight()-1||!world.isChunkLoaded(Math.floorDiv(x,16),Math.floorDiv(z,16)))return false;
  var feet=world.getBlockAt(x,y,z);var head=world.getBlockAt(x,y+1,z);var floor=world.getBlockAt(x,y-1,z);
  return feet.isPassable()&&!feet.isLiquid()&&head.isPassable()&&!head.isLiquid()&&floor.getType().isSolid()
      &&!Set.of(Material.LAVA,Material.FIRE,Material.CACTUS,Material.MAGMA_BLOCK,Material.CAMPFIRE,Material.SOUL_CAMPFIRE).contains(floor.getType());
 }
 void dispatch(Player p,JsonObject ticket){
  if(!p.isOnline()||ticket.get("expiresAt").getAsLong()<=System.currentTimeMillis())return;
  String target=ticket.getAsJsonObject("destination").get("server").getAsString();
  if(target.equals(server)){arrival(p,0);return;}
  if(!Set.of("caladan","giedi-prime","kaitain","sigma-draconis-iv","arrakis").contains(target))throw new IllegalStateException("Unknown destination server");
  try{var bytes=new ByteArrayOutputStream();var out=new DataOutputStream(bytes);out.writeUTF("Connect");out.writeUTF(target.replace('-','_'));p.sendPluginMessage(plugin,"BungeeCord",bytes.toByteArray());p.sendMessage("Spacing Guild · organisation passage requested.");}catch(IOException failure){p.sendMessage("Transport could not be requested. No fare was charged.");}
 }
 private void arrival(Player p,int attempt){
  if(!p.isOnline()||!busy.add(p.getUniqueId()))return;var q=request(p,"arrive");UUID actor=p.getUniqueId();
  Bukkit.getScheduler().runTaskAsynchronously(plugin,()->{JsonObject response=null;try{response=api.organisation(q);}catch(Exception ignored){}var ticket=response;if(!plugin.isEnabled())return;
   Bukkit.getScheduler().runTask(plugin,()->{
    if(ticket==null){busy.remove(actor);if(attempt<2&&p.isOnline())Bukkit.getScheduler().runTaskLater(plugin,()->arrival(p,attempt+1),60L);return;}
    if(!ticket.has("destination")||!p.isOnline()){busy.remove(actor);return;}
    UUID receipt=UUID.fromString(ticket.get("requestId").getAsString());if(delivered.contains(receipt)){busy.remove(actor);return;}
    var home=ticket.getAsJsonObject("destination").getAsJsonObject("homeBlock");World world=Bukkit.getWorld(UUID.fromString(home.get("worldUuid").getAsString()));
    if(world==null){busy.remove(actor);p.sendMessage("The registered Home Block world is not loaded. Your location was preserved.");return;}
    var pos=home.getAsJsonObject("position");int x=pos.get("x").getAsInt(),y=pos.get("y").getAsInt(),z=pos.get("z").getAsInt();
    world.getChunkAtAsync(Math.floorDiv(x,16),Math.floorDiv(z,16)).whenComplete((chunk,error)->Bukkit.getScheduler().runTask(plugin,()->{
     if(error!=null||!p.isOnline()||ticket.get("expiresAt").getAsLong()<=System.currentTimeMillis()){busy.remove(actor);return;}
     int landingY=ticket.get("action").getAsString().equals("war-transport")?world.getHighestBlockYAt(x,z)+1:y;
     Location landing=new Location(world,x+0.5,landingY,z+0.5);
     if(!safeLanding(landing)){busy.remove(actor);p.sendMessage("The destination is unsafe. Your location was preserved.");return;}
     p.teleportAsync(landing).thenAccept(ok->Bukkit.getScheduler().runTask(plugin,()->{busy.remove(actor);if(!ok)return;delivered.add(receipt);p.sendMessage("J.A.R.V.I.S. · organisation arrival confirmed.");var ack=request(p,"delivered");ack.addProperty("requestId",receipt.toString());Bukkit.getScheduler().runTaskAsynchronously(plugin,()->{try{api.organisation(ack);}catch(Exception pending){plugin.getLogger().warning("Organisation arrival receipt awaits acknowledgement: "+receipt);}});}));
    }));
   });
  });
 }
}
