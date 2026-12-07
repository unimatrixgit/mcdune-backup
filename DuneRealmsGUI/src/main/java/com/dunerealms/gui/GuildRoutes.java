package com.dunerealms.gui;
import com.google.gson.JsonObject;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
final class GuildRoutes {
 record Route(String house,String world,String name,String sigil){}
 static final List<Route> ALL=List.of(
  new Route("atreides","caladan","Kaladam","pelareth"),
  new Route("harkonnen","giedi_prime","Giedermark","varkesh"),
  new Route("corrino","kaitain","Kaiterhof","orivane"),
  new Route("ordos","sigma_draconis_iv","Sigmadraken IV","nivareth"),
  new Route("fremen","arrakis","Arrakduin","serevan")
 );
 static Route home(String house){return ALL.stream().filter(r->r.house().equals(house)).findFirst().orElse(null);}
 static boolean allowed(String house,String world){Route route=home(house);return route!=null&&route.world().equals(world);}
 /** Open travel: every House may book any trade world. Fare, sanction and bounty are decided centrally by JARVIS. */
 static boolean candidate(String house,String world){return home(house)!=null&&ALL.stream().anyMatch(route->route.world().equals(world));}
 record Offer(String server,String name,boolean available,String reason,long fareMinor,long bountyMinor,boolean reduced){}

 static Map<String,Offer> catalog(JsonObject quote){
  Map<String,Offer> result=new LinkedHashMap<>();
  if(!quote.has("routes")||!quote.get("routes").isJsonArray())return result;
  for(var value:quote.getAsJsonArray("routes")){
   if(!value.isJsonObject())continue;
   var row=value.getAsJsonObject();
   if(!row.has("server")||!row.has("name")||!row.has("available")||!row.has("fareMinor"))continue;
   String server=row.get("server").getAsString();
   if(ALL.stream().noneMatch(route->route.world().equals(server)))continue;
   String reason=row.has("reason")&&!row.get("reason").isJsonNull()?row.get("reason").getAsString():"Passage unavailable";
   result.putIfAbsent(server,new Offer(server,row.get("name").getAsString(),row.get("available").getAsBoolean(),reason,row.get("fareMinor").getAsLong(),
     row.has("bountyMinor")?row.get("bountyMinor").getAsLong():0,
     row.has("reduced")&&row.get("reduced").getAsBoolean()));
  }
  return result;
 }
}
