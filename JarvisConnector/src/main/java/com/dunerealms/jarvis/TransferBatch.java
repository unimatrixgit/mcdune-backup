package com.dunerealms.jarvis;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** Main-thread only. Drop references before processing so reentrant moves queue separately. */
final class TransferBatch<T> {
    private static final TransferBatch<Inventory> moves = new TransferBatch<>();
    private Set<T> pending = new LinkedHashSet<>();

    boolean add(T source, T destination) {
        boolean schedule = pending.isEmpty();
        pending.add(source);
        pending.add(destination);
        return schedule;
    }

    Set<T> drain() {
        var current = pending;
        pending = new LinkedHashSet<>();
        return current;
    }

    static void moved(Plugin plugin, InventoryMoveItemEvent event, Consumer<Inventory> scan) {
        var item = event.getItem();
        if (ItemMetadataPolicy.VERSION.equals(item.getPersistentDataContainer()
                .get(ItemMetadataOverlay.POLICY, PersistentDataType.STRING))) return;
        if (moves.add(event.getSource(), event.getDestination())) {
            Bukkit.getScheduler().runTask(plugin, () -> moves.drain().forEach(scan));
        }
    }
}
