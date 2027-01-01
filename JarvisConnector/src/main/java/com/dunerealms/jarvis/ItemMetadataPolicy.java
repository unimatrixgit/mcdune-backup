package com.dunerealms.jarvis;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Shared generated catalogue: metadata is presentation/classification, never issuance authority. */
final class ItemMetadataPolicy {
 static final String VERSION="s1-item-metadata-v1";
 static final List<String> QUALITIES=List.of("common","uncommon","rare","very_rare","legendary","mythic","relic");
 record Grade(String quality,String mark,String itemClass){
  Grade {
   if(!QUALITIES.contains(quality)||!Set.of("resource","equipment","mining-tool","weapon","menu","consumable","flight-equipment","flight-consumable","relic").contains(itemClass))throw new IllegalArgumentException("Invalid item metadata");
   if(quality.equals("relic")||itemClass.equals("relic")){
    if(!quality.equals("relic")||!itemClass.equals("relic")||!mark.equals("infinite"))throw new IllegalArgumentException("Relic mark required");
   }else if(!mark.matches("(?:[0-9]|1[0-4])"))throw new IllegalArgumentException("Invalid item mark");
  }
  String label(){return quality.replace('_',' ').toUpperCase(Locale.ROOT)+" | MK "+(mark.equals("infinite")?"∞":EquipmentLoreStyle.roman(Integer.parseInt(mark)));}
 }
 private record Template(String material,Grade grade){}
 private final Map<String,Grade> materialGrades=new HashMap<>();
 private final Map<String,Grade> nativeGrades=new HashMap<>();
 private final Map<String,Template> templates=new HashMap<>();
 boolean stillsuit(String id,String material){var grade=template(id,material);return grade!=null&&grade.itemClass().equals("equipment")&&material.matches("[A-Z_]+_(HELMET|CHESTPLATE|LEGGINGS|BOOTS)");}
 boolean spiceShovel(String id,String material){var grade=template(id,material);return grade!=null&&id.matches("dr_s1_spice_shovel_mk(?:[1-9]|1[0-4])")&&grade.itemClass().equals("mining-tool")&&material.endsWith("_SHOVEL");}
 boolean previousKitShovel(String material,String quality,String mark,String itemClass,String version){return VERSION.equals(version)&&"mining-tool".equals(itemClass)&&mark!=null&&spiceShovel("dr_s1_spice_shovel_mk"+mark,material)&&Objects.equals(template("dr_s1_spice_shovel_mk"+mark,material).quality(),quality);}
 ItemMetadataPolicy(InputStream input)throws IOException {
  if(input==null)throw new IOException("Item template catalogue missing");
  try(var reader=new InputStreamReader(input,StandardCharsets.UTF_8)){
   var data=JsonParser.parseReader(reader).getAsJsonObject();
   if(!VERSION.equals(data.get("policy").getAsString()))throw new IOException("Item template policy mismatch");
   for(var e:data.getAsJsonObject("nativeRarity").entrySet())nativeGrades.put(e.getKey(),grade(e.getValue().getAsJsonObject(),"resource"));
   if(data.has("materialGrades"))for(var e:data.getAsJsonObject("materialGrades").entrySet())materialGrades.put(e.getKey(),grade(e.getValue().getAsJsonObject(),"resource"));
   for(var e:data.getAsJsonObject("templates").entrySet()){
    var row=e.getValue().getAsJsonObject();
    if(!VERSION.equals(row.get("policy").getAsString()))throw new IOException("Item template policy mismatch");
    templates.put(e.getKey(),new Template(row.get("material").getAsString().toUpperCase(Locale.ROOT),grade(row,"resource")));
   }
  }catch(RuntimeException invalid){throw new IOException("Invalid item template catalogue",invalid);}
  if(nativeGrades.size()!=4)throw new IOException("Four native rarity tiers required");
 }
 private static Grade grade(JsonObject row,String fallback){return new Grade(row.get("quality").getAsString(),row.get("equipmentMark").getAsString(),row.has("itemClass")?row.get("itemClass").getAsString():fallback);}
 Grade materialGrade(String material){return materialGrades.get(material);}
 Grade nativeGrade(String rarity){var grade=nativeGrades.get(rarity);if(grade==null)throw new IllegalArgumentException("Unknown native rarity");return grade;}
 Grade template(String id,String material){var row=templates.get(id);return row!=null&&row.material.equals(material)?row.grade:null;}
}
