package com.dunerealms.jarvis;

import com.google.gson.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.persistence.PersistentDataType;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

/** One original and exact templates, replaced through Core's inventory checkpoint. */
final class EquipmentRefits {
 static final NamespacedKey INSTANCE=new NamespacedKey("dunerealms","refit_instance"),REVISION=new NamespacedKey("dunerealms","refit_revision"),ORG=new NamespacedKey("dunerealms","refit_organisation"),STORY=new NamespacedKey("dunerealms","refit_story"),TITLE=new NamespacedKey("dunerealms","refit_title");
 private final ExchangeInventory inventory;private final ItemMetadataOverlay metadata;private final StarterKitFlow quartermaster;private final ItemMetadataPolicy policy;private final String server;
 EquipmentRefits(ExchangeInventory inventory,ItemMetadataOverlay metadata,StarterKitFlow quartermaster,ItemMetadataPolicy policy,String server){this.inventory=inventory;this.metadata=metadata;this.quartermaster=quartermaster;this.policy=policy;this.server=server;}
 static String fingerprint(ItemStack item){return ExchangeInventory.hash(Base64.getEncoder().encodeToString(item.serializeAsBytes()));}
 static String template(String kind,int mark,String quality){return Set.of("helmet","chestplate","leggings","boots").contains(kind)?"dr_s1_"+quality+"_mk"+mark+"_"+kind:kind.equals("shovel")?"dr_s1_spice_shovel_mk"+mark:"dr_s1_"+kind+"_mk"+mark;}
 JsonObject snapshot(Player player){
  quartermaster.nearby(player);int slot=player.getInventory().getHeldItemSlot();var item=player.getInventory().getItem(slot);
  if(item==null||item.isEmpty()||item.getAmount()!=1)throw new IllegalArgumentException("Hold one original tool, weapon or stillsuit piece.");
  ExchangeInventory.tradeable(item);metadata.stamp(item);player.getInventory().setItem(slot,item);var meta=item.getItemMeta();var data=meta.getPersistentDataContainer();
  String material=item.getType().name().toLowerCase(Locale.ROOT),kind=null;
  for(String candidate:List.of("pickaxe","shovel","axe","hoe","sword","helmet","chestplate","leggings","boots"))if(material.endsWith("_"+candidate)){kind=candidate;break;}
  if(Set.of("bow","crossbow","trident","mace").contains(material))kind=material.equals("mace")?"hammer":material;
  if(kind==null)throw new IllegalArgumentException("This item has no ordinary refit ladder.");
  String quality=data.get(ItemMetadataOverlay.QUALITY,PersistentDataType.STRING),mark=data.get(ItemMetadataOverlay.MARK,PersistentDataType.STRING),engine=data.get(new NamespacedKey("executableitems","ei-id"),PersistentDataType.STRING);
  if(mark==null||!mark.matches("(?:[0-9]|1[0-4])")||engine!=null&&!engine.equals(template(kind,Integer.parseInt(mark),quality)))throw new IllegalArgumentException("This special item needs its own upgrade quest.");
  String instance=data.get(INSTANCE,PersistentDataType.STRING);int revision=data.getOrDefault(REVISION,PersistentDataType.INTEGER,1);
  if(instance==null&&data.has(REVISION)||instance!=null&&!instance.matches("[a-fA-F0-9-]{36}:[0-9]{1,4}")||revision<1)throw new IllegalArgumentException("Original item identity requires review.");
  var result=new JsonObject();result.addProperty("fingerprint",fingerprint(item));result.addProperty("slot",slot);result.addProperty("instanceId",instance);result.addProperty("revision",revision);result.addProperty("amount",1);result.addProperty("kind",kind);result.addProperty("equipmentMark",Integer.parseInt(mark));result.addProperty("quality",quality);result.addProperty("material",material);
  var enchantments=new JsonObject();meta.getEnchants().forEach((e,level)->enchantments.addProperty(e.getKey().getKey(),level));result.add("enchantments",enchantments);return result;
 }
 boolean execute(Player player,JsonObject permission)throws Exception{
  UUID npc=quartermaster.nearby(player);if(!server.equals(permission.get("server").getAsString())||!npc.toString().equals(permission.get("npcUuid").getAsString()))throw new IllegalArgumentException("Return to the same quartermaster.");
  JsonObject input=permission.getAsJsonObject("snapshot"),plan=permission.getAsJsonObject("plan"),output=plan.getAsJsonObject("output");
  if(!"organisation-refit-v1".equals(plan.get("policy").getAsString())||output.get("amount").getAsInt()!=1||output.get("equipmentMark").getAsInt()!=input.get("equipmentMark").getAsInt()+1||output.get("revision").getAsInt()!=input.get("revision").getAsInt()+1)throw new IllegalArgumentException("Invalid refit instruction.");
  int slot=input.get("slot").getAsInt();if(slot<0||slot>8)throw new IllegalArgumentException("Invalid equipment slot.");
  var before=player.getInventory().getItem(slot);if(before==null||!fingerprint(before).equals(input.get("fingerprint").getAsString()))throw new IllegalArgumentException("Your original equipment changed. Reopen the workshop.");
  String quality=output.get("quality").getAsString(),kind=output.get("kind").getAsString(),id=template(kind,output.get("equipmentMark").getAsInt(),quality),materialName=output.get("material").getAsString().toUpperCase(Locale.ROOT);
  var grade=policy.template(id,materialName);if(grade==null||!Set.of("common","uncommon","rare","very_rare").contains(grade.quality())||!grade.quality().equals(quality)||!grade.mark().equals(output.get("equipmentMark").getAsString()))throw new IllegalArgumentException("The target upgrade profile changed.");
  Material material=Material.matchMaterial(materialName);if(material==null)throw new IllegalArgumentException("This server does not support the next material.");
  var after=before.clone();Integer sourceMax=before.getData(io.papermc.paper.datacomponent.DataComponentTypes.MAX_DAMAGE);int oldMax=sourceMax==null?0:sourceMax,oldDamage=before.getItemMeta() instanceof Damageable d?d.getDamage():0;after.setType(material);var meta=after.getItemMeta();Integer targetMax=after.getData(io.papermc.paper.datacomponent.DataComponentTypes.MAX_DAMAGE);int newMax=targetMax==null?0:targetMax;
  if(meta instanceof Damageable damage&&oldMax>0&&newMax>0)damage.setDamage(Math.min(newMax-1,(int)Math.ceil((double)oldDamage*newMax/oldMax)));
  for(var enchantment:new HashSet<>(meta.getEnchants().keySet()))meta.removeEnchant(enchantment);
  for(var e:output.getAsJsonObject("enchantments").entrySet()){var enchantment=Registry.ENCHANTMENT.get(NamespacedKey.minecraft(e.getKey()));int level=e.getValue().getAsInt();if(enchantment==null||level<1||level>255)throw new IllegalArgumentException("Unsupported refit enchantment.");meta.addEnchant(enchantment,level,true);}
  var data=meta.getPersistentDataContainer();String instance=output.get("instanceId").getAsString();if(!instance.matches("[a-fA-F0-9-]{36}:[0-9]{1,4}"))throw new IllegalArgumentException("Invalid original identity.");
  String current=data.get(INSTANCE,PersistentDataType.STRING);if(current!=null&&!current.equals(instance))throw new IllegalArgumentException("Original equipment identity changed.");
  if(!data.has(STORY,PersistentDataType.STRING))data.set(STORY,PersistentDataType.STRING,RefitItemArtwork.story(before).toString());
  var origin=new NamespacedKey("dunerealms","origin_season");if(!data.has(origin,PersistentDataType.STRING))data.set(origin,PersistentDataType.STRING,"S1");
  if(!data.has(TITLE,PersistentDataType.STRING)){String title=meta.hasDisplayName()?PlainTextComponentSerializer.plainText().serialize(meta.displayName()).replaceAll("\\p{Co}","").strip():EquipmentLoreStyle.label(kind);data.set(TITLE,PersistentDataType.STRING,title);}
  data.set(INSTANCE,PersistentDataType.STRING,instance);data.set(REVISION,PersistentDataType.INTEGER,output.get("revision").getAsInt());data.set(ORG,PersistentDataType.STRING,output.getAsJsonObject("organisationGear").toString());data.set(new NamespacedKey("executableitems","ei-id"),PersistentDataType.STRING,id);data.remove(new NamespacedKey("dunerealms","metadata_lore_header"));meta.setItemModel(materialName.startsWith("NETHERITE_")&&Set.of("helmet","chestplate","leggings","boots").contains(kind)?new NamespacedKey("dunerealms","equipment/"+quality+"_mk"+grade.mark()+"_"+kind):null);after.setItemMeta(meta);metadata.stamp(after);RefitItemArtwork.style(after,true);ItemOrigin.decorate(after);
  return inventory.refit(player,permission,after);
 }
 static UUID receipt(String instance,int revision){return UUID.nameUUIDFromBytes(("organisation-refit:"+instance+":"+revision).getBytes(StandardCharsets.UTF_8));}
}
