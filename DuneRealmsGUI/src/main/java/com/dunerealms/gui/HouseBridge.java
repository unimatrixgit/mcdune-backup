package com.dunerealms.gui;

import com.google.gson.JsonObject;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

/** Presentation delegates to the one shared translator API; no credentials or HTTP client here. */
final class HouseBridge {
 private final Plugin translator;
 private final Method house, world;
 HouseBridge() {
  translator = Bukkit.getPluginManager().getPlugin("JarvisTranslator");
  if (translator == null || !translator.isEnabled()) throw new IllegalStateException("JarvisTranslator is required");
  try {
   house = translator.getClass().getMethod("requestHouse", UUID.class, String.class, int.class, UUID.class);
   world = translator.getClass().getMethod("worldOnline", String.class);
  } catch (ReflectiveOperationException missing) { throw new IllegalStateException("Translator API unavailable", missing); }
 }
 private Object call(Method method, Object... args) throws Exception {
  if (!translator.isEnabled()) throw new IllegalStateException("Translator unavailable");
  try { return method.invoke(translator, args); }
  catch (InvocationTargetException wrapped) { if (wrapped.getCause() instanceof Exception cause) throw cause; throw new IllegalStateException("Translator request failed"); }
 }
 JsonObject request(UUID player, String faction, int version, UUID requestId) throws Exception { return (JsonObject) call(house, player, faction, version, requestId); }
 JsonObject quests(UUID player,JsonObject input)throws Exception{return (JsonObject)call(translator.getClass().getMethod("requestQuests",UUID.class,JsonObject.class),player,input);}
 JsonObject decisions(UUID player,JsonObject input)throws Exception{return (JsonObject)call(translator.getClass().getMethod("requestPoliticalDecisions",UUID.class,JsonObject.class),player,input);}
 JsonObject spice(UUID player,JsonObject input)throws Exception{return (JsonObject)call(translator.getClass().getMethod("requestSpice",UUID.class,JsonObject.class),player,input);}
 int spiceCount(org.bukkit.entity.Player p)throws Exception{return ((Number)call(translator.getClass().getMethod("spiceCount",org.bukkit.entity.Player.class),p)).intValue();}
 int spiceCount(org.bukkit.entity.Player p,String channel)throws Exception{return ((Number)call(translator.getClass().getMethod("spiceCount",org.bukkit.entity.Player.class,String.class),p,channel)).intValue();}
 void sellSpice(org.bukkit.entity.Player p,JsonObject permit)throws Exception{call(translator.getClass().getMethod("sellSpice",org.bukkit.entity.Player.class,JsonObject.class),p,permit);}
 @SuppressWarnings("unchecked") java.util.List<UUID> spiceReceipts(org.bukkit.entity.Player p)throws Exception{return (java.util.List<UUID>)call(translator.getClass().getMethod("spiceReceipts",org.bukkit.entity.Player.class),p);}
 void refreshKits(org.bukkit.entity.Player player)throws Exception{call(translator.getClass().getMethod("refreshKits",org.bukkit.entity.Player.class),player);}
 java.util.UUID refinerNpc(org.bukkit.entity.Player player)throws Exception{return (java.util.UUID)call(translator.getClass().getMethod("refinerNpc",org.bukkit.entity.Player.class),player);}
 void refineSpice(org.bukkit.entity.Player player,JsonObject permit)throws Exception{call(translator.getClass().getMethod("refineSpice",org.bukkit.entity.Player.class,JsonObject.class),player,permit);}
 java.util.UUID starterNpc(org.bukkit.entity.Player player)throws Exception{return (java.util.UUID)call(translator.getClass().getMethod("starterNpc",org.bukkit.entity.Player.class),player);}
 java.util.UUID questCharacterNpc(org.bukkit.entity.Player player,String role)throws Exception{return (java.util.UUID)call(translator.getClass().getMethod("questCharacterNpc",org.bukkit.entity.Player.class,String.class),player,role);}
 void research(org.bukkit.entity.Player p,JsonObject permit)throws Exception{call(translator.getClass().getMethod("research",org.bukkit.entity.Player.class,JsonObject.class),p,permit);}
 JsonObject refitSnapshot(org.bukkit.entity.Player p)throws Exception{return (JsonObject)call(translator.getClass().getMethod("refitSnapshot",org.bukkit.entity.Player.class),p);}
 boolean refitEquipment(org.bukkit.entity.Player p,JsonObject permit)throws Exception{return Boolean.TRUE.equals(call(translator.getClass().getMethod("refitEquipment",org.bukkit.entity.Player.class,JsonObject.class),p,permit));}
 void starterKit(org.bukkit.entity.Player player,JsonObject permit)throws Exception{call(translator.getClass().getMethod("starterKit",org.bukkit.entity.Player.class,JsonObject.class),player,permit);}
 void husbandryTurnin(org.bukkit.entity.Player player,JsonObject permit)throws Exception{call(translator.getClass().getMethod("husbandryTurnin",org.bukkit.entity.Player.class,JsonObject.class),player,permit);}
 void polSupplyTurnin(org.bukkit.entity.Player player,JsonObject permit)throws Exception{call(translator.getClass().getMethod("polSupplyTurnin",org.bukkit.entity.Player.class,JsonObject.class),player,permit);}
 void polCargo(org.bukkit.entity.Player player,JsonObject permit)throws Exception{call(translator.getClass().getMethod("polCargo",org.bukkit.entity.Player.class,JsonObject.class),player,permit);}
 void houseMentorIntroduction(org.bukkit.entity.Player player,String role)throws Exception{call(translator.getClass().getMethod("houseMentorIntroduction",org.bukkit.entity.Player.class,String.class),player,role);}
 void smugglerIntroduction(org.bukkit.entity.Player player)throws Exception{call(translator.getClass().getMethod("smugglerIntroduction",org.bukkit.entity.Player.class),player);}
 void citizenIntroduction(org.bukkit.entity.Player player)throws Exception{call(translator.getClass().getMethod("citizenIntroduction",org.bukkit.entity.Player.class),player);}
 JsonObject itemPreview(UUID player,UUID id,int revision)throws Exception{return (JsonObject)call(translator.getClass().getMethod("requestItemPreview",UUID.class,UUID.class,int.class),player,id,revision);}
 org.bukkit.inventory.ItemStack buildItemPreview(org.bukkit.entity.Player player,JsonObject data,boolean panels)throws Exception{return (org.bukkit.inventory.ItemStack)call(translator.getClass().getMethod("buildItemPreview",org.bukkit.entity.Player.class,JsonObject.class,boolean.class),player,data,panels);}
  JsonObject exchange(UUID player,JsonObject input)throws Exception{return (JsonObject)call(translator.getClass().getMethod("requestExchange",UUID.class,JsonObject.class),player,input);}
 org.bukkit.inventory.ItemStack exchangeIcon(JsonObject row)throws Exception{return (org.bukkit.inventory.ItemStack)call(translator.getClass().getMethod("exchangeIcon",JsonObject.class),row);}
 long exchangePublish(org.bukkit.entity.Player p,JsonObject permit,UUID request,org.bukkit.inventory.ItemStack expected,int slot,int amount,long price)throws Exception{return ((Number)call(translator.getClass().getMethod("exchangePublish",org.bukkit.entity.Player.class,JsonObject.class,UUID.class,org.bukkit.inventory.ItemStack.class,int.class,int.class,long.class),p,permit,request,expected,slot,amount,price)).longValue();}
 int exchangeCancel(org.bukkit.entity.Player p,JsonObject permit,UUID request,long id)throws Exception{return ((Number)call(translator.getClass().getMethod("exchangeCancel",org.bukkit.entity.Player.class,JsonObject.class,UUID.class,long.class),p,permit,request,id)).intValue();}
 int exchangeDeliver(org.bukkit.entity.Player p)throws Exception{return ((Number)call(translator.getClass().getMethod("exchangeDeliver",org.bukkit.entity.Player.class),p)).intValue();}
 JsonObject guild(UUID player,JsonObject input)throws Exception{return (JsonObject)call(translator.getClass().getMethod("requestGuild",UUID.class,JsonObject.class),player,input);}
 void returnSmuggler(org.bukkit.entity.Player player)throws Exception{call(translator.getClass().getMethod("returnSmuggler",org.bukkit.entity.Player.class),player);}
 void dispatchGuild(org.bukkit.entity.Player player,JsonObject ticket)throws Exception{call(translator.getClass().getMethod("dispatchGuild",org.bukkit.entity.Player.class,JsonObject.class),player,ticket);}
 void returnGuild(org.bukkit.entity.Player player)throws Exception{call(translator.getClass().getMethod("returnGuild",org.bukkit.entity.Player.class),player);}
 boolean worldOnline(String name) throws Exception { return Boolean.TRUE.equals(call(world, name)); }
 JsonObject organisations(UUID player)throws Exception{return (JsonObject)call(translator.getClass().getMethod("requestOrganisations",UUID.class),player);}
 @SuppressWarnings("unchecked") java.util.concurrent.CompletableFuture<JsonObject> homeSmuggler(org.bukkit.entity.Player player,UUID contact,JsonObject input)throws Exception{return (java.util.concurrent.CompletableFuture<JsonObject>)call(translator.getClass().getMethod("homeSmuggler",org.bukkit.entity.Player.class,UUID.class,JsonObject.class),player,contact,input);}
 JsonObject warMuster(UUID player,JsonObject input)throws Exception{return (JsonObject)call(translator.getClass().getMethod("requestWarMuster",UUID.class,JsonObject.class),player,input);}
 JsonObject warReport(UUID player)throws Exception{return (JsonObject)call(translator.getClass().getMethod("warReport",UUID.class),player);}
 org.bukkit.inventory.ItemStack menuItem(org.bukkit.entity.Player player)throws Exception{return (org.bukkit.inventory.ItemStack)call(translator.getClass().getMethod("menuItem",org.bukkit.entity.Player.class),player);}
 void addedItem(org.bukkit.entity.Player player,org.bukkit.inventory.ItemStack item,int slot)throws Exception{call(translator.getClass().getMethod("announceItemInventory",org.bukkit.entity.Player.class,org.bukkit.inventory.ItemStack.class,int.class),player,item,slot);}
 @SuppressWarnings("unchecked") org.bukkit.inventory.ItemStack lorePreview(String kind,org.bukkit.Material material,String title,java.util.Map<String,String> facts)throws Exception{return (org.bukkit.inventory.ItemStack)call(translator.getClass().getMethod("formatItemLore",org.bukkit.inventory.ItemStack.class,String.class,String.class,String.class,java.util.Map.class,String.class,String.class),new org.bukkit.inventory.ItemStack(material),kind,title,"Design preview. Not a redeemable instrument.",facts,"Issued values come from its JARVIS key.",null);}
 @SuppressWarnings("unchecked") java.util.concurrent.CompletableFuture<JsonObject> action(org.bukkit.entity.Player player,JsonObject input)throws Exception{return (java.util.concurrent.CompletableFuture<JsonObject>)call(translator.getClass().getMethod("organisationAction",org.bukkit.entity.Player.class,JsonObject.class),player,input);}
}
