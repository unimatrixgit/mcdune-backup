package com.example.dunerealms;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/** Bounded attached v2 skins around genuine hidden frog carriers. */
final class WormMakerModels implements Listener, AutoCloseable {
    private final DuneCore plugin;
    private final WormWorldProfile profile;
    private final NamespacedKey birthKey, partKey;
    private final Map<UUID, Entry> models = new HashMap<>();
    private final Deque<UUID> rotating = new ArrayDeque<>();
    private final BukkitTask task;
    private record Entry(Frog carrier, MakerSkin model) {}

    WormMakerModels(DuneCore plugin, NamespacedKey birthKey, WormWorldProfile profile) {
        this.profile = profile;
        this.plugin = plugin; this.birthKey = birthKey;
        partKey = new NamespacedKey(plugin, "little_maker_model");
        Bukkit.getPluginManager().registerEvents(this, plugin);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 4L, 4L);
        World world = profile.world();
        if (world != null) for (Entity entity : new ArrayList<>(world.getEntities())) {
            if (entity.getPersistentDataContainer().has(partKey, PersistentDataType.BYTE)) entity.remove();
        }
    }

    void show(Frog carrier, WormLifeCycle.Stage stage) {
        if (!eligible(carrier)) return;
        boolean grown = stage != WormLifeCycle.Stage.SANDTROUT;
        Entry previous = models.get(carrier.getUniqueId());
        carrier.setInvisible(true);
        if (previous != null && previous.model().isMaker() == grown) return;
        if (previous != null) previous.model().remove();
        try {
            MakerSkin model = new MakerSkin(carrier, grown, partKey);
            models.put(carrier.getUniqueId(), new Entry(carrier, model));
            if (previous == null) rotating.addLast(carrier.getUniqueId());
        } catch (RuntimeException error) {
            models.remove(carrier.getUniqueId()); rotating.remove(carrier.getUniqueId());
            plugin.getLogger().warning("Little Maker worm model could not be displayed: " + error.getClass().getSimpleName());
        }
    }

    private boolean eligible(Frog carrier) {
        Location at = carrier.getLocation();
        if (!(carrier.isValid() && !carrier.isDead() && profile.contains(at.getWorld())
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
            if (entry.model().tick()) rotating.addLast(id); else detach(id);
        }
    }

    private void detach(UUID id) {
        Entry entry = models.remove(id); rotating.remove(id);
        if (entry != null) entry.model().remove();
    }

    @EventHandler public void removed(com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent event) {
        detach(event.getEntity().getUniqueId());
    }

    @Override public void close() {
        HandlerList.unregisterAll(this); task.cancel();
        for (Entry entry : models.values()) { entry.model().remove(); if (entry.carrier().isValid()) entry.carrier().setInvisible(false); }
        models.clear(); rotating.clear();
    }
}
