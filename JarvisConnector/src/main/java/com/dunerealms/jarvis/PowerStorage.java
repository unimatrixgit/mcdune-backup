package com.dunerealms.jarvis;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.persistence.PersistentDataType;

/** Persistent buffer for the separate Power Storage Box. A unit is 500 power. */
final class PowerStorage {
    static final int CAPACITY = 20;

    private static final NamespacedKey DEVICE = new NamespacedKey("dunerealms", "power_device");
    private static final NamespacedKey CHARGE = new NamespacedKey("dunerealms", "battery_box_charge");

    private PowerStorage() {}

    static boolean isStorage(Block block) { return storage(block) != null; }

    static int available(Block block) {
        var storage = storage(block);
        return storage == null ? 0 : bounded(storage.getPersistentDataContainer().get(CHARGE, PersistentDataType.INTEGER));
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
        return "battery_box".equals(barrel.getPersistentDataContainer().get(DEVICE, PersistentDataType.STRING)) ? barrel : null;
    }

    private static int bounded(Integer stored) {
        return stored == null ? 0 : Math.max(0, Math.min(CAPACITY, stored));
    }

    private static int transfer(Block block, int requested, boolean inbound) {
        if (requested <= 0) return 0;
        var storage = storage(block);
        if (storage == null) return 0;
        var tags = storage.getPersistentDataContainer();
        Integer prior = tags.get(CHARGE, PersistentDataType.INTEGER);
        int current = bounded(prior);
        int accepted = Math.min(requested, inbound ? CAPACITY - current : current);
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
