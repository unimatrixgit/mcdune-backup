package com.dunerealms.jarvis;

import java.lang.reflect.Method;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

final class FloodgateViewer {
    private static Plugin previous;
    private static Object api;
    private static Method lookup;

    static boolean bedrock(Player player){
        var plugin=Bukkit.getPluginManager().getPlugin("floodgate");
        if(plugin==null||!plugin.isEnabled())return false;
        try{
            if(plugin!=previous){
                var type=plugin.getClass().getClassLoader().loadClass("org.geysermc.floodgate.api.FloodgateApi");
                api=type.getMethod("getInstance").invoke(null);
                lookup=type.getMethod("isFloodgatePlayer",UUID.class);
                previous=plugin;
            }
            return Boolean.TRUE.equals(lookup.invoke(api,player.getUniqueId()));
        }catch(ReflectiveOperationException|LinkageError failure){
            return false;
        }
    }
}
