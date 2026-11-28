package com.dunerealms.jarvis;

import java.util.*;
import java.util.regex.Pattern;
import java.math.BigDecimal;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import io.papermc.paper.datacomponent.DataComponentTypes;

/** Only presentation: native identity, enchantments, attributes and damage stay intact. */
final class EquipmentLoreStyle implements Listener {
 static final List<String> QUALITIES=List.of("common","uncommon","rare","very_rare","legendary","mythic");
 private static final NamespacedKey ID=new NamespacedKey("executableitems","ei-id");
 private static final Pattern EQUIPMENT=Pattern.compile("dr_s1_(common|uncommon|rare|very_rare|legendary|mythic)_mk([0-9]+)_(helmet|chestplate|leggings|boots)");
 private static final List<String> ENCHANT_ORDER=List.of("protection","unbreaking","mending","thorns","respiration","aqua_affinity","swift_sneak","feather_falling","depth_strider","soul_speed");
 private final Plugin plugin;
 private final Set<UUID> panelsLoaded=new HashSet<>();
 EquipmentLoreStyle(Plugin plugin){this.plugin=plugin;Bukkit.getPluginManager().registerEvents(this,plugin);for(Player player:Bukkit.getOnlinePlayers())later(player);}
 private void later(Player player){Bukkit.getScheduler().runTask(plugin,()->{if(player.isOnline())refresh(player);});}
 @EventHandler(priority=EventPriority.MONITOR) public void joined(PlayerJoinEvent event){later(event.getPlayer());}
 @EventHandler(priority=EventPriority.MONITOR) public void left(PlayerQuitEvent event){panelsLoaded.remove(event.getPlayer().getUniqueId());}
 @EventHandler(priority=EventPriority.MONITOR) public void pack(PlayerResourcePackStatusEvent event){
  var file=new java.io.File(plugin.getDataFolder().getParentFile(),"DunerealmsGUI/gui-pack.yml");
  var data=org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file);
  if(!event.getID().toString().equals(data.getString("id","")))return;
  if(event.getStatus()==PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED){panelsLoaded.add(event.getPlayer().getUniqueId());later(event.getPlayer());}
  else if(event.getStatus()!=PlayerResourcePackStatusEvent.Status.ACCEPTED&&event.getStatus()!=PlayerResourcePackStatusEvent.Status.DOWNLOADED){panelsLoaded.remove(event.getPlayer().getUniqueId());later(event.getPlayer());}
 }
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void held(PlayerItemHeldEvent event){later(event.getPlayer());}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void clicked(InventoryClickEvent event){if(event.getWhoClicked() instanceof Player player)later(player);}
 @EventHandler(priority=EventPriority.MONITOR) public void closed(InventoryCloseEvent event){if(event.getPlayer() instanceof Player player)later(player);}
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void pickup(EntityPickupItemEvent event){if(event.getEntity() instanceof Player player)later(player);}
 private void refresh(Player player){for(ItemStack item:player.getInventory().getContents())style(item,panelsLoaded.contains(player.getUniqueId()));}
 private void style(ItemStack item,boolean panels){
  if(item==null||!item.hasItemMeta())return;var meta=item.getItemMeta();String id=meta.getPersistentDataContainer().get(ID,PersistentDataType.STRING);if(id==null)return;
  if(meta.getPersistentDataContainer().has(EquipmentRefits.ORG,PersistentDataType.STRING)){RefitItemArtwork.style(item,panels);return;}
  var match=EQUIPMENT.matcher(id);if(!match.matches())return;
  int mark;try{mark=Integer.parseInt(match.group(2));}catch(NumberFormatException invalid){return;}
  String quality=match.group(1),slot=match.group(3);
  if(!valid(quality,mark)||!item.getType().name().equals("NETHERITE_"+slot.toUpperCase(Locale.ROOT)))return;
  var enchants=new TreeMap<String,Integer>();meta.getEnchants().forEach((enchantment,level)->enchants.put(enchantment.getKey().getKey(),level));
  String title=meta.hasDisplayName()?PlainTextComponentSerializer.plainText().serialize(meta.displayName()).replaceAll("\\p{Co}",""):"Imperial "+label(slot);
  var card=card(quality,mark,title.strip(),enchants);
  int q=QUALITIES.indexOf(quality);Component name=panels?LorePanels.row(q,0,card.name()):LorePanels.LEGACY.deserialize(card.name());
  var lore=new ArrayList<Component>();lore.add(Component.empty());
  lore.add(panels?LorePanels.row(q,1,card.lore().getFirst()):LorePanels.LEGACY.deserialize(card.lore().getFirst()));
  lore.add(LorePanels.LEGACY.deserialize("&8S1 | STILLSUIT EQUIPMENT"));lore.add(Component.empty());
  lore.add(LorePanels.LEGACY.deserialize("&7&oForged for the long desert."));lore.add(Component.empty());
  var entries=card.lore().subList(6,card.lore().size());
  lore.add(panels?LorePanels.row(q,2,colour(quality)+"&lENCHANTMENTS"):LorePanels.LEGACY.deserialize(colour(quality)+"&lENCHANTMENTS"));
  for(int i=0;i<entries.size();i++)lore.add(panels?LorePanels.row(q,i==entries.size()-1?4:3,entries.get(i)):LorePanels.LEGACY.deserialize(entries.get(i)));
  lore.add(Component.empty());var stats=stats(item);
  lore.add(panels?LorePanels.row(q,5,hex("78c6b0")+"&lSTATS"):LorePanels.LEGACY.deserialize(hex("78c6b0")+"&lSTATS"));
  for(int i=0;i<stats.size();i++){String line=stats.get(i);lore.add(panels?LorePanels.row(q,i==stats.size()-1?7:6,line):LorePanels.LEGACY.deserialize(line));}
  var tooltip=panels?new NamespacedKey("dunerealms","quality/"+quality):null;
  if(Objects.equals(tooltip,meta.getTooltipStyle())&&name.equals(meta.displayName())&&lore.equals(meta.lore())&&meta.hasItemFlag(ItemFlag.HIDE_ATTRIBUTES))return;
  meta.setTooltipStyle(tooltip);meta.displayName(name);meta.lore(lore);meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);item.setItemMeta(meta);
 }
 static List<String> stats(ItemStack item){
  var stats=new ArrayList<String>();var attributes=item.getData(DataComponentTypes.ATTRIBUTE_MODIFIERS);
  if(attributes!=null)for(var entry:attributes.modifiers()){
   if(!entry.getGroup().test(item.getType().getEquipmentSlot()))continue;
   String id=entry.attribute().getKey().getKey();double amount=entry.modifier().getAmount();String name=label(id),value;
   switch(entry.modifier().getOperation()){
    case ADD_NUMBER -> {if(id.equals("knockback_resistance")){name="Knockback resist";value=number(amount*100)+"%";}else value=number(amount);}
    case ADD_SCALAR -> value=number(amount*100)+"% base";
    case MULTIPLY_SCALAR_1 -> value=number(amount*100)+"% total";
    default -> throw new IllegalStateException("Unsupported attribute operation");
   }
   if(id.equals("armor"))name="Armour";if(id.equals("armor_toughness"))name="Toughness";
   stats.add(hex("78c6b0")+name+"  &r"+hex("b5e5d9")+"&o"+(amount>=0?"+":"")+value);
  }
  if(stats.isEmpty())stats.add("&8No base attributes");return stats;
 }
 static String number(double value){return BigDecimal.valueOf(value).setScale(2,java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();}
 static boolean valid(String quality,int mark){if(mark<0||mark>14)return false;return quality.equals("mythic")?mark==14:QUALITIES.get(mark/3).equals(quality);}
 static String colour(String quality){return switch(quality){case "common"->"&f";case "uncommon"->"&a";case "rare"->"&9";case "very_rare"->"&5";case "legendary"->"&6";case "mythic"->"&d";default->throw new IllegalArgumentException("Unknown quality");};}
 static String shade(String quality){return hex(switch(quality){case "common"->"cccccc";case "uncommon"->"a6ffa6";case "rare"->"aaaaff";case "very_rare"->"d580d5";case "legendary"->"ffd580";case "mythic"->"ffa6ff";default->throw new IllegalArgumentException("Unknown quality");});}
 static String hex(String value){var result=new StringBuilder("&x");for(char c:value.toCharArray())result.append('&').append(c);return result.toString();}
 static String label(String value){if(value.equals("vanishing_curse"))return "Curse of Vanishing";var out=new StringBuilder();for(String word:value.split("_")){if(!out.isEmpty())out.append(' ');out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));}return out.toString();}
 static String roman(int level){if(level==0)return "0";if(level<0||level>3999)return Integer.toString(level);StringBuilder result=new StringBuilder();int[] values={1000,900,500,400,100,90,50,40,10,9,5,4,1};String[] symbols={"M","CM","D","CD","C","XC","L","XL","X","IX","V","IV","I"};for(int i=0;i<values.length;i++)while(level>=values[i]){result.append(symbols[i]);level-=values[i];}return result.toString();}
 static ItemLoreCard.Card card(String quality,int mark,String title,Map<String,Integer> actual){
  if(!valid(quality,mark))throw new IllegalArgumentException("Quality/MK mismatch");String colour=colour(quality),shade=shade(quality);var lines=new ArrayList<String>();
  lines.add(colour+"&l"+quality.replace('_',' ').toUpperCase(Locale.ROOT)+" &r&8| "+shade+"&oMK "+roman(mark));
  lines.add("&6◆ &7S1 &8· &7STILLSUIT EQUIPMENT");lines.add("");lines.add("&7&oForged for the long desert.");lines.add("");lines.add(colour+"&lENCHANTMENTS");
  actual.entrySet().stream().sorted(Comparator.<Map.Entry<String,Integer>>comparingInt(e->{int i=ENCHANT_ORDER.indexOf(e.getKey());return i<0?100:i;}).thenComparing(Map.Entry::getKey)).forEach(e->lines.add(colour+label(e.getKey())+"  &r"+shade+"&o"+roman(e.getValue())));
  if(actual.isEmpty())lines.add("&8— none installed");
  return new ItemLoreCard.Card(colour+"&l"+title.replaceAll("[§&][0-9a-fk-orA-FK-OR]", ""),List.copyOf(lines));
 }
}
