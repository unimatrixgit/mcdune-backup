package com.dunerealms.jarvis;
import com.google.gson.*;
import java.util.*;
import org.bukkit.*;import org.bukkit.inventory.*;import org.bukkit.persistence.PersistentDataType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

/** Same lore panels, with a purple organisation name and mark. */
final class RefitItemArtwork {
 static JsonArray story(ItemStack original){var result=new JsonArray();var meta=original.getItemMeta();if(meta.lore()==null)return result;for(var row:meta.lore()){
  String text=PlainTextComponentSerializer.plainText().serialize(row).replaceAll("\\p{Co}","").strip();
  if(text.equals("ENCHANTMENTS")||text.equals("STATS"))break;
  if(text.isBlank()||text.matches("(?i).*(?:COMMON|RARE|LEGENDARY|MYTHIC|RELIC).*\\|.*MK.*")||text.startsWith("S1 ")||text.startsWith("J.A.R.V.I.S.")||text.startsWith("LORE TEST"))continue;
  if(result.size()<6)result.add(text.substring(0,Math.min(text.length(),120)));
 }return result;}
 static void style(ItemStack item,boolean panels){var meta=item.getItemMeta();var data=meta.getPersistentDataContainer();if(!data.has(EquipmentRefits.ORG,PersistentDataType.STRING))return;
  var org=JsonParser.parseString(data.get(EquipmentRefits.ORG,PersistentDataType.STRING)).getAsJsonObject();String quality=data.get(ItemMetadataOverlay.QUALITY,PersistentDataType.STRING),colour=EquipmentLoreStyle.colour(quality);int mark=Integer.parseInt(data.get(ItemMetadataOverlay.MARK,PersistentDataType.STRING)),q=EquipmentLoreStyle.QUALITIES.indexOf(quality);
  String title=data.get(EquipmentRefits.TITLE,PersistentDataType.STRING);meta.displayName(line(q,0,"&d&l"+title,panels));var lore=new ArrayList<Component>();lore.add(Component.empty());lore.add(line(q,1,colour+"&l"+quality.replace('_',' ').toUpperCase(Locale.ROOT)+" &r&8| &d&oMK "+EquipmentLoreStyle.roman(mark),panels));lore.add(LorePanels.LEGACY.deserialize("&d"+org.get("tag").getAsString()+" &8| Organisation equipment"));lore.add(Component.empty());
  lore.add(LorePanels.LEGACY.deserialize("&8Origin season: "+data.getOrDefault(new NamespacedKey("dunerealms","origin_season"),PersistentDataType.STRING,"S1")));
  for(var text:JsonParser.parseString(data.get(EquipmentRefits.STORY,PersistentDataType.STRING)).getAsJsonArray())lore.add(LorePanels.LEGACY.deserialize("&7&o"+text.getAsString()));
  lore.add(Component.empty());lore.add(line(q,2,colour+"&lENCHANTMENTS",panels));var entries=new TreeMap<String,Integer>();meta.getEnchants().forEach((e,level)->entries.put(e.getKey().getKey(),level));var rows=new ArrayList<String>();entries.forEach((id,level)->rows.add(colour+EquipmentLoreStyle.label(id)+"  &r"+EquipmentLoreStyle.shade(quality)+"&o"+EquipmentLoreStyle.roman(level)));if(rows.isEmpty())rows.add("&8None");for(int i=0;i<rows.size();i++)lore.add(line(q,i==rows.size()-1?4:3,rows.get(i),panels));
  lore.add(Component.empty());lore.add(line(q,5,EquipmentLoreStyle.hex("78c6b0")+"&lSTATS",panels));var stats=EquipmentLoreStyle.stats(item);for(int i=0;i<stats.size();i++)lore.add(line(q,i==stats.size()-1?7:6,stats.get(i),panels));meta.lore(lore);meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES,ItemFlag.HIDE_ENCHANTS);meta.setTooltipStyle(panels?new NamespacedKey("dunerealms","quality/"+quality):null);item.setItemMeta(meta);
 }
 private static Component line(int q,int row,String text,boolean panels){return panels?LorePanels.row(q,row,text):LorePanels.LEGACY.deserialize(text);}
}
