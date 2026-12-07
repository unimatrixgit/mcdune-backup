package com.dunerealms.jarvis;

import com.google.gson.JsonObject;
import java.lang.reflect.InvocationTargetException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.*;
import java.util.*;
import java.util.function.Consumer;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;

/** Native item escrow only. Core owns the profile checkpoint and transaction.
 * The website owns bank payments; this class never accesses a wallet or bank. */
final class ExchangeInventory {
 private final Consumer<ItemStack> stamp;
 private final String server;
 private ItemDesignPreview itemDesigner;
 private java.io.File websiteBridge;
 private static final List<String> SERVERS=List.of("lobby","arrakis","caladan","giedi-prime","kaitain","sigma-draconis-iv");
 ExchangeInventory(Consumer<ItemStack> stamp,String server){this.stamp=stamp;this.server=server;if(!SERVERS.contains(server))throw new IllegalArgumentException("Unknown native server");}
 void configureHQ(ItemDesignPreview itemDesigner,java.io.File websiteBridge){this.itemDesigner=itemDesigner;this.websiteBridge=websiteBridge;}
 static String hash(String value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(java.security.NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}}
 static ItemStack decode(String material,String payload){
  ItemStack item;
  if(payload!=null&&!payload.isBlank()){
   if(payload.length()>65536)throw new IllegalArgumentException("This item is too large for the Exchange.");
   item=ItemStack.deserializeBytes(Base64.getDecoder().decode(payload));
  }else{Material type=Material.matchMaterial(material);if(type==null||type.isAir()||!type.isItem())throw new IllegalArgumentException("This Minecraft version does not support that item.");item=new ItemStack(type);}
  if(item.isEmpty()||!item.getType().name().equals(material))throw new IllegalArgumentException("The stored item does not match its listing.");
  item.setAmount(1);return item;
 }
 private ItemStack decodeListing(String material,String payload){
  if(payload==null||!payload.startsWith("HQ1."))return decode(material,payload);
  if(payload.length()>65536)throw new IllegalArgumentException("This item is too large for the Exchange.");
  String secret=org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(websiteBridge).getString("secret","");
  ItemStack item=itemDesigner.issueFromHQ(HQExchangeItem.verified(payload,secret));
  if(item.isEmpty()||!item.getType().name().equals(material))throw new IllegalArgumentException("The stored item does not match its listing.");
  return item;
 }
 ItemStack icon(JsonObject row){ItemStack item=decodeListing(row.get("material").getAsString(),row.has("payload")&&!row.get("payload").isJsonNull()?row.get("payload").getAsString():null);stamp.accept(item);return item;}
 private interface Work<T>{T run(Connection connection)throws Exception;}
 private <T>T atomic(Player player,Work<T> operation)throws Exception{
  if(!Bukkit.isPrimaryThread())throw new IllegalStateException("Inventory work requires the server thread");
  var core=Bukkit.getPluginManager().getPlugin("DuneCore");if(core==null||!core.isEnabled())throw new IllegalStateException("The shared inventory service is unavailable.");
  Object[] result=new Object[1];Consumer<Connection> work=c->{try{String product=c.getMetaData().getDatabaseProductName();if(!product.equalsIgnoreCase("MySQL")&&!product.equalsIgnoreCase("MariaDB"))throw new SQLException("The central Exchange requires the shared MySQL profile.");result[0]=operation.run(c);}catch(Exception e){throw new java.util.concurrent.CompletionException(e);}};
  try{core.getClass().getMethod("transactNetworkInventory",Player.class,Consumer.class).invoke(core,player,work);}
  catch(InvocationTargetException e){Throwable cause=e.getCause();if(cause instanceof java.util.concurrent.CompletionException&&cause.getCause()!=null)cause=cause.getCause();if(cause instanceof Exception failure)throw failure;throw new IllegalStateException("Inventory transaction unavailable",cause);}
  @SuppressWarnings("unchecked")T value=(T)result[0];return value;
 }
 private static PreparedStatement prepare(Connection c,String sql)throws SQLException{var q=c.prepareStatement(sql);q.setQueryTimeout(5);return q;}
 static boolean rawSpice(ItemStack item){
  if(item==null||item.isEmpty()||item.getType()!=Material.ORANGE_DYE||!item.hasItemMeta())return false;
  var data=item.getItemMeta().getPersistentDataContainer();String engine=data.get(new NamespacedKey("executableitems","ei-id"),PersistentDataType.STRING);
  return !data.has(new NamespacedKey("dunerealms","preview_only"))&&(engine==null||engine.equals("spice"))&&"spice".equals(data.get(new NamespacedKey("dunerealms","item"),PersistentDataType.STRING));
 }
 private static boolean lightSpice(ItemStack item) {
  if(item==null||item.isEmpty()||item.getType()!=Material.YELLOW_DYE||!item.hasItemMeta())return false;
  var tags=item.getItemMeta().getPersistentDataContainer();
  return !tags.has(new NamespacedKey("dunerealms","preview_only"))&&!tags.has(new NamespacedKey("executableitems","ei-id"))
    &&"light_spice".equals(tags.get(new NamespacedKey("dunerealms","item"),PersistentDataType.STRING))
    &&"salusa_secundus".equals(tags.get(new NamespacedKey("dunerealms","origin_world"),PersistentDataType.STRING))
    &&Byte.valueOf((byte)1).equals(tags.get(new NamespacedKey("dunerealms","salusa_light_spice"),PersistentDataType.BYTE));
 }
 private static boolean lightWorld(Player player) {
  return player.getWorld().getEnvironment()==World.Environment.NORMAL&&player.getWorld().getName().equals("salusa_secundus");
 }
 static boolean saleSpice(ItemStack item,String channel){
  if(channel.equals("light"))return lightSpice(item);
  if(channel.equals("guild"))return rawSpice(item);
  if(!channel.equals("smuggler")||item==null||item.getType()!=Material.ORANGE_DYE||!item.hasItemMeta())return false;
  var d=item.getItemMeta().getPersistentDataContainer();return !d.has(new NamespacedKey("dunerealms","preview_only"))&&"smuggled_spice".equals(d.get(new NamespacedKey("executableitems","ei-id"),PersistentDataType.STRING));
 }
 static int spiceUnits(ItemStack item,String channel){return saleSpice(item,channel)?1:!channel.equals("light")&&SpiceBlocks.block(item,channel)?9:0;}
 int spiceCount(Player p){return spiceCount(p,"guild");}
 int spiceCount(Player p,String channel){if(!Set.of("guild","smuggler","light").contains(channel))throw new IllegalArgumentException("Unknown spice buyer");if(channel.equals("light")&&(!server.equals("kaitain")||!lightWorld(p)))throw new IllegalArgumentException("Sell Light Spice on Salusa Secundus.");return Arrays.stream(p.getInventory().getStorageContents()).mapToInt(i->i==null?0:i.getAmount()*spiceUnits(i,channel)).sum()+(p.getInventory().getItemInOffHand().getAmount()*spiceUnits(p.getInventory().getItemInOffHand(),channel));}
 void sellSpice(Player p,JsonObject permission)throws Exception{
  String channel=permission.get("channel").getAsString();
  boolean light=channel.equals("light");
  if(light?(!server.equals("kaitain")||!lightWorld(p))
      :(!server.equals("arrakis")||p.getWorld().getEnvironment()!=World.Environment.NORMAL||!p.getWorld().getName().equals("arrakis")))
   throw new IllegalArgumentException(light?"Sell Light Spice on Salusa Secundus.":"Sell spice on Arrakis.");
  UUID request=UUID.fromString(permission.get("requestId").getAsString());permit(p,permission,"prepare_spice",request);
  String fingerprint=permission.get("fingerprint").getAsString();int amount=permission.get("amount").getAsInt();
  if(!Set.of("guild","smuggler","light").contains(channel)||amount<1||amount>(light?2368:21312)
      ||!fingerprint.equals(hash("spice-sale-v1\n"+p.getUniqueId()+"\n"+channel+"\n"+amount)))throw new IllegalArgumentException("Invalid spice sale authorisation.");
  atomic(p,c->{if(previous(c,request,p.getUniqueId(),"spice-"+channel,fingerprint)!=null)return null;
   var storage=p.getInventory().getStorageContents();int needed=amount;
   for(int i=0;i<storage.length&&needed>0;i++){var item=storage[i];int unit=spiceUnits(item,channel);if(unit==0)continue;var next=item.clone();int take=Math.min(needed/unit,next.getAmount());next.setAmount(next.getAmount()-take);storage[i]=next.isEmpty()?null:next;needed-=take*unit;}
   var offhand=p.getInventory().getItemInOffHand().clone();int unit=spiceUnits(offhand,channel);if(needed>0&&unit>0){int take=Math.min(needed/unit,offhand.getAmount());offhand.setAmount(offhand.getAmount()-take);needed-=take*unit;}
   if(needed!=0)throw new IllegalArgumentException("Your spice inventory changed. Nothing was sold.");
   p.getInventory().setStorageContents(storage);p.getInventory().setItemInOffHand(offhand);record(c,request,p.getUniqueId(),"spice-"+channel,fingerprint,amount);return null;
  });
 }
 void checkpointDunemarkCash(Player player,JsonObject permission)throws Exception{
  String action=permission.get("action").getAsString();
  String kind=switch(action){
   case "prepare_rihla_deposit" -> "rihla-deposit";
   case "prepare_rihla_withdraw" -> "rihla-withdraw";
   default -> throw new IllegalArgumentException("Unknown Rihla cash action.");
  };
  UUID request=UUID.fromString(permission.get("requestId").getAsString());
  permit(player,permission,action,request);
  if(!server.equals(permission.get("server").getAsString()))throw new IllegalArgumentException("Rihla cash must be handled on the issuing server.");
  var plan=DunemarkCashCheckpoint.plan(player.getUniqueId(),request,kind,permission);
  boolean abort=permission.has("abort")&&permission.get("abort").getAsBoolean();
  String receiptKind=abort?kind+"-void":kind;
  atomic(player,c->{
   if(previous(c,request,player.getUniqueId(),receiptKind,plan.fingerprint())!=null)return null;
   if(abort){
    record(c,request,player.getUniqueId(),receiptKind,plan.fingerprint(),0);
    return null;
   }
   ItemStack[] storage=player.getInventory().getStorageContents();
   if(kind.equals("rihla-deposit")){
    for(var piece:plan.pieces()){
     int slot=-1;
     for(int i=0;i<storage.length;i++){
      var candidate=DunemarkCashCheckpoint.evidence(storage[i]);
      if(candidate==null||!candidate.serial().equals(piece.serial()))continue;
      if(slot!=-1||!candidate.equals(piece))throw new IllegalArgumentException("Duplicate or mismatched Dunemark serial.");
      slot=i;
     }
     var offhand=DunemarkCashCheckpoint.evidence(player.getInventory().getItemInOffHand());
     if(slot==-1||offhand!=null&&offhand.serial().equals(piece.serial()))
      throw new IllegalArgumentException("The exact Dunemark piece is missing or duplicated.");
     storage[slot]=null;
    }
   }else{
    var empty=new ArrayList<Integer>();
    var newSerials=new HashSet<UUID>();
    for(var piece:plan.pieces())newSerials.add(piece.serial());
    for(int i=0;i<storage.length;i++){
     if(storage[i]==null||storage[i].isEmpty()){empty.add(i);continue;}
     var present=DunemarkCashCheckpoint.evidence(storage[i]);
     if(present!=null&&newSerials.contains(present.serial()))throw new IllegalArgumentException("Dunemark serial is already in inventory.");
    }
    var offhand=DunemarkCashCheckpoint.evidence(player.getInventory().getItemInOffHand());
    if(offhand!=null&&newSerials.contains(offhand.serial()))throw new IllegalArgumentException("Dunemark serial is already in inventory.");
    if(empty.size()<plan.pieces().size())throw new IllegalArgumentException("Make room for all your Dunemark pieces.");
    for(int i=0;i<plan.pieces().size();i++)storage[empty.get(i)]=DunemarkCashCheckpoint.issue(plan.pieces().get(i));
   }
   record(c,request,player.getUniqueId(),kind,plan.fingerprint(),plan.minor());
   player.getInventory().setStorageContents(storage);
   return null;
  });
 }

