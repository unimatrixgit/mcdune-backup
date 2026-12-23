package com.dunerealms.jarvis;

import com.google.gson.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/** A fixed published-kit grant, centrally authorised and signed, never arbitrary commands. */
final class NativeKitGrant implements Listener {
 private final Plugin plugin;private final ExchangeInventory inventory;private final ItemDesignPreview builder;private final String server;private final SharedGameApi api;
 private final Set<UUID> checking=new HashSet<>();
 private final Set<UUID> pending=new HashSet<>();private final Map<UUID,Long> lastCheck=new HashMap<>();
 NativeKitGrant(Plugin plugin,ExchangeInventory inventory,ItemDesignPreview builder,String server,SharedGameApi api){this.plugin=plugin;this.inventory=inventory;this.builder=builder;this.server=server;this.api=api;Bukkit.getPluginManager().registerEvents(this,plugin);Bukkit.getScheduler().runTaskTimer(plugin,()->Bukkit.getOnlinePlayers().forEach(this::refresh),100,600);}
 void refresh(org.bukkit.entity.Player player){
  UUID playerId=player.getUniqueId();long now=System.currentTimeMillis();if(now-lastCheck.getOrDefault(playerId,0L)<5000||!checking.add(playerId))return;lastCheck.put(playerId,now);
  Bukkit.getScheduler().runTaskAsynchronously(plugin,()->{
   try{
    var request=new JsonObject();request.addProperty("uuid",playerId.toString());request.addProperty("serverKey",server);request.addProperty("itemGifts",true);var response=api.kitGrants(request);
    if(!response.get("ok").getAsBoolean()||response.get("schema").getAsInt()!=1||!playerId.toString().equals(response.get("playerUuid").getAsString())||response.getAsJsonArray("grants").size()>16)throw new IllegalArgumentException("Invalid kit gift response");
    if(!plugin.isEnabled())return;Bukkit.getScheduler().runTask(plugin,()->{
     checking.remove(playerId);if(Bukkit.getPlayer(playerId)==null||!Bukkit.getPlayer(playerId).isOnline())return;if(response.getAsJsonArray("grants").isEmpty())pending.remove(playerId);else pending.add(playerId);
     var folder=plugin.getDataFolder().toPath().resolve("grants");
     try{
      if(Files.isSymbolicLink(folder))throw new IllegalArgumentException("Invalid grant cache");Files.createDirectories(folder);
      var settings=YamlConfiguration.loadConfiguration(new java.io.File(plugin.getDataFolder().getParentFile(),"DuneEss/website-bridge.yml"));
      for(var envelope:response.getAsJsonArray("grants")){
       var outer=envelope.getAsJsonObject();var parsed=JsonParser.parseString(new String(Base64.getDecoder().decode(outer.get("payload").getAsString()),StandardCharsets.UTF_8)).getAsJsonObject();var id=UUID.fromString(parsed.get("requestId").getAsString());
       var verified=verified(outer,settings.getString("secret",""),server,id,System.currentTimeMillis());
       if(verified.getAsJsonArray("recipients").size()!=1||!playerId.toString().equals(verified.getAsJsonArray("recipients").get(0).getAsJsonObject().get("uuid").getAsString()))throw new IllegalArgumentException("Gift belongs to another player");
       Path target=folder.resolve(id+".json"),tmp=folder.resolve(id+".new");if(Files.isSymbolicLink(target)||Files.isSymbolicLink(tmp))throw new IllegalArgumentException("Invalid cache entry");Files.writeString(tmp,outer.toString());Files.move(tmp,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);execute(id);
      }
     }catch(Exception failure){plugin.getLogger().warning("Kit gifts remain queued: "+failure.getClass().getSimpleName());}
    });
   }catch(Exception failure){if(!plugin.isEnabled())return;Bukkit.getScheduler().runTask(plugin,()->{checking.remove(playerId);pending.add(playerId);});plugin.getLogger().warning("Kit gift register unavailable; gifts retained");}
  });
 }
 static JsonObject verified(JsonObject envelope,String secret,String server,UUID id,long now)throws Exception{
  if(envelope.size()!=3||envelope.get("schema").getAsInt()!=1||secret.length()<32)throw new IllegalArgumentException("Invalid signed delivery");
  String payload=envelope.get("payload").getAsString(),signature=envelope.get("signature").getAsString();
  if(payload.length()>350000||!signature.matches("[a-f0-9]{64}"))throw new IllegalArgumentException("Invalid delivery signature");
  var hmac=Mac.getInstance("HmacSHA256");hmac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
  if(!MessageDigest.isEqual(hmac.doFinal(payload.getBytes(StandardCharsets.UTF_8)),HexFormat.of().parseHex(signature)))throw new IllegalArgumentException("Delivery signature rejected");
  var data=JsonParser.parseString(new String(Base64.getDecoder().decode(payload),StandardCharsets.UTF_8)).getAsJsonObject();
  long issued=data.get("issuedAt").getAsLong(),expires=data.get("expiresAt").getAsLong();
  if(!Set.of("items.kitset-grant","items.kitset-purchase","items.design-gift").contains(data.get("action").getAsString())||!server.equals(data.get("serverKey").getAsString())||!id.toString().equals(data.get("requestId").getAsString())||issued>now||now>=expires||expires-issued>900000||expires<=issued||data.getAsJsonArray("recipients").size()<1||data.getAsJsonArray("recipients").size()>2||data.getAsJsonArray("items").size()<1||data.getAsJsonArray("items").size()>36)throw new IllegalArgumentException("Delivery scope expired or changed");
  var seen=new HashSet<UUID>();for(var recipient:data.getAsJsonArray("recipients")){var row=recipient.getAsJsonObject();if(!seen.add(UUID.fromString(row.get("uuid").getAsString())))throw new IllegalArgumentException("Duplicate recipient");UUID.fromString(row.get("receiptId").getAsString());}
  return data;
 }
 String execute(UUID request)throws Exception {
  if(!Bukkit.isPrimaryThread())throw new IllegalStateException("Deliver on the server thread");
  Path folder=plugin.getDataFolder().toPath().resolve("grants"),file=folder.resolve(request+".json");
  if(Files.isSymbolicLink(folder)||Files.isSymbolicLink(file)||Files.size(file)>400000)throw new IllegalArgumentException("Invalid delivery file");
  var config=YamlConfiguration.loadConfiguration(new java.io.File(plugin.getDataFolder().getParentFile(),"DuneEss/website-bridge.yml"));
  var data=verified(JsonParser.parseString(Files.readString(file)).getAsJsonObject(),config.getString("secret",""),server,request,System.currentTimeMillis());
  var results=new JsonArray();
  boolean designGift="items.design-gift".equals(data.get("action").getAsString());
  for(var recipient:data.getAsJsonArray("recipients")){
   var row=recipient.getAsJsonObject();var id=UUID.fromString(row.get("uuid").getAsString());var result=new JsonObject();result.addProperty("uuid",id.toString());
   var player=Bukkit.getPlayer(id);
   if(player==null||!player.isOnline()){result.addProperty("state","queued-offline");results.add(result);continue;}
   try{
    var items=new ArrayList<ItemStack>();for(var entry:data.getAsJsonArray("items")){
     var definition=entry.getAsJsonObject();int quantity=definition.get("quantity").getAsInt();if(quantity<1||quantity>64)throw new IllegalArgumentException("Invalid quantity");var item=designGift?builder.issueFromHQ(definition):builder.issue(definition,true);item.setAmount(quantity);items.add(item);
    }
    int n=inventory.grantKit(player,UUID.fromString(row.get("receiptId").getAsString()),ExchangeInventory.hash(data.get("grantFingerprint").getAsString()+"\n"+id),items,"items.kitset-purchase".equals(data.get("action").getAsString()));
    if(plugin instanceof JarvisTranslator translator)translator.recoverPaidFlight(player);
    result.addProperty("state",n==0?"already-delivered":"delivered");result.addProperty("items",n);
    if(n>0)player.sendMessage("J.A.R.V.I.S. delivered "+data.get("kitName").getAsString()+(designGift?" · gift from headquarters.":"items.kitset-purchase".equals(data.get("action").getAsString())?" · purchased stillsuit kit.":" · complimentary stillsuit kit."));
   }catch(Exception failure){result.addProperty("state","retained");result.addProperty("reason",failure.getMessage()==null?failure.getClass().getSimpleName():failure.getMessage());}
   results.add(result);
  }
  Files.writeString(folder.resolve(request+".result.json"),results.toString());return results.toString();
 }
 @EventHandler(priority=EventPriority.MONITOR) public void joined(PlayerJoinEvent event){
  Bukkit.getScheduler().runTaskLater(plugin,()->{if(event.getPlayer().isOnline()){refresh(event.getPlayer());if(plugin instanceof JarvisTranslator translator)translator.recoverPaidFlight(event.getPlayer());}},20);
 }
 @EventHandler(priority=EventPriority.MONITOR) public void closed(org.bukkit.event.inventory.InventoryCloseEvent event){if(event.getPlayer() instanceof org.bukkit.entity.Player player&&pending.contains(player.getUniqueId()))Bukkit.getScheduler().runTask(plugin,()->{if(player.isOnline())refresh(player);});}
 @EventHandler public void left(org.bukkit.event.player.PlayerQuitEvent event){var id=event.getPlayer().getUniqueId();pending.remove(id);lastCheck.remove(id);}
}
