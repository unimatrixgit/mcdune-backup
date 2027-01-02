package com.dunerealms.jarvis;

import com.google.gson.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;

/** Builds a temporary tooltip specimen, never a deliverable inventory item. */
final class ItemDesignPreview {
 private final ItemMetadataPolicy policy;
 private final ItemCardArt cardArt;
 ItemDesignPreview(ItemMetadataPolicy policy,ItemCardArt cardArt){this.policy=policy;this.cardArt=cardArt;}
 ItemStack build(Player player,JsonObject response,boolean panels,boolean banners){
  if(!Bukkit.isPrimaryThread()||!response.get("ok").getAsBoolean()||response.get("schema").getAsInt()!=1||!player.getUniqueId().toString().equals(response.get("playerUuid").getAsString())||!"draft".equals(response.get("state").getAsString()))throw new IllegalArgumentException("Invalid saved item preview");
  var item=render(response,panels,false,false);
  if(!panels||!banners)return item;
  var meta=item.getItemMeta();
  var design=response.getAsJsonObject("design");
  var quality=design.get("quality").getAsString();
  var lore=new ArrayList<>(Objects.requireNonNull(meta.lore()));
  lore.addFirst(Component.text(design.get("name").getAsString(),TextColor.color(0xe5b95e))
   .decorate(TextDecoration.BOLD).decoration(TextDecoration.ITALIC,false));
  var model=meta.getItemModel();
  // This preview is private and non-withdrawable. Issued inventory items retain normal names.
  meta.displayName(cardArt.banner(design.get("templateId").getAsString(),model==null?null:model.toString(),
   item.getType().getKey().getKey(),quality));
  meta.lore(lore);
  item.setItemMeta(meta);
  return item;
 }
 /** Called only by the console-only, centrally signed published-kit delivery. */
 ItemStack issue(JsonObject definition,boolean panels){
  if(!Bukkit.isPrimaryThread())throw new IllegalStateException("Build items on the server thread");
  var item=render(definition,panels,true,false);
  if("dr_s1_elytra_merged".equals(definition.getAsJsonObject("design").get("templateId").getAsString())
      &&item.getType()==Material.NETHERITE_CHESTPLATE){
   var meta=item.getItemMeta();var data=meta.getPersistentDataContainer();
   if(meta.isGlider()&&!data.has(new NamespacedKey("dunerealms","preview_only"))
       &&"dr_s1_elytra_merged".equals(data.get(new NamespacedKey("executableitems","ei-id"),PersistentDataType.STRING))){
    data.set(new NamespacedKey("dunerealms","item"),PersistentDataType.STRING,"stillsuit");
    item.setItemMeta(meta);
   }
  }
  ItemOrigin.created(item);return item;
 }
 ItemStack issueFromHQ(JsonObject definition){if(!Bukkit.isPrimaryThread())throw new IllegalStateException("Build items on the server thread");var item=render(definition,true,true,true);ItemOrigin.created(item,"jarvis-hq");return item;}
 private ItemStack render(JsonObject response,boolean panels,boolean issued,boolean headquarters){
  var design=response.getAsJsonObject("design");var template=response.getAsJsonObject("template");
  String id=design.get("templateId").getAsString(),materialName=template.get("material").getAsString().toUpperCase(Locale.ROOT);
  var grade=policy.template(id,materialName);
  if(grade==null||!grade.quality().equals(design.get("quality").getAsString())||!grade.mark().equals(design.get("equipmentMark").getAsString())||!grade.itemClass().equals(design.get("itemClass").getAsString()))throw new IllegalArgumentException("Item template changed. Refresh the website editor.");
  Material material=Material.matchMaterial(materialName);if(material==null||!material.isItem())throw new IllegalArgumentException("This world's Minecraft version does not support the selected material.");
  int quality=EquipmentLoreStyle.QUALITIES.indexOf(grade.quality());if(quality<0)throw new IllegalArgumentException("Unsupported preview quality");
  var item=new ItemStack(material);var meta=item.getItemMeta();
  if(!design.get("trim").isJsonNull()){
   if(!(meta instanceof org.bukkit.inventory.meta.ArmorMeta armor))throw new IllegalArgumentException("This material cannot use armour trim");
   var trim=design.getAsJsonObject("trim");var pattern=Registry.TRIM_PATTERN.get(NamespacedKey.minecraft(trim.get("pattern").getAsString()));var trimMaterial=Registry.TRIM_MATERIAL.get(NamespacedKey.minecraft(trim.get("material").getAsString()));if(pattern==null||trimMaterial==null)throw new IllegalArgumentException("This world does not support the selected trim");armor.setTrim(new org.bukkit.inventory.meta.trim.ArmorTrim(trimMaterial,pattern));
  }
  if(panels&&id.startsWith("dr_s1_")&&grade.itemClass().equals("equipment")&&materialName.startsWith("NETHERITE_"))meta.setItemModel(new NamespacedKey("dunerealms","equipment/"+grade.quality()+"_mk"+grade.mark()+"_"+materialName.substring(10).toLowerCase(Locale.ROOT)));
  if(panels&&id.equals("refined_spice"))meta.setItemModel(new NamespacedKey("dunerealms","spice_refined"));
  if(panels&&id.equals("dr_imperial_codex"))meta.setItemModel(new NamespacedKey("dunerealms","imperial_codex"));
  var bounds=template.getAsJsonObject("enchantments");var enchantments=design.getAsJsonObject("enchantments");
  boolean silkTool=grade.itemClass().equals("mining-tool")&&id.matches("dr_s1_(spice_shovel|pickaxe|axe|hoe)_mk(?:[1-9]|1[0-4])")&&materialName.matches("(WOODEN|STONE|COPPER|IRON|GOLDEN|DIAMOND|NETHERITE)_(PICKAXE|AXE|SHOVEL|HOE)");
  var expected=new HashSet<>(bounds.keySet());var supplied=new HashSet<>(enchantments.keySet());
  if(silkTool){expected.remove("silk_touch");supplied.remove("silk_touch");}
  if(!supplied.equals(expected)||enchantments.has("silk_touch")&&(!silkTool||!bounds.has("silk_touch")))throw new IllegalArgumentException("Invalid enchantment profile");
  boolean withSilk=silkTool&&enchantments.has("silk_touch")&&enchantments.get("silk_touch").getAsInt()>0;
  if(withSilk&&enchantments.has("fortune")&&enchantments.get("fortune").getAsInt()>0)throw new IllegalArgumentException("Silk Touch and Fortune cannot be combined");
  boolean fishingRod=material==Material.FISHING_ROD&&id.matches("dr_s1_fishing_rod_mk(?:[1-9]|1[0-4])");
  Map<String,Integer> rodCaps=fishingRod?Map.of("luck_of_the_sea",3,"lure",3,"unbreaking",3,"mending",1,"vanishing_curse",1):Map.of();
  if(fishingRod&&!enchantments.keySet().equals(rodCaps.keySet()))throw new IllegalArgumentException("Invalid fishing rod enchantment profile");
  var actual=new TreeMap<String,Integer>();for(var entry:enchantments.entrySet()){
   var bound=bounds.getAsJsonObject(entry.getKey());int value=entry.getValue().getAsInt();if(value<bound.get("min").getAsInt()||value>bound.get("max").getAsInt()||value>255)throw new IllegalArgumentException("Enchantment is outside the saved item limits");
   if(fishingRod){
    if(value<0||value>rodCaps.get(entry.getKey())||entry.getValue().getAsBigDecimal().compareTo(java.math.BigDecimal.valueOf(value))!=0)throw new IllegalArgumentException("Invalid fishing rod enchantment level");
    if(value==0)continue;
   }
   boolean silk=entry.getKey().equals("silk_touch");
   if(silkTool&&(silk||entry.getKey().equals("fortune"))){
    if(value<0||silk&&value>1||entry.getValue().getAsBigDecimal().compareTo(java.math.BigDecimal.valueOf(value))!=0)throw new IllegalArgumentException("Invalid mining enchantment level");
    if(value==0){if(!silk&&!withSilk)throw new IllegalArgumentException("Fortune can only be omitted with Silk Touch");continue;}
   }
   var enchantment=Registry.ENCHANTMENT.get(NamespacedKey.minecraft(entry.getKey()));if(enchantment==null||silk&&!enchantment.canEnchantItem(item))throw new IllegalArgumentException("Unsupported enchantment");meta.addEnchant(enchantment,value,true);actual.put(entry.getKey(),value);
  }
  var data=meta.getPersistentDataContainer();
  if(grade.itemClass().equals("flight-equipment"))data.set(new NamespacedKey("executableitems","ei-id"),PersistentDataType.STRING,id);
  if(id.equals("dr_s1_elytra_merged")&&material==Material.NETHERITE_CHESTPLATE)meta.setGlider(true);
  if(!issued)data.set(new NamespacedKey("dunerealms","preview_only"),PersistentDataType.BYTE,(byte)1);
  else {
   data.set(new NamespacedKey("dunerealms","quality"),PersistentDataType.STRING,grade.quality());data.set(new NamespacedKey("dunerealms","equipment_mark"),PersistentDataType.STRING,grade.mark());data.set(new NamespacedKey("dunerealms","item_class"),PersistentDataType.STRING,grade.itemClass());data.set(new NamespacedKey("dunerealms","metadata_policy"),PersistentDataType.STRING,ItemMetadataPolicy.VERSION);
   if(!meta.isGlider() && policy.stillsuit(id,materialName))data.set(new NamespacedKey("dunerealms","item"),PersistentDataType.STRING,"stillsuit");
   boolean supplies=grade.itemClass().equals("resource") && (
       id.equals("guild_starter_iv_bread") && materialName.equals("BREAD")
       || id.equals("guild_starter_iv_torch") && materialName.equals("TORCH"));
   boolean rocket=material==Material.FIREWORK_ROCKET&&Set.of("dr_s1_spice_rocket_mk1","dr_s1_refined_rocket_mk2","dr_s1_polluted_rocket_mk3").contains(id);
   boolean upgrade=material==Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE&&grade.itemClass().equals("resource")&&Set.of("dr_mark_upgrade","dr_quality_upgrade").contains(id);
   if(!Set.of("equipment","weapon","mining-tool","flight-equipment").contains(grade.itemClass())&&!rocket&&!upgrade&&!supplies)throw new IllegalArgumentException("This kit entry needs its native consumable adapter");
   if(upgrade)data.set(new NamespacedKey("executableitems","ei-id"),PersistentDataType.STRING,id);
   if(rocket)((org.bukkit.inventory.meta.FireworkMeta)meta).setPower(id.equals("dr_s1_polluted_rocket_mk3")?4:id.equals("dr_s1_refined_rocket_mk2")?2:1);
   if(policy.spiceShovel(id,materialName))data.set(new NamespacedKey("dunerealms","item"),PersistentDataType.STRING,"shovel");
   if(id.matches("dr_s1_.*_(helmet|chestplate|leggings|boots)"))data.set(new NamespacedKey("executableitems","ei-id"),PersistentDataType.STRING,id);
  }
  item.setItemMeta(meta);
  String colour=EquipmentLoreStyle.colour(grade.quality()),shade=EquipmentLoreStyle.shade(grade.quality());
  meta=item.getItemMeta();meta.displayName(line(quality,0,colour+"&l"+design.get("name").getAsString(),panels));var lore=new ArrayList<Component>();lore.add(Component.empty());
  lore.add(line(quality,1,colour+"&l"+grade.quality().replace('_',' ').toUpperCase(Locale.ROOT)+" &r&8| "+shade+"&oMK "+EquipmentLoreStyle.roman(Integer.parseInt(grade.mark())),panels));
  lore.add(LorePanels.LEGACY.deserialize(issued?"&8S1 | "+(grade.itemClass().equals("equipment")?"STILLSUIT EQUIPMENT":grade.itemClass().toUpperCase(Locale.ROOT)):"&8S1 | Item design preview"));lore.add(Component.empty());
  var story=design.getAsJsonArray("lore");if(story.size()>6)throw new IllegalArgumentException("Too many lore lines");for(var entry:story){var row=entry.getAsJsonObject();String text=row.get("text").getAsString(),hex=row.get("color").getAsString();if(text.length()>120||!hex.matches("#[0-9a-fA-F]{6}"))throw new IllegalArgumentException("Invalid lore line");lore.add(Component.text(text,TextColor.fromHexString(hex)).decoration(TextDecoration.BOLD,row.get("bold").getAsBoolean()).decoration(TextDecoration.ITALIC,row.get("italic").getAsBoolean()));}
  if(!issued){
   lore.add(Component.empty());
   lore.add(LorePanels.LEGACY.deserialize(EquipmentLoreStyle.hex("e5b95e")+"DETAILS").decoration(TextDecoration.ITALIC,false));
   lore.add(Component.text("Grade — MK "+EquipmentLoreStyle.roman(Integer.parseInt(grade.mark()))+" · "+grade.quality().replace('_',' '),TextColor.color(0xeae3cc)).decoration(TextDecoration.ITALIC,false));
   if(meta instanceof org.bukkit.inventory.meta.Damageable damageable){
    int maximum=damageable.hasMaxDamage()?damageable.getMaxDamage():material.getMaxDurability();
    if(maximum>0){
     String durability=Math.max(0,maximum-damageable.getDamage())+" / "+maximum;
     lore.add(Component.text("Durability — "+durability,TextColor.color(0xeae3cc)).decoration(TextDecoration.ITALIC,false));
     ItemLoreCard.durabilityBar(durability).ifPresent(bar->lore.add(LorePanels.LEGACY.deserialize(bar).decoration(TextDecoration.ITALIC,false)));
    }
   }
  }
  lore.add(Component.empty());lore.add(line(quality,2,colour+"&lENCHANTMENTS",panels));var rows=new ArrayList<String>();actual.forEach((key,value)->rows.add(colour+EquipmentLoreStyle.label(key)+"  &r"+shade+"&o"+EquipmentLoreStyle.roman(value)));if(rows.isEmpty())rows.add("&8None");for(int i=0;i<rows.size();i++)lore.add(line(quality,i==rows.size()-1?4:3,rows.get(i),panels));
  lore.add(Component.empty());var stats=EquipmentLoreStyle.stats(item);lore.add(line(quality,5,EquipmentLoreStyle.hex("78c6b0")+"&lSTATS",panels));for(int i=0;i<stats.size();i++)lore.add(line(quality,i==stats.size()-1?7:6,stats.get(i),panels));
  lore.add(Component.empty());lore.add(LorePanels.LEGACY.deserialize(headquarters?"&8J.A.R.V.I.S. HQ":issued?"&8J.A.R.V.I.S. | Published kit":"&8PREVIEW · NOT AN ISSUED ITEM"));meta.lore(lore);meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES,ItemFlag.HIDE_ENCHANTS);if(panels)meta.setTooltipStyle(new NamespacedKey("dunerealms","quality/"+grade.quality()));item.setItemMeta(meta);return item;
 }
 private Component line(int quality,int kind,String text,boolean panels){return panels?LorePanels.row(quality,kind,text):LorePanels.LEGACY.deserialize(text).decoration(TextDecoration.ITALIC,false);}
}
