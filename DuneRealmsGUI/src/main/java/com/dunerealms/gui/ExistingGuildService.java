package com.dunerealms.gui;
import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import java.util.*;
import java.util.function.*;
/** Old entry points delegate to current menus, including NPC-dispatched commands. */
final class ExistingGuildService implements AutoCloseable {
 private record Route(PluginCommand command,CommandExecutor original,CommandExecutor wrapper){}
 private final List<Route> routes=new ArrayList<>();
 ExistingGuildService(Consumer<Player> spice,BiConsumer<Player,String> travel,Consumer<Player> exchange,Consumer<Player> quests,Consumer<Player> console,Consumer<Player> bank){
  wrap("duneess:duneess",(p,args)->{if(args.length==0)return false;switch(args[0].toLowerCase(Locale.ROOT)){case "travel"->travel.accept(p,args.length==2?args[1]:null);case "sell"->spice.accept(p);case "exchange"->exchange.accept(p);case "balance","bal","money"->bank.accept(p);default->{return false;}}return true;});
  wrap("duneess:exchange",(p,args)->{exchange.accept(p);return true;});
  wrap("dunecore:dune",(p,args)->{String action=args.length==0?"menu":args[0].toLowerCase(Locale.ROOT);switch(action){case "menu","open","gui","choose","faction","house","menuitem","politics","trust"->console.accept(p);case "kit","kits","quests","quest","elytra"->quests.accept(p);case "sell"->spice.accept(p);case "exchange"->exchange.accept(p);case "travel"->travel.accept(p,args.length==2?args[1]:null);case "balance","bank"->bank.accept(p);default->{return false;}}return true;});
 }
 private void wrap(String label,BiPredicate<Player,String[]> action){var command=Bukkit.getPluginCommand(label);if(command==null)return;var original=command.getExecutor();CommandExecutor wrapper=(sender,cmd,used,args)->sender instanceof Player p&&action.test(p,args)||original.onCommand(sender,cmd,used,args);routes.add(new Route(command,original,wrapper));command.setExecutor(wrapper);}
 @Override public void close(){for(var route:routes)if(route.command.getExecutor()==route.wrapper)route.command.setExecutor(route.original);routes.clear();}
}
