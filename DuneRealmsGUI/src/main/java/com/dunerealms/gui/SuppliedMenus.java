package com.dunerealms.gui;
import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
/** Presentation bridge only. Native NPC/service actions remain owned by their original backend. */
final class SuppliedMenus {
 private SuppliedMenus(){}
 static boolean open(Player p,String id){return call("openMenu",new Class<?>[]{Player.class,String.class},p,id);}
 static boolean command(Player p,String command,String[] args){
  String id=route(command,args);
  return id!=null&&open(p,id);
 }
 static String route(String command,String[] args){
  if(command.equals("company") && args.length==1 && "home".equalsIgnoreCase(args[0]))return null;
  return switch(command){case "exchange","spice","clan","company","house","mentat"->command;case "polgui"->"politics";case "warmuster"->"war";case "guildtravel"->args.length==0?"travel":null;case "drgui"->args.length==0?"hub":args.length==1?switch(args[0].toLowerCase(Locale.ROOT)){case "quests"->"missions";case "hub","travel","exchange","clan","company","missions","spice","war","politics","house","equipment","bank","atm","withdraw","lore","cookbook","mentat"->args[0].toLowerCase(Locale.ROOT);default->null;}:null;default->null;};
 }
 static boolean service(Player p,String title,String description,Inventory inventory,Map<Integer,Runnable> actions,GuiSession supplied){
  GuiSession gate=supplied==null?new GuiSession(p.getUniqueId()):supplied;
  Map<Integer,Runnable> guarded=new HashMap<>();actions.forEach((slot,action)->guarded.put(slot,()->{if(gate.claim(p.getUniqueId()))action.run();}));
  return call("presentService",new Class<?>[]{Player.class,String.class,String.class,String.class,Inventory.class,Map.class},p,section(title),title,description,inventory,guarded);
 }
 static String section(String title){String t=title.toLowerCase(Locale.ROOT);if(t.contains("war")||t.contains("muster"))return "war";if(t.contains("quest")||t.contains("mission")||t.startsWith("npc "))return "missions";if(t.contains("exchange"))return "exchange";if(t.contains("spice"))return "spice";if(t.contains("guild")||t.contains("travel"))return "travel";if(t.contains("clan"))return "clan";if(t.contains("company"))return "company";if(t.contains("politic"))return "politics";if(t.contains("house")||t.contains("mentat"))return "house";return "hub";}
 private static boolean call(String method,Class<?>[] types,Object...args){var plugin=Bukkit.getPluginManager().getPlugin("DuneMenus");if(plugin==null||!plugin.isEnabled())return false;try{plugin.getClass().getMethod(method,types).invoke(plugin,args);return true;}catch(ReflectiveOperationException failure){plugin.getLogger().warning("Menu bridge failed: "+failure.getClass().getSimpleName());return false;}}
}
