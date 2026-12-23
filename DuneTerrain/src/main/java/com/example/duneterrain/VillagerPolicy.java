package com.example.duneterrain;

import java.util.Set;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Villager;
import org.bukkit.event.*;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.plugin.Plugin;

final class VillagerPolicy implements Listener {
    private static final Set<String> HOSTILE = Set.of("caladan","sigma_draconis_iv","giedi_prime","salusa_secundus");
    private final Plugin plugin;
    private VillagerPolicy(Plugin plugin) { this.plugin = plugin; }

    static boolean blocked(String world, boolean npc) { return !npc && HOSTILE.contains(world); }
    private static boolean remove(Entity entity) {
        return entity instanceof Villager && blocked(entity.getWorld().getName(), entity.hasMetadata("NPC"));
    }

    static void start(Plugin plugin) {
        var policy = new VillagerPolicy(plugin);
        plugin.getServer().getPluginManager().registerEvents(policy,plugin);
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            for (var world : plugin.getServer().getWorlds())
                if (HOSTILE.contains(world.getName()))
                    world.getEntitiesByClass(Villager.class).stream().filter(VillagerPolicy::remove).forEach(Entity::remove);
        });
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void spawn(CreatureSpawnEvent event) {
        if (remove(event.getEntity())) event.setCancelled(true);
    }

    @EventHandler
    public void load(EntitiesLoadEvent event) {
        if (!HOSTILE.contains(event.getWorld().getName())) return;
        var found = event.getEntities().stream().filter(VillagerPolicy::remove).toList();
        if (!found.isEmpty()) plugin.getServer().getScheduler().runTask(plugin, () ->
            found.stream().filter(Entity::isValid).filter(VillagerPolicy::remove).forEach(Entity::remove));
    }
}
