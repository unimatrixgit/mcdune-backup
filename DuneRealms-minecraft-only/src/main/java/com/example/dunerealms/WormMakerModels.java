package com.example.dunerealms;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/** The adult worm's exact display model, scaled down around the native sandtrout carrier. */
final class WormMakerModels implements Listener, AutoCloseable {
    static final double TROUT_SIZE = 0.06, MAKER_SIZE = 0.12;
    private final DuneCore plugin;
    private final NamespacedKey birthKey, partKey;
    private final Map<UUID, Entry> models = new HashMap<>();
    private final Deque<UUID> rotating = new ArrayDeque<>();
    private final BukkitTask task;
    private record Entry(Armadillo carrier, SandwormModel model) {}

    WormMakerModels(DuneCore plugin, NamespacedKey birthKey) {
        this.plugin = plugin; this.birthKey = birthKey;
        partKey = new NamespacedKey(plugin, "little_maker_model");
        Bukkit.getPluginManager().registerEvents(this, plugin);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 4L, 4L);
        World world = Bukkit.getWorld("arrakis");
        if (world != null) for (Entity entity : new ArrayList<>(world.getEntities())) {
            if (entity.getPersistentDataContainer().has(partKey, PersistentDataType.BYTE)) entity.remove();
        }
    }

    void show(Armadillo carrier, WormLifeCycle.Stage stage) {
        if (!eligible(carrier)) return;
        double scale = stage == WormLifeCycle.Stage.SANDTROUT ? TROUT_SIZE : MAKER_SIZE;
        Entry previous = models.get(carrier.getUniqueId());
        carrier.setInvisible(true);
        if (previous != null && previous.model().size() == scale) return;
        if (previous != null) previous.model().removeNow();
        Location at = carrier.getLocation();
        try {
            SandwormModel model = new SandwormModel(at, at.clone().add(at.getDirection()), partKey, scale);
            models.put(carrier.getUniqueId(), new Entry(carrier, model));
            if (previous == null) rotating.addLast(carrier.getUniqueId());
        } catch (RuntimeException error) {
            models.remove(carrier.getUniqueId()); rotating.remove(carrier.getUniqueId());
            plugin.getLogger().warning("Little Maker worm model could not be displayed: " + error.getClass().getSimpleName());
        }
    }

    private boolean eligible(Armadillo carrier) {
        Location at = carrier.getLocation();
        if (!(carrier.isValid() && !carrier.isDead() && at.getWorld() != null && at.getWorld().getName().equals("arrakis")
            && at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
            && carrier.getPersistentDataContainer().has(birthKey, PersistentDataType.LONG))) return false;
        for (int dx : new int[]{-4,4}) for (int dz : new int[]{-4,4})
            if (!at.getWorld().isChunkLoaded((at.getBlockX()+dx)>>4,(at.getBlockZ()+dz)>>4)) return false;
        return true;
    }

    private void tick() {
        int budget = Math.min(16, rotating.size());
        for (int i = 0; i < budget; i++) {
            UUID id = rotating.removeFirst(); Entry entry = models.get(id);
            if (entry == null) continue;
            if (!eligible(entry.carrier())) { detach(id); continue; }
            entry.model().tick(entry.carrier().getLocation()); rotating.addLast(id);
        }
    }

    private void detach(UUID id) {
        Entry entry = models.remove(id); rotating.remove(id);
        if (entry != null) entry.model().removeNow();
    }

    @EventHandler public void removed(com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent event) {
        detach(event.getEntity().getUniqueId());
    }

    @Override public void close() {
        HandlerList.unregisterAll(this); task.cancel();
        for (Entry entry : models.values()) { entry.model().removeNow(); if (entry.carrier().isValid()) entry.carrier().setInvisible(false); }
        models.clear(); rotating.clear();
    }
}
