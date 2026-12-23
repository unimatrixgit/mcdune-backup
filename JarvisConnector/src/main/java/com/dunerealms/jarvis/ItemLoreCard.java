package com.dunerealms.jarvis;
import java.util.*;

/** Presentation only: a lore card never grants the authority printed on it. */
public final class ItemLoreCard {
 public enum Kind {
  MENU("IMPERIAL CODEX",List.of("Service","Access")),
  EQUIPMENT("EQUIPMENT",List.of("House","Grade","Slot","Durability","Effect")),
  KIT("EQUIPMENT SEAL",List.of("House","Grade","Contents","State")),
  COMPONENT("CRAFTING COMPONENT",List.of("Grade","Recipe","Quantity")),
  CONSUMABLE("CONSUMABLE",List.of("Class","Consume","Effects","Duration")),
  TICKET("GUILD PASSAGE",List.of("Route","Departure","Valid until","State")),
  CASH("DUNEMARK CURRENCY",List.of("Value","Issuer","State")),
  RIHLA("RIHLA TRANSFER",List.of("Recipient","Amount","State")),
  DEED("REGISTERED DEED",List.of("Organisation","Office","Holder","Term","State")),
  QUEST("MISSION INSTRUMENT",List.of("Objective","Progress","Reward","State"));
  final String label;final List<String> fields;
  Kind(String label,List<String> fields){this.label=label;this.fields=fields;}
 }
 private static final String SAND="&x&e&a&e&3&c&c",SPICE="&x&e&5&b&9&5&e",MUTED="&x&b&7&c&8&b&7",LIGHT="&x&f&2&d&5&9&3",RAIL=SPICE+"▎ ";
 public record Card(String name,List<String> lore){}
 public static Card render(Kind kind,String title,String story,Map<String,String> facts,String action,String reference){
  Objects.requireNonNull(kind);Objects.requireNonNull(facts);
  if(facts.keySet().stream().anyMatch(k->!kind.fields.contains(k)))throw new IllegalArgumentException("Unknown lore field");
  // Imperial Arrakis style: framed gold title, section header, gold rail down the data rows.
  var lines=new ArrayList<String>();
  lines.add("&8╶────────────────────────╴");lines.add(SPICE+"◆━◆ &l"+kind.label+" "+SPICE+"◆━◆");lines.add("&8╶────────────────────────╴");
  if(story!=null&&!story.isBlank()){wrap(story).forEach(s->lines.add(RAIL+MUTED+"&o"+s));lines.add("");}
  boolean opened=false;
  for(String field:kind.fields){if(field.equals("Slot"))continue; // still accepted from HQ payloads, never shown
   String value=facts.get(field);if(value==null||value.isBlank())continue;
   if(!opened){lines.add("&8── "+SPICE+"DETAILS &8──");opened=true;}
   var chunks=wrap(value);lines.add(RAIL+SAND+field+" &8— "+LIGHT+chunks.getFirst());
   for(String tail:chunks.subList(1,chunks.size()))lines.add(RAIL+"&f  "+tail);
   if(field.equals("Durability"))durabilityBar(value).ifPresent(lines::add);}
  if(action!=null&&!action.isBlank()){lines.add("");wrap(action).forEach(s->lines.add(SPICE+"▸ "+LIGHT+"&o"+s));}
  if(reference!=null&&!reference.isBlank()){lines.add("");lines.add("&8◆ J.A.R.V.I.S. · "+clean(reference).substring(0,Math.min(12,clean(reference).length())));}
  lines.add("&8╶───────── &6◆ &8─────────╴");
  return new Card(SPICE+"&l"+clean(title),List.copyOf(lines));
 }
 /** "50 / 100" becomes a 16-segment bar: sand when healthy, orange when worn, red when nearly broken. */
 static Optional<String> durabilityBar(String value){
  var m=java.util.regex.Pattern.compile("^\\s*(\\d{1,6})\\s*/\\s*(\\d{1,6})\\s*$").matcher(clean(value));
  if(!m.matches()||Integer.parseInt(m.group(2))==0)return Optional.empty();
  double ratio=Math.min(1.0,Integer.parseInt(m.group(1))/(double)Integer.parseInt(m.group(2)));int filled=(int)Math.round(ratio*16);
  String colour=ratio>.5?SAND:ratio>.2?SPICE:"&c";
  return Optional.of(RAIL+"  "+colour+"▰".repeat(filled)+"&8"+"▱".repeat(16-filled));
 }
 private static String clean(String value){if(value==null)return "";return value.replaceAll("[§&][0-9a-fk-orA-FK-OR]","").replaceAll("[\\p{Cntrl}]"," ").strip();}
 private static List<String> wrap(String value){String text=clean(value);if(text.length()>320)throw new IllegalArgumentException("Lore field too long");var lines=new ArrayList<String>();while(text.length()>32){int cut=text.lastIndexOf(' ',32);if(cut<8)cut=32;lines.add(text.substring(0,cut));text=text.substring(cut).stripLeading();}if(!text.isEmpty())lines.add(text);if(lines.isEmpty())lines.add("");return lines;}
 private ItemLoreCard(){}
}
