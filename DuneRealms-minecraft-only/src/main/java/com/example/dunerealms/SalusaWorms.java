package com.example.dunerealms;

import java.util.Map;
import java.util.WeakHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

final class SalusaWorms implements Listener, AutoCloseable {
    private static final Map<DuneCore, SalusaWorms> ACTIVE = new WeakHashMap<>();
    private static final NamespacedKey WORM = new NamespacedKey("dunerealms", "salusa_sandworm");
    private static final NamespacedKey ITEM = new NamespacedKey("dunerealms", "item");
    private static final NamespacedKey ORIGIN = new NamespacedKey("dunerealms", "origin_world");
    private static final NamespacedKey PROVENANCE = new NamespacedKey("dunerealms", "salusa_light_spice");

    private final SandwormMobs worms;
    private final WormEcology ecology;
    private final Thumper thumper;

    private SalusaWorms(DuneCore plugin) {
        worms = new SandwormMobs(plugin, WORM, WormWorldProfile.SALUSA);
        ecology = new WormEcology(plugin, worms);
        thumper = new Thumper(plugin, worms);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        plugin.getLogger().info("Salusa sandworm lifecycle ready (Light Spice)");
    }

    static void startIfKaitain(DuneCore plugin) {
        if (Bukkit.getWorld("kaitain") == null || !plugin.getConfig().getBoolean("salusa.worms-enabled", true)) return;
        ACTIVE.computeIfAbsent(plugin, SalusaWorms::new);
    }

    static void stop(DuneCore plugin) {
        var current = ACTIVE.remove(plugin);
        if (current != null) current.close();
    }

    static ItemStack lightSpice(int amount) {
        ItemStack item = new ItemStack(Material.YELLOW_DYE, amount);
        item.editMeta(meta -> {
            meta.displayName(Component.text("Light Spice", NamedTextColor.YELLOW));
            meta.lore(java.util.List.of(Component.text("A pale spice from the wastes of Salusa Secundus.", NamedTextColor.GRAY)));
            var tags = meta.getPersistentDataContainer();
            tags.set(ITEM, PersistentDataType.STRING, "light_spice");
            tags.set(ORIGIN, PersistentDataType.STRING, WormWorldProfile.SALUSA.worldName);
            tags.set(PROVENANCE, PersistentDataType.BYTE, (byte) 1);
        });
        return item;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void death(EntityDeathEvent event) {
        if (!worms.isWorm(event.getEntity())) return;
        ecology.lightBloom(event.getEntity().getLocation(), true, WormLifeCycle.spiceFactor(worms.sizeOf(event.getEntity())));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void noWormTransfer(EntityTeleportEvent event) {
        if (event.getTo() != null && worms.isWorm(event.getEntity())
            && !WormWorldProfile.SALUSA.contains(event.getTo().getWorld())) event.setCancelled(true);
    }

    @Override public void close() {
        HandlerList.unregisterAll(this);
        thumper.close();
        ecology.close();
        worms.close();
    }
}
