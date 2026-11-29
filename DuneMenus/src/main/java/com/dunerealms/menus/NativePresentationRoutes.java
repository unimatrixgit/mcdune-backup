package com.dunerealms.menus;
import java.util.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
/** Wrap only presentation entry points; retained Essentials keeps every targeted/financial operation. */
final class NativePresentationRoutes implements AutoCloseable {
 private final Map<PluginCommand,CommandExecutor> originals=new IdentityHashMap<>();
 private final Map<PluginCommand,CommandExecutor> wrappers=new IdentityHashMap<>();
 NativePresentationRoutes(DuneMenusPlugin plugin){
  for(String label:List.of("duneess:duneess","duneess:server","duneess:dune","duneess:exchange")){
   PluginCommand command=plugin.getServer().getPluginCommand(label);
   if(command==null||!command.getPlugin().getName().equals("DuneEss")||originals.containsKey(command))continue;
   CommandExecutor original=command.getExecutor();
   CommandExecutor wrapper=(sender,called,alias,args)->{
    String menu=route(command.getName(),args);
    if(menu!=null&&sender instanceof Player player){plugin.openMenu(player,menu);return true;}
    return original.onCommand(sender,called,alias,args);
   };
   originals.put(command,original);wrappers.put(command,wrapper);command.setExecutor(wrapper);
  }
 }
 static String route(String command,String[] args){
  if(command.equalsIgnoreCase("duneess")&&args.length==1){if(args[0].equalsIgnoreCase("travel"))return "travel";if(args[0].equalsIgnoreCase("menu"))return "hub";if(args[0].equalsIgnoreCase("exchange"))return "exchange";}
  if(command.equalsIgnoreCase("exchange")&&args.length==0)return "exchange";
  if(command.equalsIgnoreCase("server")&&args.length==0)return "travel";
  if(command.equalsIgnoreCase("dune")&&args.length==1&&args[0].equalsIgnoreCase("menu"))return "hub";
  return null;
 }
 public void close(){originals.forEach((command,original)->{if(command.getExecutor()==wrappers.get(command))command.setExecutor(original);});originals.clear();wrappers.clear();}
}
