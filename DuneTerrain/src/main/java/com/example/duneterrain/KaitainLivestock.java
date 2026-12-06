package com.example.duneterrain;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Cow;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.MushroomCow;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.plugin.Plugin;

final class KaitainLivestock implements Listener {
    private final Plugin plugin;

    KaitainLivestock(Plugin plugin) {
        this.plugin = plugin;
    }

    static boolean applies(World world, EntityType type, CreatureSpawnEvent.SpawnReason reason) {
        return world.getEnvironment() == World.Environment.NORMAL && world.getName().equals("kaitain")
            && type == EntityType.COW && reason == CreatureSpawnEvent.SpawnReason.NATURAL;
    }

    static Cow.Variant cowVariant(double roll) {
        if (roll < .06) return Cow.Variant.COLD;
        if (roll < .28) return Cow.Variant.WARM;
        return Cow.Variant.TEMPERATE;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void spawn(CreatureSpawnEvent event) {
        var entity = event.getEntity();
        if (!applies(entity.getWorld(),entity.getType(),event.getSpawnReason()) || entity.hasMetadata("NPC")) return;
        Cow cow = (Cow) entity;
        var random = ThreadLocalRandom.current();
        cow.setVariant(cowVariant(random.nextDouble()));
        double variant = random.nextDouble();
        if (variant >= .04) return;
        // Let the original spawn finish and respect its cancellation. The replacement
        // has its own native spawn event, so other plugins can reject it independently.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!cow.isValid() || cow.isDead() || cow.hasMetadata("NPC")) return;
            var at = cow.getLocation();
            if (!applies(at.getWorld(),cow.getType(),event.getSpawnReason()) || !at.getWorld().isChunkLoaded(at.getBlockX()>>4,at.getBlockZ()>>4)) return;
            MushroomCow mushroom = at.getWorld().spawn(at,MushroomCow.class,CreatureSpawnEvent.SpawnReason.NATURAL,false,
                mob -> mob.setVariant(variant < .01 ? MushroomCow.Variant.BROWN : MushroomCow.Variant.RED));
            if (mushroom.isValid()) cow.remove();
        });
    }
}
