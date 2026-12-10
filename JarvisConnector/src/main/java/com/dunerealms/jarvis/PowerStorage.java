package com.dunerealms.jarvis;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.persistence.PersistentDataType;

/** Persistent buffer for the separate Power Storage Box. A unit is 500 power. */
final class PowerStorage {
    static final int CAPACITY = 20;
    static final int TRANSFORMER_CAPACITY = CAPACITY / 2;

    private static final NamespacedKey DEVICE = new NamespacedKey("dunerealms", "power_device");
    private static final NamespacedKey CHARGE = new NamespacedKey("dunerealms", "battery_box_charge");

    private PowerStorage() {}

    static boolean isStorage(Block block) { return storage(block) != null; }

    static int capacity(Block block) {
        var storage = storage(block);
        return storage == null ? 0 : capacity(storage);
    }

    private static int capacity(Barrel storage) {
        return switch (storage.getPersistentDataContainer().getOrDefault(DEVICE, PersistentDataType.STRING, "")) {
            case "battery_box" -> CAPACITY;
            case "power_transformer" -> TRANSFORMER_CAPACITY;
            default -> 0;
        };
    }

    record Level(int capacity, int available) {}

    /** Capacity and stored power from one read of the block, or null if it is not a storage block. */
    static Level level(Block block) {
        var storage = storage(block);
        return storage == null ? null : new Level(capacity(storage),
            bounded(storage.getPersistentDataContainer().get(CHARGE, PersistentDataType.INTEGER), capacity(storage)));
    }

    static int available(Block block) {
        var storage = storage(block);
        return storage == null ? 0 : bounded(storage.getPersistentDataContainer().get(CHARGE, PersistentDataType.INTEGER), capacity(storage));
    }

    static int deposit(Block block, int requested) {
        return transfer(block, requested, true);
    }

    static int withdraw(Block block, int requested) {
        return transfer(block, requested, false);
    }

    private static Barrel storage(Block block) {
        if (block == null || !block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
            || block.getType() != Material.BARREL || !(block.getState(false) instanceof Barrel barrel)) return null;
        return capacity(barrel) > 0 ? barrel : null;
    }

    private static int bounded(Integer stored, int capacity) {
        return stored == null ? 0 : Math.clamp(stored, 0, capacity);
    }

    private static int transfer(Block block, int requested, boolean inbound) {
        if (requested <= 0) return 0;
        var storage = storage(block);
        if (storage == null) return 0;
        var tags = storage.getPersistentDataContainer();
        Integer prior = tags.get(CHARGE, PersistentDataType.INTEGER);
        int capacity = capacity(storage);
        int current = bounded(prior, capacity);
        int accepted = Math.min(requested, inbound ? capacity - current : current);
        if (accepted == 0) return 0;

        int next = inbound ? current + accepted : current - accepted;
        if (next == 0) tags.remove(CHARGE);
        else tags.set(CHARGE, PersistentDataType.INTEGER, next);
        if (storage.update(false, false)) return accepted;

        if (prior == null) tags.remove(CHARGE);
        else tags.set(CHARGE, PersistentDataType.INTEGER, prior);
        return 0;
    }
}
