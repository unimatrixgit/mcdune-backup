package com.example.dunechest;

import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.plugin.Plugin;

final class TekkitPower {
    private Plugin provider;
    private java.lang.reflect.Method draw;

    boolean draw(Block consumer, int ticks) {
        var current = Bukkit.getPluginManager().getPlugin("JarvisTranslator");
        if (current == null || !current.isEnabled()) return false;
        try {
            if (current != provider) {
                draw = current.getClass().getMethod("drawTekkitPower", Block.class, int.class);
                provider = current;
            }
            return Boolean.TRUE.equals(draw.invoke(current, consumer, ticks));
        } catch (ReflectiveOperationException unavailable) {
            return false;
        }
    }
}
