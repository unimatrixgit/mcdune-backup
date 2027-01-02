package com.dunerealms.gui;
import java.util.*;
final class NameplateStyle {
 record Identity(boolean staff,boolean vip,List<String> positions,List<String> clans,List<String> companies,List<String> pols){}
 static String clean(String value){String safe=value==null?"":value.replaceAll("[&§%<>\\p{Cntrl}]","").strip();return safe.substring(0,Math.min(64,safe.length()));}
 static String color(String faction){return switch(faction==null?"":faction){case "atreides"->"&a";case "harkonnen"->"&c";case "corrino"->"&6";case "ordos"->"&e";case "fremen"->"&b";default->"&f";};}
 private static String organisation(List<String> values){var names=values.stream().map(NameplateStyle::clean).filter(s->!s.isBlank()).distinct().toList();return names.isEmpty()?"":names.getFirst()+(names.size()>1?" +"+(names.size()-1):"");}
 static List<String> lines(String name,String faction,String race,Identity identity,double health,double maximum){
  var result=new ArrayList<String>();String color=color(faction);
  result.add((identity!=null&&identity.staff()?"&c&l[STAFF] &r":"")+(identity!=null&&identity.vip()?"&6&l[VIP] &r":"")+color+clean(name));
  if(race!=null&&!race.isBlank())result.add(color+clean(race));
  if(identity!=null){var offices=identity.positions().stream().map(NameplateStyle::clean).filter(s->!s.isBlank()).distinct().toList();if(!offices.isEmpty())result.add("&6"+String.join(" · ",offices));var organisations=new ArrayList<String>();String clan=organisation(identity.clans()),company=organisation(identity.companies()),pol=organisation(identity.pols());if(!clan.isEmpty())organisations.add("&a"+clan);if(!company.isEmpty())organisations.add("&b"+company);if(!pol.isEmpty())organisations.add("&d"+pol);if(!organisations.isEmpty())result.add(String.join(" &8· ",organisations));}
  result.add(hearts(health,maximum));return List.copyOf(result);
 }
 static String hearts(double health,double maximum){double cap=Double.isFinite(maximum)&&maximum>0?maximum/2:0,current=Double.isFinite(health)?Math.max(0,Math.min(cap,health/2)):0;return "&c♥ "+number(current)+"/"+number(cap);}
 private static String number(double value){return value==Math.rint(value)?Long.toString((long)value):String.format(Locale.ROOT,"%.1f",value);}
}
