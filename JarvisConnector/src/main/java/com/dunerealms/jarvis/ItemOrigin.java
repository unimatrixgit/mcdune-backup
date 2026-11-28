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
 static String label(String value){return switch(value){case "arrakis","arrakduin"->"Arrakis";case "caladan","kaladam"->"Caladan";case "giedi-prime","giedi_prime","giedermark"->"Giedi Prime · Harkonnen";case "kaitain","kaiterhof"->"Kaitain";case "sigma-draconis-iv","sigma_draconis_iv","sigmadraken-iv"->"Sigmadraken IV";case "lobby","guild_lobby"->"Spacing Guild";case "jarvis-hq"->"J.A.R.V.I.S. HQ";default->null;};}
 static void created(ItemStack item){created(item,server);}
 static void created(ItemStack item,String homeworld){if(item==null||item.isEmpty()||homeworld==null)return;var meta=item.getItemMeta();if(meta==null)return;var data=meta.getPersistentDataContainer();if(data.has(WORLD)||data.has(new NamespacedKey("dunerealms","preview_only")))return;String origin=label(homeworld);if(origin==null)return;data.set(WORLD,PersistentDataType.STRING,homeworld);decorate(meta);item.setItemMeta(meta);}
 static void decorate(ItemMeta meta){String origin=meta.getPersistentDataContainer().get(WORLD,PersistentDataType.STRING),label=origin==null?null:label(origin);if(label==null)return;var lore=new ArrayList<Component>(meta.hasLore()?meta.lore():List.of());if(lore.stream().anyMatch(line->PlainTextComponentSerializer.plainText().serialize(line).startsWith("Herkomstwereld: ")))return;lore.removeIf(line->PlainTextComponentSerializer.plainText().serialize(line).startsWith("Origin world: "));lore.add(Component.text("Origin world: ",net.kyori.adventure.text.format.TextColor.color(0xE5B95E)).append(Component.text(label,net.kyori.adventure.text.format.TextColor.color(0xEAE3CC))).decoration(TextDecoration.ITALIC,false));meta.lore(lore);}
 static void decorate(ItemStack item){if(item==null||item.isEmpty())return;var meta=item.getItemMeta();decorate(meta);item.setItemMeta(meta);}
}
