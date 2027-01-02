package com.dunerealms.jarvis;
import com.google.gson.JsonObject;
import java.io.*;
import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** Central fare reservations are settled by the destination receipt, never Vault. */
final class GuildTransport implements Listener {
 private final JavaPlugin plugin;private final SharedGameApi api;private final String server;
 private final Set<UUID> busy=new HashSet<>(),notified=new HashSet<>();
 GuildTransport(JavaPlugin plugin,SharedGameApi api,String server){this.plugin=plugin;this.api=api;this.server=server.replace('-','_');Bukkit.getPluginManager().registerEvents(this,plugin);plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin,"BungeeCord");
  Bukkit.getScheduler().runTaskTimer(plugin,()->{for(Player p:Bukkit.getOnlinePlayers())arrival(p);var q=new JsonObject();q.addProperty("action","expire");Bukkit.getScheduler().runTaskAsynchronously(plugin,()->{try{api.guild(q);}catch(Exception ignored){}});},60L,1200L);
 }
 @EventHandler public void join(PlayerJoinEvent e){Bukkit.getScheduler().runTaskLater(plugin,()->arrival(e.getPlayer()),40L);}
 void returnToGuild(Player p){returnToGuild(p,false);}
 void returnToGuild(Player p,boolean smuggler){
  if(!Bukkit.isPrimaryThread())throw new IllegalStateException("Request Guild return on the server thread");
  if(!p.isOnline()||!busy.add(p.getUniqueId()))return;UUID id=p.getUniqueId(),world=p.getWorld().getUID();var q=returnRequest(id,server,smuggler);
  Bukkit.getScheduler().runTaskAsynchronously(plugin,()->{JsonObject permit=null;try{permit=api.guild(q);}catch(Exception ignored){}var result=permit;if(!plugin.isEnabled())return;Bukkit.getScheduler().runTask(plugin,()->{busy.remove(id);if(!p.isOnline()||!p.getWorld().getUID().equals(world))return;
   if(result==null||!result.has("ok")||!result.get("ok").getAsBoolean()||!result.has("expiresAt")||result.get("expiresAt").getAsLong()<=System.currentTimeMillis()){p.sendMessage(result!=null&&result.has("message")?result.get("message").getAsString():"Guild return could not be confirmed. Please retry.");return;}
   String target=result.has("destination")&&!result.get("destination").isJsonNull()?result.get("destination").getAsString():"";
   if(!Set.of("lobby","caladan","giedi_prime","kaitain","sigma_draconis_iv","arrakis").contains(target)||target.equals(server)||!smuggler&&!target.equals("lobby")||!result.has("source")||!server.equals(result.get("source").getAsString())){p.sendMessage("The Guild return destination could not be confirmed.");return;}
   try{p.closeInventory();connect(p,target);}catch(IOException failed){p.sendMessage("Guild return could not be sent. No fare was taken.");}
  });});
 }
 static JsonObject returnRequest(UUID actor,String server,boolean smuggler){
  var q=new JsonObject();q.addProperty("action",smuggler?"smuggler_return":"travel_check");q.addProperty("uuid",actor.toString());q.addProperty("sourceWorld",server);if(!smuggler)q.addProperty("destination","lobby");return q;
 }
 void dispatch(Player p,JsonObject ticket)throws IOException{
  if(!Bukkit.isPrimaryThread())throw new IllegalStateException("Transfer must run on the server thread");
  String target=ticket.get("destination").getAsString();
  boolean smuggler=ticket.has("smuggler")&&ticket.get("smuggler").getAsBoolean();
  if(!smuggler&&!p.getWorld().getName().equals("guild_lobby"))throw new IOException("Board ordinary passage at the Guild.");
  requirePending(p,ticket,target);
  // Preserve Core's one-use arrival permit. The central House receipt supplies
  // the authority; a sanctioned Guild passenger must not become a smuggler.
  if(target.equals("arrakis")&&!(ticket.has("smuggler")&&ticket.get("smuggler").getAsBoolean()))try{var core=Bukkit.getPluginManager().getPlugin("DuneCore");if(core==null||!core.isEnabled())throw new IllegalStateException();var field=core.getClass().getDeclaredField("sharedDatabase");field.setAccessible(true);var db=field.get(core);if(db==null)throw new IllegalStateException();db.getClass().getMethod("issueArrakisPermit",UUID.class,long.class).invoke(db,p.getUniqueId(),ticket.get("expiresAt").getAsLong());}catch(ReflectiveOperationException|RuntimeException unavailable){throw new IOException("The Arrakis arrival permit could not be recorded",unavailable);}
  connect(p,target);p.sendMessage((smuggler?"Smuggler":"Spacing Guild")+" · transfer requested. The fare is collected only after arrival.");
 }
 void dispatchHome(Player p,JsonObject ticket)throws IOException{
  String target=ticket.get("destination").getAsString();
  requirePending(p,ticket,target);
  if(!ticket.has("home")||!ticket.has("smuggler")||!ticket.get("smuggler").getAsBoolean())throw new IOException("A current Home Block passage is required.");
  connect(p,target);
 }
 private void requirePending(Player p,JsonObject ticket,String target)throws IOException{
  if(!p.isOnline()||!ticket.get("state").getAsString().equals("pending")||ticket.get("expiresAt").getAsLong()<=System.currentTimeMillis()
     ||target.equals(server)||!Set.of("caladan","giedi_prime","kaitain","sigma_draconis_iv","arrakis").contains(target))
   throw new IOException("Passage is no longer ready for boarding");
 }
 static String proxyTarget(String destination){
  return switch(destination){
   case "lobby" -> "spacing-guild";
   case "sigma_draconis_iv","giedi_prime" -> destination.replace('_','-');
   default -> destination;
  };
 }
 private void connect(Player p,String target)throws IOException{
  var bytes=new ByteArrayOutputStream();var out=new DataOutputStream(bytes);out.writeUTF("Connect");out.writeUTF(proxyTarget(target));p.sendPluginMessage(plugin,"BungeeCord",bytes.toByteArray());
 }
 /** A paid arrival places a central bounty: tell the traveller and announce it to everyone on this world, once per arrival receipt. */
 private void announceBounty(Player traveller,JsonObject response){
  if(!response.has("bounty")||response.get("bounty").isJsonNull())return;
  var bounty=response.getAsJsonObject("bounty");long amount=bounty.get("amountMinor").getAsLong();if(amount<1)return;
  traveller.sendMessage(TravelBounty.warnTraveller(server,amount));
  Bukkit.broadcastMessage("§c§l"+TravelBounty.announce(traveller.getName(),server,amount));
 }

 /** A player killed by another player may carry a central travel bounty. JARVIS decides and pays; this only reports the kill once. */
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
 public void death(PlayerDeathEvent e){
  Player victim=e.getEntity(),killer=victim.getKiller();
  if(killer==null||killer.getUniqueId().equals(victim.getUniqueId())||!Set.of("caladan","giedi_prime","kaitain","sigma_draconis_iv","arrakis").contains(server))return;
  var q=new JsonObject();q.addProperty("action","bounty_claim");q.addProperty("uuid",killer.getUniqueId().toString());q.addProperty("victim",victim.getUniqueId().toString());q.addProperty("server",server);
  q.addProperty("requestId",TravelBounty.claimReference(victim.getUniqueId(),killer.getUniqueId(),System.currentTimeMillis()/1000).toString());
  String victimName=victim.getName(),killerName=killer.getName();
  Bukkit.getScheduler().runTaskAsynchronously(plugin,()->{JsonObject result=null;try{result=api.guild(q);}catch(Exception ignored){}var response=result;if(!plugin.isEnabled())return;
   Bukkit.getScheduler().runTask(plugin,()->{if(response==null||!response.has("claimed")||!response.get("claimed").getAsBoolean())return;
    Bukkit.broadcastMessage("§6"+TravelBounty.claimed(killerName,victimName,response.get("amountMinor").getAsLong()));});});
 }
 private void arrival(Player p){
  if(!Set.of("caladan","giedi_prime","kaitain","sigma_draconis_iv","arrakis").contains(server)||!p.isOnline()||!busy.add(p.getUniqueId()))return;
  UUID id=p.getUniqueId();var q=new JsonObject();q.addProperty("action","arrive");q.addProperty("uuid",id.toString());q.addProperty("server",server);
  Bukkit.getScheduler().runTaskAsynchronously(plugin,()->{JsonObject result=null;try{result=api.guild(q);}catch(Exception ignored){}var response=result;if(!plugin.isEnabled())return;Bukkit.getScheduler().runTask(plugin,()->{busy.remove(id);if(response==null||!p.isOnline()||!response.has("passage")||response.get("passage").isJsonNull())return;var receipt=response.getAsJsonObject("passage");UUID key=UUID.fromString(receipt.get("requestId").getAsString());if(notified.add(key)){p.sendMessage("J.A.R.V.I.S. · "+(receipt.has("smuggler")&&receipt.get("smuggler").getAsBoolean()?"Smuggler":"Guild")+" arrival confirmed."+(Long.parseLong(receipt.get("fareMinor").getAsString())>0?" Fare paid from your central bank account.":" Free passage."));announceBounty(p,response);}});});
 }
}
