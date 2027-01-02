package com.example.dunechest;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.inventory.ItemStack;

/** Grade newly made drops before checking stack compatibility or consuming inputs. */
final class MachineOutput {
    private MachineOutput() {}

    static boolean mark(ItemStack item, World world) {
        var grader = Bukkit.getPluginManager().getPlugin("JarvisTranslator");
        if (grader == null || !grader.isEnabled()) return false;
        try {
            grader.getClass().getMethod("markCreatedItem", ItemStack.class, World.class)
                .invoke(grader, item, world);
            return true;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot grade machine output", e);
        }
    }
}
