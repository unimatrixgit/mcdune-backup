package com.dunerealms.jarvis;

import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.plugin.java.JavaPlugin;

final class WingedStillsuitRepair {
    static void start(JavaPlugin plugin,ExchangeInventory inventory){
        var command=plugin.getCommand("repairwingedstillsuit");
        if(command==null)return;
        command.setExecutor((sender,ignored,label,args)->{
            if(!(sender instanceof ConsoleCommandSender))return true;
            if(args.length!=3||!args[2].matches("[a-f0-9]{64}"))return false;
            try{
                var player=Bukkit.getPlayer(UUID.fromString(args[0]));
                if(player!=null&&inventory.restoreWingedStillsuit(player,UUID.fromString(args[1]),args[2])){
                    plugin.getLogger().info("Winged stillsuit repair verified for player "+player.getUniqueId()
                        +" using merge receipt "+args[1]);
                }else sender.sendMessage("No matching equipped winged item was repaired.");
            }catch(Exception failure){
                sender.sendMessage("The owned-inventory repair could not be completed.");
                plugin.getLogger().warning("Winged stillsuit repair rejected: "+failure.getClass().getSimpleName());
            }
            return true;
        });
    }
}
