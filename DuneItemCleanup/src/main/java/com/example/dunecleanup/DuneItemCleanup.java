package com.example.dunecleanup;

import java.util.Set;
import net.kyori.adventure.text.Component;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.plugin.java.JavaPlugin;

public final class DuneItemCleanup extends JavaPlugin {
    private Set<String> worlds;
    private long minimumAge;
    private boolean preserveNamedItems;

    @Override public void onEnable() {
        saveDefaultConfig();
        if (!getConfig().getBoolean("enabled")) return;
        worlds = Set.copyOf(getConfig().getStringList("worlds"));
        long interval = Math.max(60, getConfig().getInt("interval-seconds", 900));
        long warning = Math.clamp(getConfig().getInt("warning-seconds", 30), 0, interval - 1);
        minimumAge = Math.max(1, getConfig().getInt("minimum-age-seconds", 120)) * 20L;
        preserveNamedItems = getConfig().getBoolean("preserve-named-items", true);
        if (worlds.isEmpty()) return;
        if (warning > 0) getServer().getScheduler().runTaskTimer(this,
            () -> forEachWorld(world -> world.getPlayers().forEach(player -> player.sendMessage(
                Component.text("Older dropped items will be cleared in " + warning + " seconds.")))),
            (interval - warning) * 20L, interval * 20L);
        getServer().getScheduler().runTaskTimer(this, () -> forEachWorld(this::cleanup), interval * 20L, interval * 20L);
    }

    private void forEachWorld(java.util.function.Consumer<World> action) {
        for (String name : worlds) {
            World world = getServer().getWorld(name);
            if (world != null) action.accept(world);
        }
    }

    private void cleanup(World world) {
        int count = 0;
        for (Item item : world.getEntitiesByClass(Item.class)) {
            if (item.getTicksLived() < minimumAge ||
                (preserveNamedItems && (item.customName() != null || item.getItemStack().getItemMeta().hasCustomName()))) continue;
            item.remove();
            count++;
        }
        if (count > 0) getLogger().info("Removed " + count + " dropped item entities from " + world.getName());
    }
}
