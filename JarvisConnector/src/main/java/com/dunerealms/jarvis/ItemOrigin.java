package com.dunerealms.jarvis;
import java.util.*;
import org.bukkit.*;import org.bukkit.inventory.ItemStack;import org.bukkit.inventory.meta.ItemMeta;import org.bukkit.persistence.PersistentDataType;
import net.kyori.adventure.text.Component;import net.kyori.adventure.text.format.NamedTextColor;import net.kyori.adventure.text.format.TextDecoration;import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

/** Creation metadata only. Reads/joins/trades never invent an old item's origin.
 * No miner, timestamp or per-unit serial: equal-world commodities still stack. */
final class ItemOrigin {
 static final NamespacedKey WORLD=new NamespacedKey("dunerealms","origin_world");
 private static String server;
 static void configure(String value){server=value;}
 static String label(String value){
  if("salusa_secundus".equals(value))return "Salusa Secundus";
  if("jarvis-hq".equals(value))return "J.A.R.V.I.S. HQ";
  if("lobby_base".equals(value))return "Lobby";
  if("lobby_base_nether".equals(value))return "Lobby · Nether";
  if("lobby_base_the_end".equals(value))return "Lobby · The End";
  if("lobby_arrakis".equals(value))return "Arrakis build world";
  String profile=PlanetItemArtwork.profile(value);
  if(profile==null)return null;
  return switch(profile){
   case "arrakis"->"Arrakis";
   case "caladan"->"Caladan";
   case "giedi_prime"->"Giedi Prime · Harkonnen";
   case "giedi_prime_nether"->"Giedi Prime · Nether";
   case "kaitain"->"Kaitain";
   case "sigma_draconis_iv"->"Sigma Draconis IV";
   case "sigma_draconis_iv_the_end"->"Sigma Draconis IV · The End";
   case "guild"->"Spacing Guild";
   default->null;
  };
 }
 static String canonical(String world){
  return switch(world){
   case "giedi-prime" -> "giedi_prime";
   case "sigma-draconis-iv", "sigmadraken-iv" -> "sigma_draconis_iv";
   default -> world;
  };
 }
 static void created(ItemStack item){created(item,server);}
 static void created(ItemStack item,String homeworld){if(item==null||item.isEmpty()||homeworld==null)return;var meta=item.getItemMeta();if(meta==null)return;var data=meta.getPersistentDataContainer();if(data.has(WORLD)||data.has(new NamespacedKey("dunerealms","preview_only")))return;String origin=label(homeworld);if(origin==null)return;data.set(WORLD,PersistentDataType.STRING,canonical(homeworld));decorate(meta);item.setItemMeta(meta);}
 static void decorate(ItemMeta meta){String origin=meta.getPersistentDataContainer().get(WORLD,PersistentDataType.STRING),label=origin==null?null:label(origin);if(label==null)return;var lore=new ArrayList<Component>(meta.hasLore()?meta.lore():List.of());if(lore.stream().anyMatch(line->PlainTextComponentSerializer.plainText().serialize(line).startsWith("Herkomstwereld: ")))return;lore.removeIf(line->PlainTextComponentSerializer.plainText().serialize(line).startsWith("Origin world: "));lore.add(Component.text("Origin world: ",net.kyori.adventure.text.format.TextColor.color(0xE5B95E)).append(Component.text(label,net.kyori.adventure.text.format.TextColor.color(0xEAE3CC))).decoration(TextDecoration.ITALIC,false));meta.lore(lore);}
 static void decorate(ItemStack item){if(item==null||item.isEmpty())return;var meta=item.getItemMeta();decorate(meta);item.setItemMeta(meta);}
}
