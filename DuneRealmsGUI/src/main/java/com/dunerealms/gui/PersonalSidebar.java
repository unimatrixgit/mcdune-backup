package com.dunerealms.gui;
import com.google.gson.*;
import java.util.*;
import java.math.BigDecimal;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scoreboard.*;
import org.bukkit.plugin.java.JavaPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
/** Per-player board; never writes a personal balance onto the shared main board. */
final class PersonalSidebar {
 private record View(Scoreboard before,Scoreboard board,Set<String> lines){}
 private final Map<UUID,View> views=new HashMap<>();
 private final NamespacedKey hidden;
 PersonalSidebar(JavaPlugin plugin){hidden=new NamespacedKey(plugin,"scoreboard_hidden");}
 boolean enabled(Player p){return !p.getPersistentDataContainer().has(hidden,PersistentDataType.BYTE);}
 void toggle(Player p){if(enabled(p)){p.getPersistentDataContainer().set(hidden,PersistentDataType.BYTE,(byte)1);hide(p);}else p.getPersistentDataContainer().remove(hidden);}
 void hide(Player p){View view=views.remove(p.getUniqueId());if(view!=null&&p.getScoreboard()==view.board())p.setScoreboard(view.before());}
 void clear(){for(Player p:Bukkit.getOnlinePlayers())hide(p);}
 void update(Player p,JsonObject data,String house){
  if(!enabled(p)){hide(p);return;}
  View view=views.get(p.getUniqueId());
  if(view!=null&&p.getScoreboard()!=view.board()){views.remove(p.getUniqueId());return;}
  if(view==null){Scoreboard old=p.getScoreboard();if(old.getObjective(DisplaySlot.SIDEBAR)!=null)return;
   Scoreboard board=Objects.requireNonNull(Bukkit.getScoreboardManager()).getNewScoreboard();
   // Preserve current name-tag and collision teams while this private board is shown.
   for(Team original:old.getTeams()){Team copy=board.registerNewTeam(original.getName());copy.prefix(original.prefix());copy.suffix(original.suffix());copy.setColor(original.getColor());copy.setAllowFriendlyFire(original.allowFriendlyFire());copy.setCanSeeFriendlyInvisibles(original.canSeeFriendlyInvisibles());for(Team.Option option:Team.Option.values())copy.setOption(option,original.getOption(option));for(String entry:original.getEntries())copy.addEntry(entry);}
   var objective=board.registerNewObjective("dr_personal",Criteria.DUMMY,Component.text("DuneRealms",NamedTextColor.GOLD));objective.setDisplaySlot(DisplaySlot.SIDEBAR);objective.numberFormat(io.papermc.paper.scoreboard.numbers.NumberFormat.blank());
   view=new View(old,board,new HashSet<>());views.put(p.getUniqueId(),view);p.setScoreboard(board);
  }
  List<String> lines=lines(data,house);
  for(String old:view.lines())view.board().resetScores(old);view.lines().clear();Objective objective=view.board().getObjective("dr_personal");
  for(int i=0;i<lines.size();i++){String line=lines.get(i)+"§"+Integer.toHexString(i);objective.getScore(line).setScore(lines.size()-i);view.lines().add(line);}
 }
 static List<String> lines(JsonObject data,String house){
  JsonObject briefing=object(data,"briefing"),personal=object(briefing,"personal"),reputation=object(briefing,"reputation"),bank=object(briefing,"bank");
  JsonObject wars=object(briefing,"wars");
  return List.of("§6Personal level: §f"+value(personal,"level"),"§7XP: §f"+xp(personal),"§6Reputation level: §f"+value(reputation,"level"),"§7Rep XP: §f"+xp(reputation)," ","§6Bank: §f"+amount(bank),"§6House: §f"+clean(house),"§6Clan: §f"+organisation(briefing,"clans"),"§6Company: §f"+organisation(briefing,"companies"),"  ","§7Quest: §f"+clean(string(personal,"quest")),"§7Progress: §f"+progress(personal),"§7POL: §f"+clean(string(reputation,"quest")),"§7Progress: §f"+progress(reputation),"§6Wars Won: §f"+value(wars,"won"),"§6Wars Lost: §f"+value(wars,"lost"));
 }
 private static JsonObject object(JsonObject object,String name){return object!=null&&object.has(name)&&object.get(name).isJsonObject()?object.getAsJsonObject(name):null;}
 private static String string(JsonObject data,String key){return data!=null&&data.has(key)&&!data.get(key).isJsonNull()?data.get(key).getAsString():null;}
 private static String value(JsonObject data,String key){String value=string(data,key);return value==null?"—":value;}
 private static String xp(JsonObject data){String xp=string(data,"xp");if(xp==null)return "—";String next=string(data,"nextXP");return xp+(next==null?"":" / "+next);}
 private static String progress(JsonObject data){if(data==null||string(data,"quest")==null)return "—";if(data.has("questReady")&&data.get("questReady").getAsBoolean())return "Ready to claim";String p=string(data,"questProgress"),t=string(data,"questTarget");return p==null||t==null?"—":p+" / "+t;}
 private static String amount(JsonObject bank){String balance=string(bank,"balance");if(balance==null)return "—";try{return new BigDecimal(balance).setScale(2).toPlainString()+" DM";}catch(NumberFormatException invalid){return "—";}}
 private static String organisation(JsonObject data,String key){if(data==null||!data.has(key)||!data.get(key).isJsonArray())return "—";var names=data.getAsJsonArray(key);if(names.isEmpty())return "—";return clean(names.get(0).getAsString())+(names.size()>1?" (+"+(names.size()-1)+")":"");}
 private static String clean(String value){if(value==null||value.isBlank())return "—";String safe=ChatColor.stripColor(value).replaceAll("[\\p{Cntrl}]","");return safe.length()>28?safe.substring(0,27)+"…":safe;}
}
