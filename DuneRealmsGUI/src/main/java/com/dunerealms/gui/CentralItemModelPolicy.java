package com.dunerealms.gui;
import java.util.*;
import java.util.regex.Pattern;
/** Selects visual asset IDs from existing authoritative metadata; never changes grades. */
final class CentralItemModelPolicy {
 private static final List<String> GRADES=List.of("common","uncommon","rare","very_rare","legendary");
 private static final Set<String> TYPES=Set.of("sword","pickaxe","axe","shovel","hoe","bow","crossbow","mace","trident","helmet","chestplate","leggings","boots","elytra");
 private static final Pattern EQUIPMENT=Pattern.compile("dr_s1_(common|uncommon|rare|very_rare|legendary|mythic)_mk([0-9]+)_(sword|pickaxe|axe|shovel|hoe|bow|crossbow|mace|trident|helmet|chestplate|leggings|boots|elytra)");
 private static final Map<String,String> EXTRAS=Map.ofEntries(
  Map.entry("spice","spice_common"),Map.entry("refined_spice","spice_refined"),Map.entry("smuggled_spice","spice_smuggled"),Map.entry("refined_smuggled_spice","spice_refined_smuggled"),Map.entry("polluted_refined_smuggled_spice","spice_polluted_refined_smuggled"),Map.entry("spice_refined_smuggled","spice_refined_smuggled"),
  Map.entry("spice_block","spice_block"),Map.entry("smuggled_spice_block","smuggled_spice_block"),Map.entry("contaminated_spice_block","contaminated_spice_block"),
  Map.entry("jerboa_water_vial","water_vial"),Map.entry("smugglers_water_vial","smugglers_water_vial"),Map.entry("dr_imperial_codex","imperial_codex"),
  Map.entry("spice_common","spice_common"),Map.entry("spice_dense","spice_dense"),Map.entry("spice_refined","spice_refined"),Map.entry("spice_smuggled","spice_smuggled"),Map.entry("water_vial","water_vial"),Map.entry("imperial_codex","imperial_codex"));
 static String resolve(String material,String existing,String quality,String mark,String nativeId){
  if(existing!=null&&!existing.startsWith("dunerealms:"))return existing;
  String extra=nativeId==null?null:EXTRAS.get(nativeId);
  if(extra!=null&&(existing==null||existing.startsWith("dunerealms:ecology/")||existing.equals("dunerealms:"+extra)))return "dunerealms:"+extra;
  if(existing!=null&&!existing.startsWith("dunerealms:equipment/")&&!existing.startsWith("dunerealms:planets/"))return existing;
  String lower=material.toLowerCase(Locale.ROOT),type=TYPES.stream().filter(t->lower.equals(t)||lower.endsWith("_"+t)).findFirst().orElse(null);
  var match=EQUIPMENT.matcher(nativeId==null?"":nativeId);
  if(match.matches()&&match.group(3).equals(type)){quality=match.group(1);mark=match.group(2);}
  int number=-1;try{number=Integer.parseInt(mark);}catch(RuntimeException ignored){}
  if(type!=null&&number>=0&&number<=14&&(("mythic".equals(quality)&&number==14)||GRADES.get(number/3).equals(quality)))return "dunerealms:equipment/"+quality+"_mk"+number+"_"+type;
  // Old per-world block item models no longer exist in a single network pack. Keep original item/material/PDC.
  return existing!=null&&existing.startsWith("dunerealms:planets/")?null:existing;
 }
}