 List<UUID> spiceReceipts(Player p)throws Exception{return atomic(p,c->{var rows=new ArrayList<UUID>();try(var q=prepare(c,"SELECT id FROM dune_exchange_inventory_ops WHERE actor_uuid=? AND kind IN ('spice-guild','spice-smuggler','spice-light') ORDER BY created_at DESC LIMIT 64")){q.setString(1,p.getUniqueId().toString());try(var r=q.executeQuery()){while(r.next())rows.add(UUID.fromString(r.getString(1)));}}return rows;});}
 private static void permit(Player player,JsonObject permit,String action,UUID request){
  if(permit==null||!permit.has("ok")||!permit.get("ok").getAsBoolean()||!permit.has("allowed")||!permit.get("allowed").getAsBoolean()||!action.equals(permit.get("action").getAsString())||!player.getUniqueId().toString().equals(permit.get("playerUuid").getAsString())||!request.toString().equals(permit.get("requestId").getAsString())||permit.get("expiresAt").getAsLong()<System.currentTimeMillis())throw new IllegalArgumentException("The Exchange authorisation expired. Reopen the menu.");
 }
 static void tradeable(ItemStack item){
  if(item==null||item.isEmpty())throw new IllegalArgumentException("Hold the item you want to sell.");
  var data=item.getItemMeta().getPersistentDataContainer();
  if(data.has(CARGO_ID,PersistentDataType.STRING))throw new IllegalArgumentException("A sealed mission parcel belongs to its assigned cargo contract.");
  for(NamespacedKey key:data.getKeys())if(key.getKey().toLowerCase(Locale.ROOT).contains("admin")||key.getKey().equals("preview_only"))throw new IllegalArgumentException("Administrative and preview items cannot be sold.");
  if("dr_imperial_codex".equals(data.get(new NamespacedKey("executableitems","ei-id"),PersistentDataType.STRING)))throw new IllegalArgumentException("Your Imperial Codex is a personal menu item.");
 }
 private static String foodCategory(ItemStack item){
  var tags=item.getItemMeta().getPersistentDataContainer();
  String id=tags.get(RegionalFoodItem.FOOD_ID,PersistentDataType.STRING);
  if(id==null||!id.equals(tags.get(RegionalFoodItem.ENGINE_ID,PersistentDataType.STRING)))return "misc";
  return switch(id){
   case "coffee_beans","roasted_coffee_beans","ground_coffee","espresso_grounds","brewed_coffee",
        "orchard_espresso","orchard_latte","pumpkin_spice_latte","caladan_mocha","caladan_cold_brew",
        "corrino_cappuccino","corrino_macchiato","melange_espresso","light_spice_espresso" -> "coffee";
   case "rock_lobster","coastal_shrimp","reef_oysters","caladan_buttered_lobster","caladan_shrimp_bisque",
        "caladan_baked_oysters","corrino_lobster_tagliatelle","corrino_shrimp_pasta","corrino_salt_oysters",
        "sandtrout_meat","roasted_sandtrout","sietch_sandtrout_stew" -> "seafood";
   default -> "misc";
  };
 }
 long publish(Player p,JsonObject permission,UUID request,ItemStack expected,int slot,int amount,long price,String origin)throws Exception{
  permit(p,permission,"prepare_sale",request);tradeable(expected);
  if(amount<1||amount>64||price<1||price>100000000L||permission.get("amount").getAsInt()!=amount||permission.get("priceMinor").getAsLong()!=price||slot<0||slot>8||!origin.matches("[a-z0-9_-]{1,48}"))throw new IllegalArgumentException("Review the item, amount and price.");
  ItemStack unit=expected.clone();unit.setAmount(1);String payload=Base64.getEncoder().encodeToString(unit.serializeAsBytes());if(payload.length()>65536)throw new IllegalArgumentException("This item's stored data exceeds the Exchange limit.");
  String fingerprint=hash(p.getUniqueId()+"\n"+payload+"\n"+amount+"\n"+price+"\n"+origin);
  return atomic(p,c->{
   Long prior=previous(c,request,p.getUniqueId(),"sell",fingerprint);if(prior!=null)return prior;
   ItemStack held=p.getInventory().getItem(slot);if(p.getInventory().getHeldItemSlot()!=slot||held==null||!held.isSimilar(unit)||held.getAmount()<amount)throw new IllegalArgumentException("Your held item changed. Nothing was listed.");
   tradeable(held);
   String title=unit.hasItemMeta()&&unit.getItemMeta().hasDisplayName()?net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(unit.getItemMeta().displayName()):unit.getType().name();if(title.length()>120)title=title.substring(0,120);
   long id;try(var q=c.prepareStatement("INSERT INTO dune_exchange_listings(seller,seller_name,origin,category,material,quantity,price,payload,display_name) VALUES(?,?,?,?,?,?,?,?,?)",Statement.RETURN_GENERATED_KEYS)){
    q.setQueryTimeout(5);q.setString(1,p.getUniqueId().toString());q.setString(2,p.getName());q.setString(3,origin);q.setString(4,foodCategory(unit));q.setString(5,unit.getType().name());q.setInt(6,amount);q.setBigDecimal(7,java.math.BigDecimal.valueOf(price,2));q.setString(8,payload);q.setString(9,title);q.executeUpdate();try(var keys=q.getGeneratedKeys()){if(!keys.next())throw new SQLException("Listing receipt unavailable");id=keys.getLong(1);}
   }
   record(c,request,p.getUniqueId(),"sell",fingerprint,id);
   ItemStack remainder=held.clone();remainder.setAmount(held.getAmount()-amount);p.getInventory().setItem(slot,remainder.isEmpty()?null:remainder);return id;
  });
 }
 int cancel(Player p,JsonObject permission,UUID request,long listing)throws Exception{
  permit(p,permission,"prepare_cancel",request);String fingerprint=hash(p.getUniqueId()+"\n"+listing);
  return atomic(p,c->{
   if(previous(c,request,p.getUniqueId(),"cancel",fingerprint)!=null)return 0;
   try(var q=prepare(c,"SELECT seller,material,payload,quantity FROM dune_exchange_listings WHERE id=? FOR UPDATE")){
    q.setLong(1,listing);try(var r=q.executeQuery()){
     if(!r.next()||!p.getUniqueId().toString().equals(r.getString("seller")))throw new IllegalArgumentException("This listing is unavailable or belongs to another player.");
     int quantity=r.getInt("quantity");ItemStack unit=decode(r.getString("material"),r.getString("payload"));stamp.accept(unit);if(!fits(p,unit,quantity))throw new IllegalArgumentException("Make room for all unsold items before withdrawing this listing.");
     try(var remove=prepare(c,"DELETE FROM dune_exchange_listings WHERE id=? AND seller=?")){remove.setLong(1,listing);remove.setString(2,p.getUniqueId().toString());if(remove.executeUpdate()!=1)throw new SQLException("Listing changed");}
     record(c,request,p.getUniqueId(),"cancel",fingerprint,listing);give(p,unit,quantity);return quantity;
    }
   }
  });
 }
 int deliver(Player p)throws Exception{
  return atomic(p,c->{int delivered=0;
   try(var q=prepare(c,"SELECT id,material,payload,payload_hash,quantity FROM dune_exchange_deliveries WHERE buyer_uuid=? AND state='queued' ORDER BY created_at,id LIMIT 16 FOR UPDATE")){
    q.setString(1,p.getUniqueId().toString());try(var r=q.executeQuery()){while(r.next()){
     String material=r.getString("material"),payload=r.getString("payload");if(!hash(material+"\n"+(payload==null?"":payload)).equals(r.getString("payload_hash")))throw new IllegalArgumentException("A stored Exchange item needs staff review.");
     ItemStack unit=decodeListing(material,payload);stamp.accept(unit);int quantity=r.getInt("quantity");if(quantity<1||quantity>64)throw new SQLException("Invalid delivery quantity");if(!fits(p,unit,quantity))continue;
     try(var done=prepare(c,"UPDATE dune_exchange_deliveries SET state='delivered',delivered_at=? WHERE id=? AND buyer_uuid=? AND state='queued'")){done.setLong(1,System.currentTimeMillis());done.setString(2,r.getString("id"));done.setString(3,p.getUniqueId().toString());if(done.executeUpdate()!=1)throw new SQLException("Delivery changed");}
     give(p,unit,quantity);if(unit.getType()==Material.ELYTRA)paidFlight(c,p,UUID.fromString(r.getString("id")));delivered+=quantity;
    }}
   }return delivered;
  });
 }
 int grantKit(Player p,UUID receipt,String fingerprint,List<ItemStack> items,boolean purchased)throws Exception{
  if(items.isEmpty()||items.size()>36||!fingerprint.matches("[a-f0-9]{64}"))throw new IllegalArgumentException("Invalid kit delivery");
  return atomic(p,c->{
   if(previous(c,receipt,p.getUniqueId(),"kit-grant",fingerprint)!=null)return 0;
   int count=0;
   for(var item:items){
    if(item.isEmpty()||item.getAmount()<1||item.getAmount()>64||item.getItemMeta().getPersistentDataContainer().has(new NamespacedKey("dunerealms","preview_only")))throw new IllegalArgumentException("Invalid issued kit entry");
    stamp.accept(item);
    give(p,item,item.getAmount());
    count+=item.getAmount();
   }
   record(c,receipt,p.getUniqueId(),"kit-grant",fingerprint,0);if(purchased&&items.stream().anyMatch(i->i.getType()==Material.ELYTRA))paidFlight(c,p,receipt);return count;
  });
 }
 private static Long previous(Connection c,UUID id,UUID actor,String kind,String fingerprint)throws SQLException{
  try(var q=prepare(c,"SELECT actor_uuid,kind,fingerprint,listing_id FROM dune_exchange_inventory_ops WHERE id=? FOR UPDATE")){q.setString(1,id.toString());try(var r=q.executeQuery()){if(!r.next())return null;if(!actor.toString().equals(r.getString("actor_uuid"))||!kind.equals(r.getString("kind"))||!fingerprint.equals(r.getString("fingerprint")))throw new IllegalArgumentException("This Exchange operation reference was already used.");return r.getLong("listing_id");}}
 }
 boolean restoreWingedStillsuit(Player player,UUID receipt,String digest)throws Exception{
  var mergeKey=new NamespacedKey("dunerealms","elytra_merge");
  var repairKey=new NamespacedKey("dunerealms","winged_stillsuit");
  return atomic(player,connection->{
   ItemStack chest=player.getInventory().getChestplate();
   if(chest==null||chest.getAmount()!=1||!chest.hasItemMeta())return false;
   var meta=chest.getItemMeta();
   var data=meta.getPersistentDataContainer();
   String merge=data.get(mergeKey,PersistentDataType.STRING);
   if(!meta.isGlider()||data.has(new NamespacedKey("dunerealms","preview_only"))||merge==null)return false;
   var parts=merge.split(":",-1);
   if(parts.length!=3||!parts[0].equals(player.getUniqueId().toString())||!parts[1].equals(receipt.toString()))return false;
   int world=SERVERS.indexOf(parts[2]);
   if(world<=0)return false;
   String fingerprint=hash(player.getUniqueId()+"\nelytra-merge-v1\n"+parts[2]);
   if(!Objects.equals(previous(connection,receipt,player.getUniqueId(),"flight-merged",fingerprint),(long)world))return false;
   if(merge.equals(data.get(repairKey,PersistentDataType.STRING)))return true;
   String actual=hash(Base64.getEncoder().encodeToString(chest.serializeAsBytes()));
   if(!actual.equals(digest))return false;
   var repaired=chest.clone();
   if(!repaired.editMeta(repair->repair.getPersistentDataContainer().set(repairKey,PersistentDataType.STRING,merge)))return false;
   player.getInventory().setChestplate(repaired);
   return true;
  });
 }
 record MergedFlight(UUID id,String server,long occurredAt){}
 MergedFlight recordElytraMerge(Player player,UUID request,String origin)throws Exception{
  int originIndex=SERVERS.indexOf(origin);
  if(originIndex<=0)throw new IllegalArgumentException("Invalid merge receipt world");
  String fingerprint=hash(player.getUniqueId()+"\nelytra-merge-v1\n"+origin);
  return atomic(player,connection->{
   if(previous(connection,request,player.getUniqueId(),"flight-merged",fingerprint)!=null)return null;
   record(connection,request,player.getUniqueId(),"flight-merged",fingerprint,originIndex);
   try(var query=prepare(connection,"SELECT created_at FROM dune_exchange_inventory_ops WHERE id=?")){
    query.setString(1,request.toString());
    try(var row=query.executeQuery()){
     if(!row.next())throw new SQLException("Merge receipt unavailable");
     return new MergedFlight(request,origin,row.getLong(1));
    }
   }
  });
 }
 List<MergedFlight> mergedFlightReceipts(Player player)throws Exception{
  return atomic(player,connection->{
   var receipts=new ArrayList<MergedFlight>();
   try(var query=prepare(connection,"SELECT id,listing_id,created_at FROM dune_exchange_inventory_ops WHERE actor_uuid=? AND kind='flight-merged' ORDER BY created_at DESC LIMIT 100")){
    query.setString(1,player.getUniqueId().toString());
    try(var row=query.executeQuery()){
     while(row.next()){
      int origin=row.getInt(2);
      if(origin<=0||origin>=SERVERS.size())throw new SQLException("Invalid merge receipt world");
      receipts.add(new MergedFlight(UUID.fromString(row.getString(1)),SERVERS.get(origin),row.getLong(3)));
     }
    }
   }
   return receipts;
  });
 }
 record Refined(UUID id,boolean contaminated,long occurredAt){}
 record PaidFlight(UUID id,String server,long occurredAt){}
 private void paidFlight(Connection c,Player p,UUID delivery)throws SQLException{UUID id=UUID.nameUUIDFromBytes(("flight-paid:"+delivery).getBytes(StandardCharsets.UTF_8));String fingerprint=hash(p.getUniqueId()+"\n"+delivery);if(previous(c,id,p.getUniqueId(),"flight-paid",fingerprint)==null)record(c,id,p.getUniqueId(),"flight-paid",fingerprint,SERVERS.indexOf(server));}
 List<PaidFlight> paidFlightReceipts(Player p)throws Exception{return atomic(p,c->{var rows=new ArrayList<PaidFlight>();try(var q=prepare(c,"SELECT id,listing_id,created_at FROM dune_exchange_inventory_ops WHERE actor_uuid=? AND kind='flight-paid' ORDER BY created_at DESC LIMIT 100")){q.setString(1,p.getUniqueId().toString());try(var r=q.executeQuery()){while(r.next()){int origin=r.getInt(2);if(origin<0||origin>=SERVERS.size())throw new SQLException("Invalid flight receipt origin");rows.add(new PaidFlight(UUID.fromString(r.getString(1)),SERVERS.get(origin),r.getLong(3)));}}}return rows;});}
 Refined refine(Player p,UUID request,boolean contaminated,ItemStack output)throws Exception{
  String fingerprint=hash(p.getUniqueId()+"\nrefine-v1\n"+contaminated);
  return atomic(p,c->{
   Long prior=previous(c,request,p.getUniqueId(),"refine",fingerprint);
   if(prior!=null){try(var q=prepare(c,"SELECT created_at FROM dune_exchange_inventory_ops WHERE id=?")){q.setString(1,request.toString());try(var r=q.executeQuery()){if(!r.next())throw new SQLException("Refinement receipt unavailable");return new Refined(request,contaminated,r.getLong(1));}}}
   var storage=p.getInventory().getStorageContents();int spice=0,scrap=0;
   for(var item:storage){if(refineInput(item,contaminated))spice+=item.getAmount();if(item!=null&&item.getType()==Material.NETHERITE_SCRAP)scrap+=item.getAmount();}
   if(spice<2||contaminated&&scrap<2)throw new IllegalArgumentException(contaminated?"Bring 2 refined spice and 2 netherite scraps.":"Bring 2 mined Melange spice.");
   int remaining=2,metal=contaminated?2:0;for(int i=0;i<storage.length;i++){var item=storage[i];if(item==null)continue;int remove=0;if(remaining>0&&refineInput(item,contaminated)){remove=Math.min(remaining,item.getAmount());remaining-=remove;}else if(metal>0&&item.getType()==Material.NETHERITE_SCRAP){remove=Math.min(metal,item.getAmount());metal-=remove;}if(remove>0){item=item.clone();item.setAmount(item.getAmount()-remove);storage[i]=item.isEmpty()?null:item;}}
   p.getInventory().setStorageContents(storage);stamp.accept(output);if(!fits(p,output,2))throw new IllegalArgumentException("Make room for 2 spice before refining.");give(p,output,2);record(c,request,p.getUniqueId(),"refine",fingerprint,contaminated?1:0);
   try(var q=prepare(c,"SELECT created_at FROM dune_exchange_inventory_ops WHERE id=?")){q.setString(1,request.toString());try(var r=q.executeQuery()){if(!r.next())throw new SQLException("Refinement receipt unavailable");return new Refined(request,contaminated,r.getLong(1));}}
  });
 }
 List<Refined> refinedReceipts(Player p)throws Exception{return atomic(p,c->{var results=new ArrayList<Refined>();try(var q=prepare(c,"SELECT id,listing_id,created_at FROM dune_exchange_inventory_ops WHERE actor_uuid=? AND kind='refine' AND created_at>=? ORDER BY created_at DESC LIMIT 100")){q.setString(1,p.getUniqueId().toString());q.setLong(2,System.currentTimeMillis()-java.util.concurrent.TimeUnit.DAYS.toMillis(90));try(var r=q.executeQuery()){while(r.next())results.add(new Refined(UUID.fromString(r.getString(1)),r.getLong(2)==1,r.getLong(3)));}}return results;});}
 private static boolean refineInput(ItemStack item,boolean contaminated){
  if(item==null||item.getType()!=Material.ORANGE_DYE||!item.hasItemMeta())return false;var data=item.getItemMeta().getPersistentDataContainer();
  String engine=data.get(new NamespacedKey("executableitems","ei-id"),PersistentDataType.STRING);
  return contaminated?"refined_spice".equals(engine):(engine==null||engine.equals("spice"))&&"spice".equals(data.get(new NamespacedKey("dunerealms","item"),PersistentDataType.STRING));
 }
 record StarterReceipt(UUID id,String kind,String server,long occurredAt){}
 record MeatReceipt(UUID id,int quantity,long occurredAt){}
 private MeatReceipt meatReceipt(Connection c,UUID request)throws SQLException{try(var q=prepare(c,"SELECT listing_id,created_at FROM dune_exchange_inventory_ops WHERE id=?")){q.setString(1,request.toString());try(var r=q.executeQuery()){if(!r.next())throw new SQLException("Meat turn-in receipt unavailable");int amount=r.getInt(1);if(amount!=25&&amount!=50)throw new SQLException("Invalid meat turn-in quantity");return new MeatReceipt(request,amount,r.getLong(2));}}}
 MeatReceipt meatTurnin(Player player,JsonObject permission)throws Exception{
  UUID request=UUID.fromString(permission.get("requestId").getAsString());permit(player,permission,"prepare_husbandry_turnin",request);int quantity=permission.get("quantity").getAsInt();if(!server.equals("arrakis")||!Set.of(25,50).contains(quantity))throw new IllegalArgumentException("Invalid Arrakis provisioner instruction");
  String kind="meat-"+quantity,fingerprint=hash(player.getUniqueId()+"\n"+permission.get("definitionId").getAsString()+"\n"+quantity);
  return atomic(player,c->{if(previous(c,request,player.getUniqueId(),kind,fingerprint)!=null)return meatReceipt(c,request);
   var storage=player.getInventory().getStorageContents();int remaining=quantity;
   for(int i=0;i<storage.length&&remaining>0;i++){var item=storage[i];if(item==null||item.isEmpty()||!item.hasItemMeta()||item.getType()!=Material.COOKED_RABBIT)continue;var data=item.getItemMeta().getPersistentDataContainer();if(!"jerboa_cooked_meat".equals(data.get(new NamespacedKey("executableitems","ei-id"),PersistentDataType.STRING))||data.has(new NamespacedKey("dunerealms","preview_only")))continue;int take=Math.min(remaining,item.getAmount());var rest=item.clone();rest.setAmount(item.getAmount()-take);storage[i]=rest.isEmpty()?null:rest;remaining-=take;}
   if(remaining>0)throw new IllegalArgumentException("Bring "+quantity+" genuine cooked Jerboa meat. Nothing was surrendered.");
   player.getInventory().setStorageContents(storage);record(c,request,player.getUniqueId(),kind,fingerprint,quantity);return meatReceipt(c,request);
  });
 }
 List<MeatReceipt> meatReceipts(Player p)throws Exception{return atomic(p,c->{var rows=new ArrayList<MeatReceipt>();try(var q=prepare(c,"SELECT id,listing_id,created_at FROM dune_exchange_inventory_ops WHERE actor_uuid=? AND kind IN ('meat-25','meat-50') ORDER BY created_at DESC LIMIT 128")){q.setString(1,p.getUniqueId().toString());try(var r=q.executeQuery()){while(r.next()){int n=r.getInt(2);if(n==25||n==50)rows.add(new MeatReceipt(UUID.fromString(r.getString(1)),n,r.getLong(3)));}}}return rows;});}
 record SupplyTask(String definition,String kind,String item,int amount,String server,String role){}
 static final List<SupplyTask> SUPPLIES=LetoQuestObservations.extendSupplies(List.of(new SupplyTask("POL-FREMEN-01","supply_water","jerboa_water_vial",6,"arrakis","stilgar"),new SupplyTask("POL-FREMEN-03","supply_sietch","farmers_bucket",1,"arrakis","stilgar"),new SupplyTask("POL-COMPANY-01","supply_company","spice",8,"sigma-draconis-iv","roma_atani"),new SupplyTask("POL-ORDOS-02","supply_ordos","refined_spice",4,"sigma-draconis-iv","roma_atani")));
 record SupplyReceipt(UUID id,String kind,long occurredAt){}
 private static boolean supplyItem(ItemStack stack,SupplyTask task){
  if(stack==null||stack.isEmpty()||!stack.hasItemMeta())return false;var data=stack.getItemMeta().getPersistentDataContainer();
  if(data.getKeys().stream().anyMatch(k->k.getKey().contains("admin")||k.getKey().equals("preview_only")))return false;
  if(task.item().equals("bottled_water"))return stack.getType()==Material.POTION
    && stack.getItemMeta() instanceof org.bukkit.inventory.meta.PotionMeta potion
    && potion.getBasePotionType()==org.bukkit.potion.PotionType.WATER&&!potion.hasCustomEffects()
    && data.getKeys().stream().noneMatch(k->k.getNamespace().equals("executableitems")||k.getKey().equals("item"));
  if(task.item().equals("spice"))return refineInput(stack,false);
  if(task.item().equals("refined_spice"))return refineInput(stack,true);
  return stack.getType()==(task.item().equals("farmers_bucket")?Material.WATER_BUCKET:Material.POTION)&&task.item().equals(data.get(new NamespacedKey("executableitems","ei-id"),PersistentDataType.STRING));
 }
 private SupplyReceipt supplyReceipt(Connection c,UUID request,SupplyTask task)throws SQLException{try(var q=prepare(c,"SELECT listing_id,created_at FROM dune_exchange_inventory_ops WHERE id=?")){q.setString(1,request.toString());try(var r=q.executeQuery()){if(!r.next()||r.getInt(1)!=task.amount())throw new SQLException("Supply receipt unavailable");return new SupplyReceipt(request,task.kind(),r.getLong(2));}}}
 SupplyReceipt supplyTurnin(Player player,JsonObject permission)throws Exception{
  UUID request=UUID.fromString(permission.get("requestId").getAsString());permit(player,permission,"prepare_pol_supply",request);
  var task=SUPPLIES.stream().filter(t->t.definition().equals(permission.get("definitionId").getAsString())&&t.kind().equals(permission.get("kind").getAsString())&&t.item().equals(permission.get("item").getAsString())&&t.amount()==permission.get("quantity").getAsInt()).findFirst().orElseThrow(()->new IllegalArgumentException("Invalid mission supply instruction"));
  if(!server.equals(task.server())||!task.role().equals(permission.get("role").getAsString()))throw new IllegalArgumentException("Return to the named quest contact.");String fingerprint=hash(player.getUniqueId()+"\n"+task.definition()+"\n"+task.amount());
  return atomic(player,c->{if(previous(c,request,player.getUniqueId(),task.kind(),fingerprint)!=null)return supplyReceipt(c,request,task);
   var storage=player.getInventory().getStorageContents();int remaining=task.amount();for(int i=0;i<storage.length&&remaining>0;i++){var item=storage[i];if(!supplyItem(item,task))continue;int take=Math.min(remaining,item.getAmount());var rest=item.clone();rest.setAmount(item.getAmount()-take);storage[i]=rest.isEmpty()?null:rest;remaining-=take;}
   if(remaining>0)throw new IllegalArgumentException("Bring "+task.amount()+" genuine "+task.item().replace('_',' ')+". Nothing was surrendered.");player.getInventory().setStorageContents(storage);record(c,request,player.getUniqueId(),task.kind(),fingerprint,task.amount());return supplyReceipt(c,request,task);
  });
 }
 List<SupplyReceipt> supplyReceipts(Player p)throws Exception{return atomic(p,c->{var rows=new ArrayList<SupplyReceipt>();try(var q=prepare(c,"SELECT id,kind,listing_id,created_at FROM dune_exchange_inventory_ops WHERE actor_uuid=? AND kind IN ('supply_water','supply_sietch','supply_company','supply_ordos','leto_gather_water','leto_gather_spice') ORDER BY created_at DESC LIMIT 32")){q.setString(1,p.getUniqueId().toString());try(var r=q.executeQuery()){while(r.next()){String kind=r.getString(2);int amount=r.getInt(3);if(SUPPLIES.stream().anyMatch(t->t.kind().equals(kind)&&t.amount()==amount&&t.server().equals(server)))rows.add(new SupplyReceipt(UUID.fromString(r.getString(1)),kind,r.getLong(4)));}}}return rows;});}
 private static final NamespacedKey CARGO_ID=new NamespacedKey("dunerealms","pol_cargo_id"),CARGO_OWNER=new NamespacedKey("dunerealms","pol_cargo_owner"),CARGO_TASK=new NamespacedKey("dunerealms","pol_cargo_task");
 record CargoTask(String definition,String item,int quantity){}
 private static final List<CargoTask> CARGO=List.of(new CargoTask("POL-FREMEN-02","spice",12),new CargoTask("POL-GUILD-02","spice",4),new CargoTask("POL-GUILD-03","refined_spice",2),new CargoTask("POL-CLAN-01","spice",4),new CargoTask("POL-COMPANY-02","spice",8),new CargoTask("POL-COMPANY-04","refined_spice",4));
 record CargoReceipt(UUID id,String kind,String server,long occurredAt){}
 private CargoReceipt cargoReceipt(Connection c,UUID request,String kind)throws SQLException{try(var q=prepare(c,"SELECT listing_id,created_at FROM dune_exchange_inventory_ops WHERE id=?")){q.setString(1,request.toString());try(var r=q.executeQuery()){if(!r.next())throw new SQLException("Cargo receipt unavailable");int world=r.getInt(1);if(world<0||world>=SERVERS.size())throw new SQLException("Invalid cargo receipt world");return new CargoReceipt(request,kind.equals("cargo-seal")?"cargo_seal":kind.equals("cargo-pickup")?"cargo_pickup":"cargo_deliver",SERVERS.get(world),r.getLong(2));}}}
 CargoReceipt cargo(Player p,JsonObject permission)throws Exception{
  UUID request=UUID.fromString(permission.get("requestId").getAsString()),manifest=UUID.fromString(permission.get("manifestId").getAsString());permit(p,permission,"prepare_pol_cargo",request);String phase=permission.get("phase").getAsString();if(!Set.of("seal","pickup","deliver").contains(phase)||!server.equals(permission.get("server").getAsString())||phase.equals("seal")&&(!server.equals("lobby")||!request.equals(manifest))||phase.equals("pickup")&&!server.equals("lobby")||phase.equals("deliver")&&server.equals("lobby"))throw new IllegalArgumentException("Return to the assigned cargo contact.");
  UUID owner=permission.has("cargoOwnerUuid")?UUID.fromString(permission.get("cargoOwnerUuid").getAsString()):p.getUniqueId();if(!phase.equals("seal")&&!owner.equals(p.getUniqueId()))throw new IllegalArgumentException("Only the assigned carrier may deliver the sealed parcel.");var task=CARGO.stream().filter(t->t.definition().equals(permission.get("definitionId").getAsString())&&t.item().equals(permission.get("item").getAsString())&&t.quantity()==permission.get("quantity").getAsInt()).findFirst().orElseThrow(()->new IllegalArgumentException("Invalid cargo manifest"));boolean defer=permission.has("deferParcel")&&permission.get("deferParcel").getAsBoolean();if((defer||phase.equals("pickup"))&&!task.definition().equals("POL-COMPANY-02"))throw new IllegalArgumentException("Invalid recovery parcel instruction.");String kind="cargo-"+phase,fingerprint=hash(p.getUniqueId()+"\n"+owner+"\n"+manifest+"\n"+task.definition()+"\n"+phase+"\n"+defer);
  return atomic(p,c->{if(previous(c,request,p.getUniqueId(),kind,fingerprint)!=null)return cargoReceipt(c,request,kind);var storage=p.getInventory().getStorageContents();
   if(phase.equals("seal")){int left=task.quantity();var supply=new SupplyTask(task.definition(),kind,task.item(),task.quantity(),server,"edric");for(int i=0;i<storage.length&&left>0;i++){var item=storage[i];if(!supplyItem(item,supply))continue;int take=Math.min(left,item.getAmount());var rest=item.clone();rest.setAmount(item.getAmount()-take);storage[i]=rest.isEmpty()?null:rest;left-=take;}if(left!=0)throw new IllegalArgumentException("Bring "+task.quantity()+" genuine "+task.item().replace('_',' ')+" to seal the parcel. Nothing was surrendered.");if(!defer)placeCargo(storage,task,manifest,owner);
   }else if(phase.equals("pickup")){placeCargo(storage,task,manifest,owner);}else{int slot=-1;for(int i=0;i<storage.length;i++){var item=storage[i];if(item==null||item.isEmpty()||item.getType()!=Material.PAPER||item.getAmount()!=1||!item.hasItemMeta())continue;var data=item.getItemMeta().getPersistentDataContainer();if(manifest.toString().equals(data.get(CARGO_ID,PersistentDataType.STRING))&&p.getUniqueId().toString().equals(data.get(CARGO_OWNER,PersistentDataType.STRING))&&task.definition().equals(data.get(CARGO_TASK,PersistentDataType.STRING))){slot=i;break;}}if(slot<0)throw new IllegalArgumentException("The exact original sealed parcel is required. Nothing was surrendered.");storage[slot]=null;}
   p.getInventory().setStorageContents(storage);record(c,request,p.getUniqueId(),kind,fingerprint,SERVERS.indexOf(server));return cargoReceipt(c,request,kind);
  });
 }
 private static void placeCargo(ItemStack[] storage,CargoTask task,UUID manifest,UUID owner){int slot=-1;for(int i=0;i<storage.length;i++)if(storage[i]==null||storage[i].isEmpty()){slot=i;break;}if(slot<0)throw new IllegalArgumentException("Make one inventory slot available for the sealed cargo.");var parcel=new ItemStack(Material.PAPER);var meta=parcel.getItemMeta();meta.displayName(net.kyori.adventure.text.Component.text("Sealed mission cargo",net.kyori.adventure.text.format.NamedTextColor.GOLD));meta.lore(List.of(net.kyori.adventure.text.Component.text(task.quantity()+" × "+task.item().replace('_',' ')),net.kyori.adventure.text.Component.text("Keep this original bound parcel for its assigned destination.")));var data=meta.getPersistentDataContainer();data.set(CARGO_ID,PersistentDataType.STRING,manifest.toString());data.set(CARGO_OWNER,PersistentDataType.STRING,owner.toString());data.set(CARGO_TASK,PersistentDataType.STRING,task.definition());parcel.setItemMeta(meta);storage[slot]=parcel;}
 List<CargoReceipt> cargoReceipts(Player p)throws Exception{return atomic(p,c->{var rows=new ArrayList<CargoReceipt>();try(var q=prepare(c,"SELECT id,kind,listing_id,created_at FROM dune_exchange_inventory_ops WHERE actor_uuid=? AND kind IN ('cargo-seal','cargo-pickup','cargo-deliver') ORDER BY created_at DESC LIMIT 128")){q.setString(1,p.getUniqueId().toString());try(var r=q.executeQuery()){while(r.next()){int world=r.getInt(3);if(world>=0&&world<SERVERS.size())rows.add(new CargoReceipt(UUID.fromString(r.getString(1)),r.getString(2).equals("cargo-seal")?"cargo_seal":r.getString(2).equals("cargo-pickup")?"cargo_pickup":"cargo_deliver",SERVERS.get(world),r.getLong(4)));}}}return rows;});}
 boolean refit(Player p,JsonObject permission,ItemStack output)throws Exception{
  UUID request=UUID.fromString(permission.get("requestId").getAsString());permit(p,permission,"prepare_refit",request);
  JsonObject input=permission.getAsJsonObject("snapshot"),plan=permission.getAsJsonObject("plan"),original=plan.getAsJsonObject("consume").getAsJsonObject("original");int slot=input.get("slot").getAsInt();String instance=original.get("instanceId").getAsString();int revision=original.get("revision").getAsInt();
  if(slot<0||slot>8||output.getAmount()!=1||original.get("amount").getAsInt()!=1)throw new IllegalArgumentException("Surrender one original item.");
  UUID receipt=EquipmentRefits.receipt(instance,revision);String fingerprint=hash(input.get("fingerprint").getAsString()+"\n"+plan.getAsJsonObject("output"));
  var templates=new LinkedHashMap<String,Integer>();for(var row:plan.getAsJsonObject("consume").getAsJsonArray("templates")){var token=row.getAsJsonObject();String id=token.get("id").getAsString();if(!Set.of("dr_mark_upgrade","dr_quality_upgrade").contains(id)||token.get("amount").getAsInt()!=1||templates.put(id,1)!=null)throw new IllegalArgumentException("Invalid upgrade templates.");}
  if(!templates.containsKey("dr_mark_upgrade"))throw new IllegalArgumentException("One equipment refit template is required.");
  return atomic(p,c->{
   if(previous(c,receipt,p.getUniqueId(),"refit",fingerprint)!=null)return false;
   try(var q=prepare(c,"SELECT MAX(created_at) FROM dune_exchange_inventory_ops WHERE actor_uuid=? AND kind='refit'")){q.setString(1,p.getUniqueId().toString());try(var r=q.executeQuery()){if(r.next()){long last=r.getLong(1);if(!r.wasNull()&&last+60000>System.currentTimeMillis())throw new IllegalArgumentException("Wait one minute between refits.");}}}
   var held=p.getInventory().getItem(slot);if(p.getInventory().getHeldItemSlot()!=slot||held==null||held.getAmount()!=1||!EquipmentRefits.fingerprint(held).equals(input.get("fingerprint").getAsString()))throw new IllegalArgumentException("Your original equipment changed. Nothing was consumed.");
   var storage=p.getInventory().getStorageContents();
   for(var entry:templates.entrySet()){int needed=entry.getValue();for(int i=0;i<storage.length&&needed>0;i++){var item=storage[i];if(item==null||item.getType()!=Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE)continue;var data=item.getItemMeta().getPersistentDataContainer();if(data.has(new NamespacedKey("dunerealms","preview_only"))||!entry.getKey().equals(data.get(new NamespacedKey("executableitems","ei-id"),PersistentDataType.STRING)))continue;var remainder=item.clone();int take=Math.min(needed,remainder.getAmount());remainder.setAmount(remainder.getAmount()-take);storage[i]=remainder.isEmpty()?null:remainder;needed-=take;}if(needed>0)throw new IllegalArgumentException("Bring the required "+entry.getKey().replace('_',' ')+".");}
   storage[slot]=output.clone();p.getInventory().setStorageContents(storage);record(c,receipt,p.getUniqueId(),"refit",fingerprint,0);return true;
  });
 }
 StarterReceipt research(Player p,JsonObject permission,ItemStack token)throws Exception{
  UUID request=UUID.fromString(permission.get("requestId").getAsString());permit(p,permission,"prepare_research",request);
  String fingerprint=permission.get("instructionHash").getAsString();if(!fingerprint.matches("[a-f0-9]{64}")||permission.getAsJsonArray("samples").size()!=1)throw new IllegalArgumentException("Invalid research instruction");
  var sample=permission.getAsJsonArray("samples").get(0).getAsJsonObject();String material=sample.get("material").getAsString();int quantity=sample.get("quantity").getAsInt();
  if(!Set.of("oak_log","cobblestone","coal","raw_copper","raw_iron","raw_gold","copper_ingot","iron_ingot","gold_ingot","lapis_lazuli","redstone","diamond","emerald","netherite_scrap","netherite_ingot").contains(material)||quantity<8||quantity>64)throw new IllegalArgumentException("Invalid research samples");
  Material type=Material.matchMaterial(material);
  if(permission.has("tokenId")){String id=permission.get("tokenId").getAsString();if(!Set.of("dr_mark_upgrade","dr_quality_upgrade").contains(id)||token==null||token.getType()!=Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE||token.getAmount()!=1||!id.equals(token.getItemMeta().getPersistentDataContainer().get(new NamespacedKey("executableitems","ei-id"),PersistentDataType.STRING)))throw new IllegalArgumentException("Registered upgrade template required");}else if(token!=null)throw new IllegalArgumentException("Unexpected research output");
  return atomic(p,c->{if(previous(c,request,p.getUniqueId(),"research",fingerprint)!=null)return starterReceipt(c,request);
   var storage=p.getInventory().getStorageContents();int remaining=quantity;
   for(int i=0;i<storage.length&&remaining>0;i++){var item=storage[i];if(item==null||item.isEmpty()||item.getType()!=type)continue;var data=item.getItemMeta().getPersistentDataContainer();if(data.has(new NamespacedKey("executableitems","ei-id"))||data.has(new NamespacedKey("dunerealms","item"))||data.has(new NamespacedKey("dunerealms","preview_only")))continue;int take=Math.min(remaining,item.getAmount());var next=item.clone();next.setAmount(item.getAmount()-take);storage[i]=next.isEmpty()?null:next;remaining-=take;}
   if(remaining>0)throw new IllegalArgumentException("Bring "+quantity+" ordinary "+material.replace('_',' ')+" research samples.");
   p.getInventory().setStorageContents(storage);if(token!=null){stamp.accept(token);if(!fits(p,token,1))throw new IllegalArgumentException("Make room for your upgrade template.");give(p,token,1);}record(c,request,p.getUniqueId(),"research",fingerprint,SERVERS.indexOf(server));return starterReceipt(c,request);
  });
 }
 private StarterReceipt starterReceipt(Connection c,UUID id)throws SQLException{
  try(var q=prepare(c,"SELECT kind,listing_id,created_at FROM dune_exchange_inventory_ops WHERE id=?")){q.setString(1,id.toString());try(var r=q.executeQuery()){if(!r.next())throw new SQLException("Starter receipt unavailable");int origin=r.getInt(2);if(origin<0||origin>=SERVERS.size())throw new SQLException("Invalid starter receipt origin");return new StarterReceipt(id,r.getString(1),SERVERS.get(origin),r.getLong(3));}}
 }
 List<StarterReceipt> starterReceipts(Player p)throws Exception{return atomic(p,c->{var rows=new ArrayList<StarterReceipt>();try(var q=prepare(c,"SELECT id FROM dune_exchange_inventory_ops WHERE actor_uuid=? AND kind IN ('starter-obtain','starter-repair','research') ORDER BY created_at DESC LIMIT 128")){q.setString(1,p.getUniqueId().toString());try(var r=q.executeQuery()){while(r.next())rows.add(starterReceipt(c,UUID.fromString(r.getString(1))));}}return rows;});}
 static String starterSlot(ItemStack item,String instance){
  if(item==null||item.isEmpty()||!item.hasItemMeta())return null;var data=item.getItemMeta().getPersistentDataContainer();if(!instance.equals(data.get(new NamespacedKey("dunerealms","starter_instance"),PersistentDataType.STRING)))return null;
  String slot=data.get(new NamespacedKey("dunerealms","starter_slot"),PersistentDataType.STRING);return Set.of("helmet","chestplate","leggings","boots").contains(slot==null?"":slot)&&item.getType().name().endsWith("_"+slot.toUpperCase(Locale.ROOT))?slot:null;
 }
 static String starterPart(ItemStack item){return item==null||item.isEmpty()||!item.hasItemMeta()?null:item.getItemMeta().getPersistentDataContainer().get(new NamespacedKey("dunerealms","starter_part"),PersistentDataType.STRING);}
 StarterReceipt starter(Player p,JsonObject permission,List<ItemStack> kit,List<ItemStack> parts)throws Exception{
  UUID request=UUID.fromString(permission.get("requestId").getAsString());permit(p,permission,"prepare_starter",request);
  String operation=permission.get("operation").getAsString(),kind="starter-"+operation,instance=permission.get("instanceId").getAsString(),fingerprint=permission.get("instructionHash").getAsString();
  if(!Set.of("obtain","parts","repair").contains(operation)||!fingerprint.matches("[a-f0-9]{64}")||kit.size()!=5||parts.size()!=4)throw new IllegalArgumentException("Invalid starter instruction");
  return atomic(p,c->{
   if(previous(c,request,p.getUniqueId(),kind,fingerprint)!=null)return starterReceipt(c,request);
   if(operation.equals("obtain")){for(var item:kit){stamp.accept(item);give(p,item,1);}}
   else if(operation.equals("parts")){
    var storage=p.getInventory().getStorageContents();for(var part:parts){boolean consumed=false;for(int i=0;i<storage.length;i++){var item=storage[i];if(item==null||item.isEmpty()||item.getType()!=part.getType()||starterPart(item)!=null)continue;var data=item.getItemMeta().getPersistentDataContainer();if(data.has(new NamespacedKey("executableitems","ei-id"))||data.has(new NamespacedKey("dunerealms","starter_instance")))continue;var remaining=item.clone();remaining.setAmount(item.getAmount()-1);storage[i]=remaining.isEmpty()?null:remaining;consumed=true;break;}if(!consumed)throw new IllegalArgumentException("Bring one iron ingot, leather, copper ingot and quartz to prepare the four repair parts.");}
    p.getInventory().setStorageContents(storage);for(var part:parts){stamp.accept(part);give(p,part,1);}
   }else{
    var contents=p.getInventory().getContents();for(String slot:List.of("helmet","chestplate","leggings","boots")){boolean consumed=false;for(int i=0;i<contents.length;i++){var item=contents[i];if(slot.equals(starterSlot(item,instance))){contents[i]=null;consumed=true;break;}}if(!consumed)throw new IllegalArgumentException("Bring all four original bound starter armour pieces. Replacement or preview armour cannot be surrendered.");}
    for(var part:parts){String wanted=starterPart(part);boolean consumed=false;for(int i=0;i<contents.length;i++){var item=contents[i];if(wanted.equals(starterPart(item))&&item.getType()==part.getType()){var remaining=item.clone();remaining.setAmount(item.getAmount()-1);contents[i]=remaining.isEmpty()?null:remaining;consumed=true;break;}}if(!consumed)throw new IllegalArgumentException("Bring all four prepared repair parts.");}
    p.getInventory().setContents(contents);
   }
   record(c,request,p.getUniqueId(),kind,fingerprint,SERVERS.indexOf(server));return starterReceipt(c,request);
  });
 }
 private static void record(Connection c,UUID id,UUID actor,String kind,String fingerprint,long listing)throws SQLException{
  try(var q=prepare(c,"INSERT INTO dune_exchange_inventory_ops(id,actor_uuid,kind,fingerprint,listing_id,created_at) VALUES(?,?,?,?,?,?)")){q.setString(1,id.toString());q.setString(2,actor.toString());q.setString(3,kind);q.setString(4,fingerprint);q.setLong(5,listing);q.setLong(6,System.currentTimeMillis());q.executeUpdate();}
 }
 static boolean fits(Player player,ItemStack unit,int amount){long remaining=amount;for(ItemStack current:player.getInventory().getStorageContents()){if(current==null||current.isEmpty())remaining-=unit.getMaxStackSize();else if(current.isSimilar(unit))remaining-=Math.max(0,unit.getMaxStackSize()-current.getAmount());if(remaining<=0)return true;}return false;}
 private static void give(Player player,ItemStack unit,int quantity){while(quantity>0){var stack=unit.clone();int n=Math.min(quantity,unit.getMaxStackSize());stack.setAmount(n);if(!player.getInventory().addItem(stack).isEmpty())throw new IllegalArgumentException("Inventory changed. The item transaction was rolled back.");quantity-=n;}}
}
