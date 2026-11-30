package com.dunerealms.jarvis;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ItemMetadataPolicyTest {
 private ItemMetadataPolicy policy()throws Exception{return new ItemMetadataPolicy(getClass().getResourceAsStream("/item-templates.json"));}
 @Test void nativeRaritiesIncreaseWithoutInventingLegendaryVanillaResources()throws Exception{
  var p=policy();int previous=-1;
  for(String rarity:new String[]{"COMMON","UNCOMMON","RARE","EPIC"}){var grade=p.nativeGrade(rarity);int mark=Integer.parseInt(grade.mark());assertTrue(mark>previous);previous=mark;assertFalse(grade.quality().equals("legendary")||grade.quality().equals("mythic")||grade.quality().equals("relic"));}
  assertEquals("common",p.nativeGrade("COMMON").quality());assertEquals("1",p.nativeGrade("COMMON").mark());
 }
 @Test void resourceProcessingHasMatchingMarks()throws Exception{
  var p=policy();
  String[] metals={"COPPER","IRON","GOLD"};
  for(int index=0;index<metals.length;index++){
   var raw=new ItemMetadataPolicy.Grade("uncommon",String.valueOf(3+index),"resource");
   for(String material:new String[]{"RAW_"+metals[index],metals[index]+"_ORE","DEEPSLATE_"+metals[index]+"_ORE"})assertEquals(raw,p.materialGrade(material));
   assertEquals(new ItemMetadataPolicy.Grade("rare",String.valueOf(6+index),"resource"),p.materialGrade(metals[index]+"_INGOT"));
  }
  for(String material:new String[]{"COAL","COAL_ORE","DEEPSLATE_COAL_ORE","CHARCOAL","STONE"})assertEquals(new ItemMetadataPolicy.Grade("uncommon","3","resource"),p.materialGrade(material));
  assertEquals(new ItemMetadataPolicy.Grade("very_rare","9","resource"),p.materialGrade("ANCIENT_DEBRIS"));
  assertEquals(new ItemMetadataPolicy.Grade("very_rare","10","resource"),p.materialGrade("NETHERITE_SCRAP"));
  assertEquals(new ItemMetadataPolicy.Grade("legendary","14","resource"),p.materialGrade("NETHERITE_INGOT"));
  assertNull(p.materialGrade("DIAMOND_SWORD"));assertEquals("3",p.materialGrade("BONE").mark());
 }
 @Test void compactedResourcesAdvanceOneMarkAndCrossQualityBoundaries()throws Exception{
  var p=policy();
  String[][] pairs={{"COPPER_INGOT","COPPER_BLOCK"},{"IRON_INGOT","IRON_BLOCK"},{"GOLD_INGOT","GOLD_BLOCK"},{"LAPIS_LAZULI","LAPIS_BLOCK"},{"REDSTONE","REDSTONE_BLOCK"},{"EMERALD","EMERALD_BLOCK"},{"DIAMOND","DIAMOND_BLOCK"},{"COAL","COAL_BLOCK"},{"NETHERITE_INGOT","NETHERITE_BLOCK"}};
  String[] qualities={"common","uncommon","rare","very_rare","legendary"};
  for(var pair:pairs){int mark=Math.min(14,Integer.parseInt(p.materialGrade(pair[0]).mark())+1);assertEquals(new ItemMetadataPolicy.Grade(qualities[mark/3],String.valueOf(mark),"resource"),p.materialGrade(pair[1]));}
  // A named pet memorial remains distinct from the ordinary skeleton drop.
  assertEquals("uncommon",p.materialGrade("BONE").quality());
 }
 @Test void workstationsAndRedstoneHaveTheirAssignedMarks()throws Exception{
  var p=policy();
  for(String material:new String[]{"BLAST_FURNACE","SMOKER","CARTOGRAPHY_TABLE","BREWING_STAND","COMPOSTER","BARREL","FLETCHING_TABLE","CAULDRON","LECTERN","STONECUTTER","LOOM","SMITHING_TABLE","GRINDSTONE"})assertEquals(new ItemMetadataPolicy.Grade("common","2","resource"),p.materialGrade(material));
  for(String material:new String[]{"REDSTONE","REDSTONE_ORE","PISTON","HOPPER","RAIL","REPEATER","WAXED_OXIDIZED_COPPER_BULB"})assertEquals(new ItemMetadataPolicy.Grade("uncommon","3","resource"),p.materialGrade(material));
 }
 @Test void vanillaExamplesCoverEveryMark()throws Exception{
  var p=policy();String[] items={"DIRT",null,"STONECUTTER","REDSTONE","RAW_IRON","RAW_GOLD","COPPER_INGOT","IRON_INGOT","GOLD_INGOT","ANCIENT_DEBRIS","NETHERITE_SCRAP","ENCHANTED_GOLDEN_APPLE","NETHERITE_PICKAXE","NETHERITE_HELMET","NETHERITE_INGOT"};
  for(int mark=0;mark<=14;mark++)assertEquals(String.valueOf(mark),mark==1?p.nativeGrade("COMMON").mark():p.materialGrade(items[mark]).mark());
 }
 @Test void customIdentityRequiresTheMatchingNativeMaterial()throws Exception{
  var p=policy();assertEquals("uncommon",p.template("dr_imperial_codex","PAPER").quality());
  assertNull(p.template("dr_imperial_codex","COAL"));assertNull(p.template("unregistered","COMPASS"));
  assertEquals("2",p.template("refined_spice","ORANGE_DYE").mark());
  assertEquals("rare",p.template("refined_spice","ORANGE_DYE").quality());
  assertEquals("1",p.template("spice","ORANGE_DYE").mark());
 }
 @Test void miningAndFlightTemplatesRetainTheirOwnGrades()throws Exception{
  var p=policy();assertEquals("uncommon",p.template("dr_s1_spice_shovel_mk1","WOODEN_SHOVEL").quality());
  assertNull(p.template("dr_s1_spice_shovel_mk1","NETHERITE_SHOVEL"));
  assertNull(p.template("dr_s1_trident_mk1","TRIDENT"));assertEquals("7",p.template("dr_s1_trident_mk7","TRIDENT").mark());
  assertEquals("mythic",p.template("dr_s1_elytra_merged","NETHERITE_CHESTPLATE").quality());
 }
 @Test void relicMarkCannotEnterTheOrdinaryUpgradeRange(){
  assertEquals("RELIC | MK ∞",new ItemMetadataPolicy.Grade("relic","infinite","relic").label());
  assertThrows(IllegalArgumentException.class,()->new ItemMetadataPolicy.Grade("relic","14","relic"));
  assertThrows(IllegalArgumentException.class,()->new ItemMetadataPolicy.Grade("common","infinite","resource"));
  assertThrows(IllegalArgumentException.class,()->new ItemMetadataPolicy.Grade("common","15","resource"));
 }
 @Test void issuedKitShovelsCanHarvestAcrossTheWholeProgressionWithoutPromotingVanillaTools()throws Exception{
  var p=policy();var catalogue=com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(getClass().getResourceAsStream("/item-templates.json"))).getAsJsonObject().getAsJsonObject("templates");
  for(int mark=1;mark<=14;mark++){
   String id="dr_s1_spice_shovel_mk"+mark;var row=catalogue.getAsJsonObject(id);String material=row.get("material").getAsString().toUpperCase(java.util.Locale.ROOT);var grade=p.template(id,material);
   assertTrue(p.spiceShovel(id,material));assertTrue(p.previousKitShovel(material,grade.quality(),String.valueOf(mark),"mining-tool",ItemMetadataPolicy.VERSION));
   assertFalse(p.previousKitShovel(material,grade.quality(),String.valueOf(mark),"resource",ItemMetadataPolicy.VERSION));assertFalse(p.spiceShovel(id,"WOODEN_SWORD"));
  }
  assertFalse(p.spiceShovel("unregistered","NETHERITE_SHOVEL"));assertFalse(p.previousKitShovel("NETHERITE_SHOVEL","common","1","resource",ItemMetadataPolicy.VERSION));
 }
 @Test void onlyRegisteredMatchingKitArmorBecomesAStillsuit()throws Exception{
  var p=policy();assertTrue(p.stillsuit("dr_s1_legendary_mk14_helmet","NETHERITE_HELMET"));
  assertFalse(p.stillsuit("unregistered","NETHERITE_HELMET"));assertFalse(p.stillsuit("dr_s1_legendary_mk14_helmet","DIAMOND_HELMET"));assertFalse(p.stillsuit("spice","ORANGE_DYE"));
 }
}
